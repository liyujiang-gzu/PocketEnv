"""适配器负责把被测系统翻译成 7 字段 AgentOutput 契约。

适配器是唯一需要按项目实现的部分；评分、门禁、报告和 MCP 全部与语言无关。
适配器失败是一等公民：绝不把它吞成空输出，更不能让用例因此空跑通过。
"""
from __future__ import annotations

import importlib
import json
import os
import shlex
import subprocess
import time
import urllib.error
import urllib.request
from dataclasses import dataclass
from typing import Any

from .config import env_for_adapter, expand_env, resolve


class AdapterError(Exception):
    def __init__(self, kind: str, message: str, stdout: str = "", stderr: str = ""):
        super().__init__(message)
        self.kind = kind
        self.message = message
        self.stdout = stdout
        self.stderr = stderr

    def to_dict(self) -> dict:
        return {
            "kind": self.kind,
            "message": self.message,
            "stdout": self.stdout[-2000:],
            "stderr": self.stderr[-2000:],
        }


@dataclass
class AdapterResult:
    output: dict
    latency_ms: int


def _extract_json(stdout: str) -> dict:
    text = (stdout or "").strip()
    if not text:
        raise AdapterError("invalid_json", "adapter produced no stdout")
    candidates = [text]
    lines = [line for line in text.splitlines() if line.strip()]
    if lines and lines[-1] != text:
        candidates.append(lines[-1])
    last_error = ""
    for candidate in candidates:
        try:
            value = json.loads(candidate)
        except Exception as exc:  # noqa: BLE001
            last_error = str(exc)
            continue
        if isinstance(value, dict):
            return value
        raise AdapterError("contract", f"adapter output must be a JSON object, got {type(value).__name__}")
    raise AdapterError("invalid_json", f"stdout is not valid JSON: {last_error}", stdout=stdout)


def _is_int(value: Any) -> bool:
    return isinstance(value, int) and not isinstance(value, bool)


def validate_output(raw: Any, strict: bool = True) -> dict:
    if not isinstance(raw, dict):
        raise AdapterError("contract", f"output must be an object, got {type(raw).__name__}")
    out = dict(raw)
    if "text" not in out and "output" in out:
        out["text"] = out["output"]
    if "text" not in out:
        raise AdapterError("contract", "missing required field: text")
    if not isinstance(out["text"], str):
        raise AdapterError("contract", "field 'text' must be a string")
    if out.get("tool_calls") is None:
        out["tool_calls"] = []
    if not isinstance(out["tool_calls"], list):
        raise AdapterError("contract", "field 'tool_calls' must be a list")
    normalized_calls = []
    for index, call in enumerate(out["tool_calls"]):
        if not isinstance(call, dict):
            raise AdapterError("contract", f"tool_calls[{index}] must be an object")
        if not isinstance(call.get("name"), str) or not call["name"]:
            raise AdapterError("contract", f"tool_calls[{index}].name must be a non-empty string")
        args = call.get("args")
        if args is None:
            args = {}
        if not isinstance(args, dict):
            raise AdapterError("contract", f"tool_calls[{index}].args must be an object")
        normalized_calls.append({"name": call["name"], "args": args})
    out["tool_calls"] = normalized_calls
    if out.get("trace") is None:
        out["trace"] = []
    if not isinstance(out["trace"], list):
        raise AdapterError("contract", "field 'trace' must be a list")
    out["steps"] = out.get("steps", 0)
    if out["steps"] is None:
        out["steps"] = 0
    if not _is_int(out["steps"]):
        raise AdapterError("contract", "field 'steps' must be an integer")
    out["tokens"] = out.get("tokens", 0) or 0
    if not _is_int(out["tokens"]):
        raise AdapterError("contract", "field 'tokens' must be an integer")
    out["latency_ms"] = out.get("latency_ms", 0) or 0
    if not _is_int(out["latency_ms"]):
        raise AdapterError("contract", "field 'latency_ms' must be an integer")
    out["cost_usd"] = out.get("cost_usd", 0.0) or 0.0
    if not isinstance(out["cost_usd"], (int, float)) or isinstance(out["cost_usd"], bool):
        raise AdapterError("contract", "field 'cost_usd' must be a number")
    return out


