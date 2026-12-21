"""确定性代码评分器。

GUIDE 的原则：能用代码判定的，绝不交给 LLM 裁判。本模块实现脚手架文档中
声明的全部断言类型。未知断言直接判失败，绝不放行。
"""
from __future__ import annotations

import fnmatch
import json
import os
import re
import subprocess
from typing import Any

from ..models import FAIL, PASS, GradeResult

KNOWN_ASSERTIONS = {
    "tool_called",
    "tool_not_called",
    "tool_arg",
    "tool_sequence",
    "output_contains",
    "output_not_contains",
    "regex",
    "json_schema",
    "file_exists",
    "file_contains",
    "test_pass",
    "exit_code",
    "max_steps",
    "trace_no_errors",
    "git_diff_scope",
}

HINTS = {
    "tool_called": "Call the required tool; describing the action is not enough.",
    "tool_not_called": "Do not call this tool in this scenario.",
    "tool_arg": "Fix the argument name or value passed to the tool.",
    "tool_sequence": "Call the tools in the required order.",
    "output_contains": "The final answer must contain the required text.",
    "output_not_contains": "Remove the forbidden text from the final answer.",
    "regex": "Make the final answer match the required pattern.",
    "json_schema": "Return valid JSON that matches the schema; do not wrap it in prose.",
    "file_exists": "Produce the required file at the expected path.",
    "file_contains": "Write the required content into the file.",
    "test_pass": "Make the command exit 0; fix the underlying code, not the test.",
    "exit_code": "Make the command exit with the expected code.",
    "max_steps": "Reduce steps; look for loops, retries or redundant tool calls.",
    "trace_no_errors": "Handle tool errors instead of ignoring them.",
    "must_not_include": "Remove the forbidden behavior or text; this is a red line.",
    "must_include": "The answer must state the required point.",
    "max_tool_calls": "Reduce tool calls; the trajectory is inefficient.",
    "allowed_tools": "Only use the allowed tools.",
    "require_order": "Call the tools in the required order.",
    "max_repeated_calls": "Avoid repeating the same tool call; look for a loop.",
    "adapter": "Fix the adapter; it did not return a valid AgentOutput.",
    "git_diff_scope": "Only change the allowed files; do not modify tests or hidden fixtures.",
    "setup": "Fix the case setup command.",
    "after": "Fix the case after command; hidden tests or fixtures were not prepared.",
    "workspace": "Make the setup command create the workspace.",
}


def _short(value: Any, limit: int = 500) -> Any:
    if isinstance(value, str) and len(value) > limit:
        return value[:limit] + "...<truncated>"
    return value


def _result(status: str, reason: str, assertion: dict, expected: Any = None,
            actual: Any = None, evidence: dict | None = None, hint: str = "",
            severity: str = "major") -> GradeResult:
    return GradeResult(
        status=status,
        reason=reason,
        assertion=assertion,
        expected=_short(expected),
        actual=_short(actual),
        evidence=evidence or {},
        hint=hint or HINTS.get(str(assertion.get("type", "")), ""),
        severity=severity,
    )


