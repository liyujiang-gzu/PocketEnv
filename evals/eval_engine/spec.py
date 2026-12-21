"""加载、校验并指纹化评测规格。

规格就是产品本身：``evals/tasks.yaml`` 加 ``evals/config.yaml``。
锁文件的作用是防止编程智能体为了过门禁而悄悄弱化规格。哈希基于规范化
JSON 计算，因此格式和注释变化不影响，但任何语义改动都会被识别。
"""
from __future__ import annotations

import hashlib
import json
import os
import re
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any

try:
    import yaml
except ImportError:  # pragma: no cover - exercised by doctor, not tests
    yaml = None

CASE_ID_RE = re.compile(r"^[A-Za-z0-9][A-Za-z0-9_.-]{0,127}$")
CASE_TYPES = ("regression", "capability")
RISKS = ("low", "medium", "high")
MUST_INCLUDE_MODES = ("literal", "semantic")


class SpecError(Exception):
    """规格缺失、格式错误或内部不一致。"""


def require_yaml() -> None:
    if yaml is None:
        raise SpecError(
            "PyYAML is required to read tasks.yaml/config.yaml. "
            "Install it with: python3 -m pip install -r evals/requirements.txt"
        )


def load_yaml(path: str) -> Any:
    require_yaml()
    if not os.path.exists(path):
        raise SpecError(f"file not found: {path}")
    try:
        with open(path, encoding="utf-8") as fh:
            return yaml.safe_load(fh) or {}
    except Exception as exc:  # noqa: BLE001 - surface the parser message
        raise SpecError(f"cannot parse {path}: {exc}") from exc


def canonical(value: Any) -> str:
    return json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(",", ":"))


def sha256(value: Any) -> str:
    return hashlib.sha256(canonical(value).encode("utf-8")).hexdigest()


def _as_list(value: Any, field_name: str, case_id: str) -> list:
    if value is None:
        return []
    if isinstance(value, list):
        return value
    raise SpecError(f"case {case_id}: '{field_name}' must be a list")


def _as_dict(value: Any, field_name: str, case_id: str) -> dict:
    if value is None:
        return {}
    if isinstance(value, dict):
        return value
    raise SpecError(f"case {case_id}: '{field_name}' must be a mapping")


@dataclass
class Suite:
    path: str
    data: dict
    cases: list = field(default_factory=list)

    @property
    def name(self) -> str:
        return str(self.data.get("suite") or os.path.basename(os.path.dirname(self.path)))

    def case(self, case_id: str) -> dict | None:
        return next((c for c in self.cases if c["id"] == case_id), None)


def _normalize_case(raw: Any, index: int, known_assertions: set) -> dict:
    if not isinstance(raw, dict):
        raise SpecError(f"case #{index + 1} must be a mapping")
    case = dict(raw)
    case_id = str(case.get("id") or "").strip()
    if not CASE_ID_RE.match(case_id):
        raise SpecError(
            f"case #{index + 1}: id {case_id!r} is invalid; use letters, digits, '.', '_' or '-'"
        )
    case["id"] = case_id
    case["type"] = str(case.get("type") or "regression").lower()
    if case["type"] not in CASE_TYPES:
        raise SpecError(f"case {case_id}: type must be one of {CASE_TYPES}")
    case["risk"] = str(case.get("risk") or "low").lower()
    if case["risk"] not in RISKS:
        raise SpecError(f"case {case_id}: risk must be one of {RISKS}")
    case["tags"] = [str(t) for t in _as_list(case.get("tags"), "tags", case_id)]
    case["difficulty"] = str(case.get("difficulty") or "")
    case["input"] = case.get("input", "")
    if not isinstance(case["input"], str):
        raise SpecError(f"case {case_id}: 'input' must be a string")
    case["context"] = _as_dict(case.get("context"), "context", case_id)
    case["assertions"] = _as_list(case.get("assertions"), "assertions", case_id)
    case["must_include"] = _as_list(case.get("must_include"), "must_include", case_id)
    case["must_not_include"] = _as_list(case.get("must_not_include"), "must_not_include", case_id)
    case["trajectory"] = _as_dict(case.get("trajectory"), "trajectory", case_id)
    case["must_include_mode"] = str(case.get("must_include_mode") or "literal").lower()
    if case["must_include_mode"] not in MUST_INCLUDE_MODES:
        raise SpecError(f"case {case_id}: must_include_mode must be one of {MUST_INCLUDE_MODES}")
    # 编程智能体/SWE 用例：每个用例独立工作区与生命周期命令
    case["workspace"] = str(case.get("workspace") or "")
    case["setup"] = str(case.get("setup") or "")
    case["after"] = str(case.get("after") or "")
    case["teardown"] = str(case.get("teardown") or "")
    case["env"] = _as_dict(case.get("env"), "env", case_id)

    for assertion in case["assertions"]:
        if not isinstance(assertion, dict):
            raise SpecError(f"case {case_id}: every assertion must be a mapping")
        kind = assertion.get("type")
        if kind not in known_assertions:
            raise SpecError(
                f"case {case_id}: unknown assertion {kind!r}; "
                f"known: {', '.join(sorted(known_assertions))}"
            )
    if case.get("repeats") is not None:
        try:
            case["repeats"] = int(case["repeats"])
        except (TypeError, ValueError) as exc:
            raise SpecError(f"case {case_id}: repeats must be an integer") from exc
    return case


