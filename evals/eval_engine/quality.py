"""确定性质量门禁：lint、typecheck、test、build、重复率、安全扫描。

这些检查与 LLM 评测互补：
- 行为评测回答“Agent 做得对不对”；
- 质量检查回答“代码本身能不能交付”。

每条检查都是普通命令，退出码 0 为通过。``blocker`` 失败会阻断门禁，
``warning`` 默认只报告；阈值在 ``config.yaml`` 里调。
"""
from __future__ import annotations

import os
import subprocess
import time

from .models import ERROR, FAIL, PASS, QualityResult


class QualityConfigError(Exception):
    pass


def _normalize_check(raw: dict, index: int) -> dict:
    if not isinstance(raw, dict):
        raise QualityConfigError(f"quality.checks[{index}] 必须是映射")
    check_id = str(raw.get("id") or "").strip()
    command = str(raw.get("command") or "").strip()
    if not check_id:
        raise QualityConfigError(f"quality.checks[{index}] 缺少 id")
    if not command:
        raise QualityConfigError(f"quality.checks[{check_id}] 缺少 command")
    severity = str(raw.get("severity") or "blocker").lower()
    if severity not in ("blocker", "warning"):
        raise QualityConfigError(f"quality.checks[{check_id}] severity 只能是 blocker 或 warning")
    return {
        "id": check_id,
        "command": command,
        "severity": severity,
        "timeout_ms": int(raw.get("timeout_ms") or 120000),
        "cwd": str(raw.get("cwd") or "."),
        "env": raw.get("env") or {},
        "description": str(raw.get("description") or ""),
        "tags": [str(t) for t in (raw.get("tags") or [])],
    }


def run_checks(config: dict, root: str) -> list:
    quality = config.get("quality", {}) or {}
    if not quality.get("enabled", True):
        return []
    raw_checks = quality.get("checks") or []
    if not raw_checks:
        return []

    results = []
    for index, raw in enumerate(raw_checks):
        check = _normalize_check(raw, index)
        cwd = check["cwd"]
        cwd = cwd if os.path.isabs(cwd) else os.path.normpath(os.path.join(root, cwd))
        env = os.environ.copy()
        env.update({str(k): str(v) for k, v in (check["env"] or {}).items()})
        started = time.time()
        try:
            proc = subprocess.run(
                check["command"],
                shell=True,
                cwd=cwd,
                env=env,
                capture_output=True,
                text=True,
                timeout=max(1, check["timeout_ms"]) / 1000,
            )
            exit_code = proc.returncode
            stdout = proc.stdout or ""
            stderr = proc.stderr or ""
            status = PASS if exit_code == 0 else FAIL
        except subprocess.TimeoutExpired as exc:
            exit_code = 124
            stdout = (exc.stdout or "") if isinstance(exc.stdout, str) else ""
            stderr = "timeout"
            status = ERROR
        except Exception as exc:  # noqa: BLE001
            exit_code = 127
            stdout = ""
            stderr = str(exc)
            status = ERROR
        results.append(
            QualityResult(
                check_id=check["id"],
                command=check["command"],
                severity=check["severity"],
                status=status,
                exit_code=exit_code,
                duration_ms=int((time.time() - started) * 1000),
                stdout=stdout,
                stderr=stderr,
                description=check["description"],
                tags=check["tags"],
            )
        )
    return results


def blocker_failed(results: list) -> bool:
    return any(q.severity == "blocker" and q.status != PASS for q in results)


def warning_failed(results: list) -> bool:
    return any(q.severity == "warning" and q.status != PASS for q in results)