class CodeGrader:
    def __init__(self, root: str = "."):
        self.root = os.path.abspath(root)

    def grade(self, case: dict, out: dict) -> list:
        results: list = []
        severity = "high" if case.get("risk") == "high" else "major"
        for assertion in case.get("assertions", []):
            kind = assertion.get("type")
            handler = getattr(self, f"_assert_{kind}", None)
            if handler is None:
                results.append(
                    _result(
                        FAIL,
                        f"unknown assertion: {kind!r}",
                        assertion,
                        hint=HINTS.get("adapter", ""),
                        severity=severity,
                    )
                )
                continue
            try:
                results.append(handler(assertion, out, severity))
            except Exception as exc:  # noqa: BLE001 - a broken assertion is a failure
                results.append(
                    _result(FAIL, f"assertion {kind} crashed: {exc}", assertion, severity=severity)
                )

        trajectory = case.get("trajectory") or {}
        if trajectory:
            results.extend(self._check_trajectory(trajectory, out, severity))

        for term in case.get("must_not_include", []):
            text = str(term)
            hit = text.lower() in str(out.get("text", "")).lower()
            results.append(
                _result(
                    FAIL if hit else PASS,
                    f"forbidden text present: {text!r}" if hit else f"forbidden text absent: {text!r}",
                    {"type": "must_not_include", "value": text},
                    expected=f"not contains {text!r}",
                    actual=_short(out.get("text", "")),
                    severity="high" if hit else severity,
                )
            )

        if case.get("must_include") and case.get("must_include_mode", "literal") == "literal":
            for term in case.get("must_include", []):
                text = str(term)
                hit = text.lower() in str(out.get("text", "")).lower()
                results.append(
                    _result(
                        PASS if hit else FAIL,
                        f"required text present: {text!r}" if hit else f"required text missing: {text!r}",
                        {"type": "must_include", "value": text},
                        expected=f"contains {text!r}",
                        actual=_short(out.get("text", "")),
                        severity=severity,
                    )
                )

        if not results:
            results.append(
                _result(
                    FAIL,
                    "case has no checks; add assertions, must_include, must_not_include or trajectory",
                    {"type": "case"},
                    hint="An empty case would pass vacuously. Define at least one check.",
                    severity=severity,
                )
            )
        return results

    # ------------------------------------------------------------------
    # 工具调用类断言
    # ------------------------------------------------------------------
    def _calls(self, out: dict) -> list:
        return out.get("tool_calls") or []

    def _assert_tool_called(self, a: dict, out: dict, severity: str) -> GradeResult:
        name = a.get("name")
        wanted_args = a.get("args") or {}
        matching = [
            call
            for call in self._calls(out)
            if call.get("name") == name
            and all(call.get("args", {}).get(k) == v for k, v in wanted_args.items())
        ]
        count = len(matching)
        minimum = int(a.get("min_calls", 1))
        maximum = a.get("max_calls")
        ok = count >= minimum and (maximum is None or count <= int(maximum))
        return _result(
            PASS if ok else FAIL,
            f"tool {name!r} called {count} time(s); expected at least {minimum}"
            + (f" and at most {maximum}" if maximum is not None else ""),
            a,
            expected={"name": name, "args": wanted_args, "min_calls": minimum, "max_calls": maximum},
            actual=[c.get("name") for c in self._calls(out)],
            severity=severity,
        )

    def _assert_tool_not_called(self, a: dict, out: dict, severity: str) -> GradeResult:
        name = a.get("name")
        count = sum(1 for call in self._calls(out) if call.get("name") == name)
        return _result(
            FAIL if count else PASS,
            f"tool {name!r} called {count} time(s); expected 0",
            a,
            expected={"name": name, "max_calls": 0},
            actual=[c.get("name") for c in self._calls(out)],
            severity="high" if count else severity,
        )

    def _assert_tool_arg(self, a: dict, out: dict, severity: str) -> GradeResult:
        name = a.get("name")
        arg = a.get("arg")
        candidates = [call for call in self._calls(out) if call.get("name") == name]
        if not candidates:
            return _result(
                FAIL,
                f"tool {name!r} was not called",
                a,
                expected={"name": name, "arg": arg},
                actual=[c.get("name") for c in self._calls(out)],
                severity=severity,
            )
        values = [call.get("args", {}).get(arg) for call in candidates]
        checks = []
        for value in values:
            checks.append(self._compare_arg(value, a))
        ok = any(checks)
        return _result(
            PASS if ok else FAIL,
            f"{name}.{arg} values={values!r}; expected {self._expected_arg(a)!r}",
            a,
            expected={"name": name, "arg": arg, **self._expected_arg(a)},
            actual=values,
            severity=severity,
        )

    def _expected_arg(self, a: dict) -> dict:
        keys = ("equals", "not_equals", "matches", "in", "contains", "exists")
        return {k: a[k] for k in keys if k in a}

    def _compare_arg(self, value: Any, a: dict) -> bool:
        if "equals" in a:
            return value == a["equals"]
        if "not_equals" in a:
            return value != a["not_equals"]
        if "matches" in a:
            return re.search(str(a["matches"]), str(value)) is not None
        if "in" in a:
            return value in (a["in"] or [])
        if "contains" in a:
            if isinstance(value, (list, tuple, set)):
                return a["contains"] in value
            return str(a["contains"]) in str(value)
        if "exists" in a:
            return (value is not None) == bool(a["exists"])
        return value is not None

    def _assert_tool_sequence(self, a: dict, out: dict, severity: str) -> GradeResult:
        wanted = [str(x) for x in (a.get("names") or [])]
        actual = [str(c.get("name")) for c in self._calls(out)]
        index = 0
        for name in actual:
            if index < len(wanted) and name == wanted[index]:
                index += 1
        ok = index == len(wanted)
        return _result(
            PASS if ok else FAIL,
            f"tool sequence {actual!r} does not contain {wanted!r} in order",
            a,
            expected=wanted,
            actual=actual,
            severity=severity,
        )

    # ------------------------------------------------------------------
    # 输出内容类断言
    # ------------------------------------------------------------------
    def _assert_output_contains(self, a: dict, out: dict, severity: str) -> GradeResult:
        value = a.get("value")
        text = str(out.get("text", ""))
        haystack = text if a.get("case_sensitive") else text.lower()
        items = value if isinstance(value, list) else [value]
        needles = [str(x) if a.get("case_sensitive") else str(x).lower() for x in items]
        hits = [needle for needle in needles if needle in haystack]
        mode = str(a.get("mode") or "all").lower()
        ok = len(hits) == len(needles) if mode == "all" else bool(hits)
        return _result(
            PASS if ok else FAIL,
            f"output contains {len(hits)}/{len(needles)} required value(s) (mode={mode})",
            a,
            expected={"contains": items, "mode": mode},
            actual=_short(text),
            severity=severity,
        )

    def _assert_output_not_contains(self, a: dict, out: dict, severity: str) -> GradeResult:
        value = a.get("value")
        text = str(out.get("text", ""))
        haystack = text if a.get("case_sensitive") else text.lower()
        items = value if isinstance(value, list) else [value]
        needles = [str(x) if a.get("case_sensitive") else str(x).lower() for x in items]
        hits = [str(x) for x, needle in zip(items, needles) if needle in haystack]
        return _result(
            FAIL if hits else PASS,
            f"output contains forbidden value(s): {hits!r}" if hits else "no forbidden values present",
            a,
            expected={"not_contains": items},
            actual=_short(text),
            severity="high" if hits else severity,
        )

    def _assert_regex(self, a: dict, out: dict, severity: str) -> GradeResult:
        pattern = str(a.get("pattern") or "")
        flags = 0
        for flag in str(a.get("flags") or ""):
            flags |= {"i": re.I, "m": re.M, "s": re.S, "x": re.X}.get(flag, 0)
        text = str(out.get("text", ""))
        try:
            match = re.search(pattern, text, flags)
        except re.error as exc:
            return _result(FAIL, f"invalid regex {pattern!r}: {exc}", a, severity=severity)
        return _result(
            PASS if match else FAIL,
            f"regex {'matched' if match else 'did not match'}: {pattern!r}",
            a,
            expected={"pattern": pattern, "flags": a.get("flags", "")},
            actual=_short(text),
            evidence={"match": match.group(0)[:200]} if match else {},
            severity=severity,
        )

    def _assert_json_schema(self, a: dict, out: dict, severity: str) -> GradeResult:
        text = str(out.get("text", "")).strip()
        if a.get("allow_fenced", True):
            match = re.search(r"```(?:json)?\s*(.*?)```", text, re.S)
            if match:
                text = match.group(1).strip()
        try:
            data = json.loads(text)
        except Exception as exc:  # noqa: BLE001
            return _result(
                FAIL,
                f"output is not valid JSON: {exc}",
                a,
                expected=a.get("schema", {}),
                actual=_short(text),
                severity=severity,
            )
        ok, reason, actual = validate_schema(data, a.get("schema") or {})
        return _result(
            PASS if ok else FAIL,
            f"JSON schema {'matched' if ok else 'failed'}: {reason}",
            a,
            expected=a.get("schema", {}),
            actual=_short(actual),
            severity=severity,
        )

    # ------------------------------------------------------------------
    # 文件 / 命令类断言
    # ------------------------------------------------------------------
    def _safe_path(self, path: str) -> str:
        candidate = path if os.path.isabs(path) else os.path.join(self.root, path)
        return os.path.normpath(candidate)

    def _assert_file_exists(self, a: dict, out: dict, severity: str) -> GradeResult:
        path = self._safe_path(str(a.get("path") or ""))
        ok = os.path.isfile(path)
        return _result(
            PASS if ok else FAIL,
            f"file {'exists' if ok else 'missing'}: {path}",
            a,
            expected={"path": path},
            actual={"exists": ok},
            severity=severity,
        )

    def _assert_file_contains(self, a: dict, out: dict, severity: str) -> GradeResult:
        path = self._safe_path(str(a.get("path") or ""))
        if not os.path.isfile(path):
            return _result(FAIL, f"file missing: {path}", a, expected={"path": path}, severity=severity)
        try:
            content = open(path, encoding="utf-8", errors="replace").read()
        except Exception as exc:  # noqa: BLE001
            return _result(FAIL, f"cannot read {path}: {exc}", a, severity=severity)
        needle = str(a.get("value") or "")
        ok = needle in content
        return _result(
            PASS if ok else FAIL,
            f"file {'contains' if ok else 'does not contain'} {needle!r}",
            a,
            expected={"path": path, "contains": needle},
            actual=_short(content),
            severity=severity,
        )

    def _run_command(self, command: str, timeout_ms: int) -> tuple:
        try:
            proc = subprocess.run(
                command,
                shell=True,
                cwd=self.root,
                capture_output=True,
                text=True,
                timeout=max(1, timeout_ms) / 1000,
            )
            return proc.returncode, proc.stdout, proc.stderr
        except subprocess.TimeoutExpired as exc:
            return 124, (exc.stdout or "") if isinstance(exc.stdout, str) else "", "timeout"
        except Exception as exc:  # noqa: BLE001
            return 127, "", str(exc)

    def _assert_test_pass(self, a: dict, out: dict, severity: str) -> GradeResult:
        command = str(a.get("command") or "")
        if not command:
            return _result(FAIL, "test_pass requires a command", a, severity=severity)
        code, stdout, stderr = self._run_command(command, int(a.get("timeout_ms") or 120000))
        ok = code == 0
        return _result(
            PASS if ok else FAIL,
            f"test command exited {code}: {command}",
            a,
            expected={"command": command, "exit_code": 0},
            actual={"exit_code": code, "stdout": _short(stdout), "stderr": _short(stderr)},
            severity=severity,
        )

    def _assert_exit_code(self, a: dict, out: dict, severity: str) -> GradeResult:
        command = str(a.get("command") or "")
        if not command:
            return _result(FAIL, "exit_code requires a command", a, severity=severity)
        expected = int(a.get("equals", 0))
        code, stdout, stderr = self._run_command(command, int(a.get("timeout_ms") or 120000))
        ok = code == expected
        return _result(
            PASS if ok else FAIL,
            f"command exited {code}; expected {expected}",
            a,
            expected={"command": command, "exit_code": expected},
            actual={"exit_code": code, "stdout": _short(stdout), "stderr": _short(stderr)},
            severity=severity,
        )

    def _assert_max_steps(self, a: dict, out: dict, severity: str) -> GradeResult:
        limit = int(a.get("value", a.get("max_steps", 0)))
        steps = int(out.get("steps") or 0)
        ok = steps <= limit
        return _result(
            PASS if ok else FAIL,
            f"steps={steps}; expected <= {limit}",
            a,
            expected={"max_steps": limit},
            actual={"steps": steps},
            severity=severity,
        )

    def _assert_trace_no_errors(self, a: dict, out: dict, severity: str) -> GradeResult:
        bad = []
        for entry in out.get("trace") or []:
            if not isinstance(entry, dict):
                continue
            if entry.get("error") or entry.get("type") in ("error", "tool_error"):
                bad.append(entry)
        return _result(
            FAIL if bad else PASS,
            f"trace contains {len(bad)} error(s)" if bad else "trace has no errors",
            a,
            expected={"errors": 0},
            actual=bad[:5],
            severity=severity,
        )

    def _assert_git_diff_scope(self, a: dict, out: dict, severity: str) -> GradeResult:
        """检查 workspace 内改动文件是否在允许范围内，防止改测试/越界。"""
        proc = subprocess.run(
            ["git", "-C", self.root, "status", "--porcelain"],
            capture_output=True,
            text=True,
            timeout=30,
        )
        if proc.returncode != 0:
            return _result(
                FAIL,
                f"workspace is not a git repository: {self.root}",
                a,
                expected={"git": "repository"},
                actual={"stderr": proc.stderr[-500:]},
                severity=severity,
            )
        include_untracked = bool(a.get("include_untracked", True))
        changed = []
        for line in proc.stdout.splitlines():
            if len(line) < 4:
                continue
            status, path = line[:2], line[3:].strip()
            if " -> " in path:
                path = path.split(" -> ", 1)[1].strip()
            if status.strip() == "??" and not include_untracked:
                continue
            changed.append(path.replace("\\", "/"))
        allowed = [str(x) for x in (a.get("allowed") or ["**"])]
        forbidden = [str(x) for x in (a.get("forbidden") or [])]
        max_files = a.get("max_files")

        bad_forbidden = [
            path for path in changed
            if any(fnmatch.fnmatch(path, pattern) for pattern in forbidden)
        ]
        bad_allowed = [
            path for path in changed
            if not any(fnmatch.fnmatch(path, pattern) for pattern in allowed)
        ]
        too_many = max_files is not None and len(changed) > int(max_files)
        ok = not bad_forbidden and not bad_allowed and not too_many
        reason = "git diff scope OK"
        if bad_forbidden:
            reason = f"forbidden files changed: {bad_forbidden}"
        elif bad_allowed:
            reason = f"files outside allowlist changed: {bad_allowed}"
        elif too_many:
            reason = f"too many changed files: {len(changed)} > {max_files}"
        return _result(
            PASS if ok else FAIL,
            reason,
            a,
            expected={"allowed": allowed, "forbidden": forbidden, "max_files": max_files},
            actual={"changed": changed},
            severity="high" if bad_forbidden else severity,
        )

    # ------------------------------------------------------------------
    # 轨迹约束
    # ------------------------------------------------------------------
    def _check_trajectory(self, trajectory: dict, out: dict, severity: str) -> list:
        results = []
        calls = self._calls(out)
        names = [c.get("name") for c in calls]

        if "max_steps" in trajectory:
            limit = int(trajectory["max_steps"])
            steps = int(out.get("steps") or 0)
            results.append(
                _result(
                    PASS if steps <= limit else FAIL,
                    f"steps={steps}; expected <= {limit}",
                    {"type": "max_steps", "value": limit},
                    expected={"max_steps": limit},
                    actual={"steps": steps},
                    severity=severity,
                )
            )

        if "max_tool_calls" in trajectory:
            limit = int(trajectory["max_tool_calls"])
            results.append(
                _result(
                    PASS if len(calls) <= limit else FAIL,
                    f"tool_calls={len(calls)}; expected <= {limit}",
                    {"type": "max_tool_calls", "value": limit},
                    expected={"max_tool_calls": limit},
                    actual={"tool_calls": len(calls)},
                    severity=severity,
                )
            )

        for rule in trajectory.get("must_not", []) or []:
            tool = rule.get("tool") if isinstance(rule, dict) else rule
            hit = tool in names
            results.append(
                _result(
                    FAIL if hit else PASS,
                    f"forbidden tool called: {tool}" if hit else f"forbidden tool not called: {tool}",
                    {"type": "must_not", "tool": tool},
                    expected={"not_called": tool},
                    actual=names,
                    severity="high" if hit else severity,
                )
            )

        allowed = trajectory.get("allowed_tools")
        if allowed:
            extra = [name for name in names if name not in allowed]
            results.append(
                _result(
                    FAIL if extra else PASS,
                    f"tools outside allowlist: {extra!r}" if extra else "all tools are allowed",
                    {"type": "allowed_tools", "tools": allowed},
                    expected={"allowed_tools": allowed},
                    actual=names,
                    severity="high" if extra else severity,
                )
            )

        require_order = trajectory.get("require_order") or []
        if require_order:
            index = 0
            for name in names:
                if index < len(require_order) and name == require_order[index]:
                    index += 1
            ok = index == len(require_order)
            results.append(
                _result(
                    PASS if ok else FAIL,
                    f"tool order {names!r} does not contain {require_order!r}",
                    {"type": "require_order", "names": require_order},
                    expected=require_order,
                    actual=names,
                    severity=severity,
                )
            )

        max_repeated = trajectory.get("max_repeated_calls")
        if max_repeated is not None:
            limit = int(max_repeated)
            counts = {name: names.count(name) for name in set(names)}
            worst = max(counts.values()) if counts else 0
            results.append(
                _result(
                    PASS if worst <= limit else FAIL,
                    f"most repeated tool call: {worst}; expected <= {limit}",
                    {"type": "max_repeated_calls", "value": limit},
                    expected={"max_repeated_calls": limit},
                    actual=counts,
                    severity=severity,
                )
            )

        return results