class BaseAdapter:
    kind = "base"

    def __init__(self, config: dict, root: str, suite: str, case: dict):
        self.config = config
        self.root = root
        self.suite = suite
        self.case = case
        self.agent = config.get("agent", {})
        self.timeout_ms = int(case.get("timeout_ms") or self.agent.get("timeout_ms") or 30000)
        self.strict = bool(self.agent.get("strict_contract", True))
        self.description = ""

    def invoke(self, attempt: int) -> AdapterResult:  # pragma: no cover - interface
        raise NotImplementedError


class CommandAdapter(BaseAdapter):
    kind = "command"

    def __init__(self, config: dict, root: str, suite: str, case: dict, command: str | None = None):
        super().__init__(config, root, suite, case)
        self.command = command or self.agent.get("command") or ""
        if not self.command:
            raise AdapterError("config", "agent.command is empty for command mode")
        self.description = self.command
        self.cwd = resolve(root, self.agent.get("cwd") or ".")
        if not os.path.isdir(self.cwd):
            raise AdapterError("config", f"adapter cwd does not exist: {self.cwd}")

    def invoke(self, attempt: int) -> AdapterResult:
        payload = {
            "id": self.case.get("id"),
            "type": self.case.get("type"),
            "input": self.case.get("input", ""),
            "context": self.case.get("context", {}),
            "tags": self.case.get("tags", []),
            "risk": self.case.get("risk"),
            "attempt": attempt,
            "suite": self.suite,
            "workspace": self.case.get("workspace", ""),
        }
        body = json.dumps(payload, ensure_ascii=False)
        started = time.time()
        try:
            proc = subprocess.run(
                self.command,
                shell=True,
                input=body,
                cwd=self.cwd,
                env=env_for_adapter(self.config, self.case, attempt, self.suite),
                capture_output=True,
                text=True,
                timeout=max(1, self.timeout_ms) / 1000,
            )
        except subprocess.TimeoutExpired as exc:
            raise AdapterError(
                "timeout",
                f"adapter timed out after {self.timeout_ms}ms: {self.command}",
                stdout=(exc.stdout or "") if isinstance(exc.stdout, str) else "",
                stderr=(exc.stderr or "") if isinstance(exc.stderr, str) else "",
            ) from exc
        except Exception as exc:  # noqa: BLE001
            raise AdapterError("spawn", f"could not run adapter: {exc}") from exc
        elapsed = int((time.time() - started) * 1000)
        if proc.returncode != 0:
            raise AdapterError(
                "nonzero_exit",
                f"adapter exited with code {proc.returncode}: {self.command}",
                stdout=proc.stdout,
                stderr=proc.stderr,
            )
        raw = _extract_json(proc.stdout)
        output = validate_output(raw, self.strict)
        if not output.get("latency_ms"):
            output["latency_ms"] = elapsed
        return AdapterResult(output=output, latency_ms=output.get("latency_ms") or elapsed)


