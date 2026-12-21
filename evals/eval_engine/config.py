"""配置加载、默认值与项目根目录探测。"""
from __future__ import annotations

import copy
import os
from typing import Any

from .spec import SpecError, load_yaml

DEFAULTS: dict = {
    "version": 1,
    "agent": {
        "mode": "command",
        "command": "",
        "endpoint": "",
        "headers": {},
        "adapter_fn": "",
        "cwd": ".",
        "env": {},
        "timeout_ms": 30000,
        "strict_contract": True,
    },
    "judge": {
        "enabled": False,
        "provider": "openai",
        "model": "gpt-4o-mini",
        "base_url": "https://api.openai.com/v1",
        "api_key_env": "OPENAI_API_KEY",
        "temperature": 0,
        "timeout_ms": 30000,
        "max_retries": 2,
        "json_mode": False,
        "min_agreement": 0.8,
    },
    "gates": {
        "regression_min_pass_rate": 1.0,
        "capability_min_pass_rate": 0.0,
        "high_risk_must_pass": True,
        "fail_on_adapter_error": True,
        "fail_on_unknown_assertion": True,
        "fail_on_judge_skip": True,
        "fail_on_quality_blocker": True,
        "fail_on_quality_warning": False,
        "max_cost_usd_per_task": 0.10,
        "max_latency_p95_ms": 8000,
        "max_avg_steps": 0,
    },
    "quality": {
        "enabled": True,
        "stop_on_blocker": True,
        "checks": [],
    },
    "run": {
        "repeats": 1,
        "timeout_ms": 30000,
        "parallel": 1,
        "fail_fast": False,
        "workspace_root": "eval_workspaces",
        "setup": "",
        "teardown": "",
        "setup_timeout_ms": 60000,
        "teardown_timeout_ms": 60000,
    },
    "report": {
        "dir": "eval_reports",
        "formats": ["console", "json", "markdown"],
        "junit": False,
        "sarif": False,
        "github_summary": True,
        "keep_last": 10,
    },
    "spec": {
        "lock": "evals/spec.lock",
        "verify": True,
        "protected_paths": ["evals/tasks.yaml", "evals/config.yaml", "evals/spec.lock"],
    },
}


def deep_merge(base: dict, override: dict) -> dict:
    result = copy.deepcopy(base)
    for key, value in (override or {}).items():
        if isinstance(value, dict) and isinstance(result.get(key), dict):
            result[key] = deep_merge(result[key], value)
        else:
            result[key] = copy.deepcopy(value)
    return result


def find_project_root(start: str | None = None) -> str:
    """向上查找包含 ``evals/tasks.yaml`` 的目录。"""
    current = os.path.abspath(start or os.getcwd())
    while True:
        if os.path.exists(os.path.join(current, "evals", "tasks.yaml")):
            return current
        parent = os.path.dirname(current)
        if parent == current:
            raise SpecError(
                "could not find a project root containing evals/tasks.yaml; "
                "run this command from the repository root or pass --root"
            )
        current = parent


def resolve(root: str, value: str) -> str:
    if not value:
        return value
    return value if os.path.isabs(value) else os.path.normpath(os.path.join(root, value))


def load_config(path: str) -> dict:
    raw = load_yaml(path) if os.path.exists(path) else {}
    if not isinstance(raw, dict):
        raise SpecError(f"{path}: top-level value must be a mapping")
    config = deep_merge(DEFAULTS, raw)
    config["_path"] = path
    config["_raw"] = raw
    return config


def config_without_internal(config: dict) -> dict:
    return {k: v for k, v in config.items() if not k.startswith("_")}


def env_for_adapter(config: dict, case: dict, attempt: int, suite: str) -> dict:
    env = os.environ.copy()
    for key, value in (config.get("agent", {}).get("env") or {}).items():
        env[str(key)] = str(value)
    for key, value in (case.get("env") or {}).items():
        env[str(key)] = str(value)
    env.update(
        {
            "EVAL_CASE_ID": str(case.get("id", "")),
            "EVAL_CASE_TYPE": str(case.get("type", "")),
            "EVAL_CASE_RISK": str(case.get("risk", "")),
            "EVAL_ATTEMPT": str(attempt),
            "EVAL_SUITE": str(suite),
            "EVAL_WORKSPACE": str(case.get("workspace", "")),
            "EVAL_ROOT": str(case.get("_root", "")),
        }
    )
    return env


def expand_env(value: Any) -> Any:
    """递归展开字符串里的 ``${VAR}``；缺失变量替换为空串。"""
    if isinstance(value, str):
        return os.path.expandvars(value)
    if isinstance(value, dict):
        return {k: expand_env(v) for k, v in value.items()}
    if isinstance(value, list):
        return [expand_env(v) for v in value]
    return value