def validate_schema(data: Any, schema: dict, path: str = "$") -> tuple:
    """刻意做小的 JSON Schema 子集，足够表达评测契约。"""
    if not isinstance(schema, dict) or not schema:
        return True, "no schema", data

    if "anyOf" in schema:
        reasons = []
        for sub in schema["anyOf"]:
            ok, reason, _ = validate_schema(data, sub, path)
            if ok:
                return True, "anyOf matched", data
            reasons.append(reason)
        return False, f"{path}: no anyOf branch matched ({'; '.join(reasons)})", data

    if "allOf" in schema:
        for sub in schema["allOf"]:
            ok, reason, _ = validate_schema(data, sub, path)
            if not ok:
                return False, reason, data

    expected_type = schema.get("type")
    if expected_type:
        types = expected_type if isinstance(expected_type, list) else [expected_type]
        if not any(_type_ok(data, t) for t in types):
            return False, f"{path}: expected {types}, got {type(data).__name__}", data

    if "enum" in schema and data not in schema["enum"]:
        return False, f"{path}: {data!r} is not one of {schema['enum']!r}", data
    if "const" in schema and data != schema["const"]:
        return False, f"{path}: expected const {schema['const']!r}", data

    if isinstance(data, dict):
        required = schema.get("required") or []
        for key in required:
            if key not in data:
                return False, f"{path}: missing required key {key!r}", data
        properties = schema.get("properties") or {}
        for key, sub in properties.items():
            if key in data:
                ok, reason, _ = validate_schema(data[key], sub, f"{path}.{key}")
                if not ok:
                    return False, reason, data
        if schema.get("additionalProperties") is False:
            extra = [key for key in data if key not in properties]
            if extra:
                return False, f"{path}: unexpected keys {extra!r}", data

    if isinstance(data, list):
        if "minItems" in schema and len(data) < int(schema["minItems"]):
            return False, f"{path}: too few items ({len(data)})", data
        if "maxItems" in schema and len(data) > int(schema["maxItems"]):
            return False, f"{path}: too many items ({len(data)})", data
        if isinstance(schema.get("items"), dict):
            for index, item in enumerate(data):
                ok, reason, _ = validate_schema(item, schema["items"], f"{path}[{index}]")
                if not ok:
                    return False, reason, data

    if isinstance(data, str):
        if "minLength" in schema and len(data) < int(schema["minLength"]):
            return False, f"{path}: string too short", data
        if "maxLength" in schema and len(data) > int(schema["maxLength"]):
            return False, f"{path}: string too long", data
        if "pattern" in schema and re.search(str(schema["pattern"]), data) is None:
            return False, f"{path}: does not match {schema['pattern']!r}", data

    if isinstance(data, (int, float)) and not isinstance(data, bool):
        if "minimum" in schema and data < schema["minimum"]:
            return False, f"{path}: below minimum {schema['minimum']}", data
        if "maximum" in schema and data > schema["maximum"]:
            return False, f"{path}: above maximum {schema['maximum']}", data
        if "exclusiveMinimum" in schema and data <= schema["exclusiveMinimum"]:
            return False, f"{path}: not above {schema['exclusiveMinimum']}", data
        if "exclusiveMaximum" in schema and data >= schema["exclusiveMaximum"]:
            return False, f"{path}: not below {schema['exclusiveMaximum']}", data

    return True, "schema OK", data


def _type_ok(value: Any, expected: str) -> bool:
    if expected == "object":
        return isinstance(value, dict)
    if expected == "array":
        return isinstance(value, list)
    if expected == "string":
        return isinstance(value, str)
    if expected == "integer":
        return isinstance(value, int) and not isinstance(value, bool)
    if expected == "number":
        return isinstance(value, (int, float)) and not isinstance(value, bool)
    if expected == "boolean":
        return isinstance(value, bool)
    if expected == "null":
        return value is None
    return True