class HttpAdapter(BaseAdapter):
    kind = "http"

    def __init__(self, config: dict, root: str, suite: str, case: dict):
        super().__init__(config, root, suite, case)
        self.endpoint = str(self.agent.get("endpoint") or "")
        if not self.endpoint:
            raise AdapterError("config", "agent.endpoint is empty for http mode")
        self.headers = expand_env(self.agent.get("headers") or {})
        self.description = self.endpoint

    def invoke(self, attempt: int) -> AdapterResult:
        payload = {
            "id": self.case.get("id"),
            "type": self.case.get("type"),
            "input": self.case.get("input", ""),
            "context": self.case.get("context", {}),
            "tags": self.case.get("tags", []),
            "risk": self.case.get("risk"),
            "attempt": attempt,
            "suite": self.suite,
            "workspace": self.case.get("workspace", ""),
        }
        data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        headers = {"Content-Type": "application/json", **{str(k): str(v) for k, v in self.headers.items()}}
        request = urllib.request.Request(self.endpoint, data=data, headers=headers, method="POST")
        started = time.time()
        try:
            with urllib.request.urlopen(request, timeout=max(1, self.timeout_ms) / 1000) as response:
                body = response.read().decode("utf-8")
        except urllib.error.HTTPError as exc:
            body = exc.read().decode("utf-8", errors="replace")
            raise AdapterError("http", f"HTTP {exc.code} from {self.endpoint}", stdout=body) from exc
        except Exception as exc:  # noqa: BLE001
            raise AdapterError("http", f"HTTP adapter failed: {exc}") from exc
        elapsed = int((time.time() - started) * 1000)
        raw = _extract_json(body)
        output = validate_output(raw, self.strict)
        if not output.get("latency_ms"):
            output["latency_ms"] = elapsed
        return AdapterResult(output=output, latency_ms=output.get("latency_ms") or elapsed)


class FunctionAdapter(BaseAdapter):
    kind = "function"

    def __init__(self, config: dict, root: str, suite: str, case: dict):
        super().__init__(config, root, suite, case)
        target = str(self.agent.get("adapter_fn") or "")
        if ":" not in target:
            raise AdapterError("config", "agent.adapter_fn must look like 'module:function'")
        self.module_name, self.function_name = target.split(":", 1)
        self.description = target

    def invoke(self, attempt: int) -> AdapterResult:
        import sys

        if self.root not in sys.path:
            sys.path.insert(0, self.root)
        started = time.time()
        try:
            module = importlib.import_module(self.module_name)
            function = getattr(module, self.function_name)
            raw = function(
                {
                    "id": self.case.get("id"),
                    "type": self.case.get("type"),
                    "input": self.case.get("input", ""),
                    "context": self.case.get("context", {}),
                    "tags": self.case.get("tags", []),
                    "risk": self.case.get("risk"),
                    "attempt": attempt,
                    "suite": self.suite,
                    "workspace": self.case.get("workspace", ""),
                }
            )
        except Exception as exc:  # noqa: BLE001
            raise AdapterError("function", f"function adapter raised: {exc}") from exc
        elapsed = int((time.time() - started) * 1000)
        output = validate_output(raw, self.strict)
        if not output.get("latency_ms"):
            output["latency_ms"] = elapsed
        return AdapterResult(output=output, latency_ms=output.get("latency_ms") or elapsed)


class EchoAdapter(BaseAdapter):
    """冒烟适配器：原样回显输入。只用于验证链路，别用于真实评测。"""

    kind = "echo"

    def invoke(self, attempt: int) -> AdapterResult:
        return AdapterResult(
            output={
                "text": str(self.case.get("input", "")),
                "tool_calls": [],
                "trace": [],
                "steps": 1,
                "tokens": 0,
                "latency_ms": 0,
                "cost_usd": 0.0,
            },
            latency_ms=0,
        )


def build_adapter(config: dict, root: str, suite: str, case: dict) -> BaseAdapter:
    override = case.get("adapter")
    if override:
        return CommandAdapter(config, root, suite, case, command=str(override))
    mode = str(config.get("agent", {}).get("mode") or "command").lower()
    if mode == "command":
        return CommandAdapter(config, root, suite, case)
    if mode == "http":
        return HttpAdapter(config, root, suite, case)
    if mode == "function":
        return FunctionAdapter(config, root, suite, case)
    if mode == "echo":
        return EchoAdapter(config, root, suite, case)
    raise AdapterError("config", f"unknown agent.mode: {mode!r}")


def command_available(command: str) -> bool:
    """供 ``doctor`` 使用的最佳努力检查；支持带引号的路径与环境变量。"""
    try:
        parts = shlex.split(os.path.expandvars(command))
    except ValueError:
        return False
    if not parts:
        return False
    first = parts[0]
    if os.path.sep in first:
        return os.path.exists(first)
    from shutil import which

    return which(first) is not None