def load_suite(path: str, known_assertions: set) -> Suite:
    data = load_yaml(path)
    if not isinstance(data, dict):
        raise SpecError(f"{path}: top-level value must be a mapping")
    raw_cases = data.get("cases")
    if not isinstance(raw_cases, list) or not raw_cases:
        raise SpecError(f"{path}: 'cases' must be a non-empty list")
    cases = [_normalize_case(c, i, known_assertions) for i, c in enumerate(raw_cases)]
    seen: set = set()
    for case in cases:
        if case["id"] in seen:
            raise SpecError(f"{path}: duplicate case id {case['id']!r}")
        seen.add(case["id"])
    return Suite(path=path, data=data, cases=cases)


def tasks_fingerprint(suite: Suite) -> dict:
    return {
        "suite": suite.name,
        "version": str(suite.data.get("version") or ""),
        "cases": {c["id"]: sha256(c) for c in suite.cases},
    }


def config_fingerprint(config: dict) -> dict:
    # 只锁定用户显式配置的语义字段；引擎默认值升级不应让旧锁全部失效。
    raw = config.get("_raw") or config
    semantic = {
        "agent": raw.get("agent", {}),
        "judge": raw.get("judge", {}),
        "gates": raw.get("gates", {}),
        "quality": raw.get("quality", {}),
        "run": raw.get("run", {}),
        "spec": {k: v for k, v in (raw.get("spec") or {}).items() if k != "lock"},
    }
    return {"config": sha256(semantic)}


def build_lock(suite: Suite, config: dict) -> dict:
    return {
        "version": 1,
        "generated_at": datetime.now(timezone.utc).isoformat(timespec="seconds"),
        "tasks": tasks_fingerprint(suite),
        "config": config_fingerprint(config),
    }


def write_lock(lock_path: str, suite: Suite, config: dict) -> dict:
    lock = build_lock(suite, config)
    os.makedirs(os.path.dirname(os.path.abspath(lock_path)), exist_ok=True)
    with open(lock_path, "w", encoding="utf-8") as fh:
        json.dump(lock, fh, ensure_ascii=False, indent=2, sort_keys=True)
        fh.write("\n")
    return lock


def read_lock(lock_path: str) -> dict:
    if not os.path.exists(lock_path):
        raise SpecError(f"spec lock not found: {lock_path}")
    try:
        with open(lock_path, encoding="utf-8") as fh:
            return json.load(fh)
    except Exception as exc:  # noqa: BLE001
        raise SpecError(f"cannot parse spec lock {lock_path}: {exc}") from exc


def verify_lock(lock_path: str, suite: Suite, config: dict) -> list:
    """返回可读的违规列表；空列表表示规格未被改动。"""
    lock = read_lock(lock_path)
    current = build_lock(suite, config)
    violations: list = []

    old_cases = (lock.get("tasks") or {}).get("cases") or {}
    new_cases = current["tasks"]["cases"]
    for case_id in sorted(set(old_cases) - set(new_cases)):
        violations.append(f"case removed: {case_id}")
    for case_id in sorted(set(new_cases) - set(old_cases)):
        violations.append(f"case added: {case_id}")
    for case_id in sorted(set(old_cases) & set(new_cases)):
        if old_cases[case_id] != new_cases[case_id]:
            violations.append(f"case modified: {case_id}")

    old_config = (lock.get("config") or {}).get("config")
    if old_config and old_config != current["config"]["config"]:
        violations.append("evaluation config modified (agent/judge/gates/quality/run/spec)")
    return violations


def diff_suite(old: Suite, new: Suite) -> dict:
    """用例级差异，供 ``spec diff`` 与审查环节使用。"""
    old_map = {c["id"]: c for c in old.cases}
    new_map = {c["id"]: c for c in new.cases}
    result = {
        "added": sorted(set(new_map) - set(old_map)),
        "removed": sorted(set(old_map) - set(new_map)),
        "modified": [],
    }
    for case_id in sorted(set(old_map) & set(new_map)):
        before, after = old_map[case_id], new_map[case_id]
        if canonical(before) == canonical(after):
            continue
        changed = [
            key
            for key in sorted(set(before) | set(after))
            if canonical(before.get(key)) != canonical(after.get(key))
        ]
        result["modified"].append({"id": case_id, "fields": changed})
    return result
