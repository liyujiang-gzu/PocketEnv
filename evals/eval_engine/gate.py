"""门禁判定：把报告变成“允许合并 / 阻断”的决策。

退出码是对外契约：

* 0 通过
* 1 评测失败（回归掉分、高风险违规、预算超标）
* 2 用法 / 配置 / 规格错误
* 3 适配器 / 基础设施错误
* 4 规格完整性违规
* 5 裁判 / 校准失败
"""
from __future__ import annotations

from .models import ERROR, FAIL, PASS, SKIP, GateDecision, Report, summarize

EXIT_OK = 0
EXIT_GATE = 1
EXIT_USAGE = 2
EXIT_INFRA = 3
EXIT_SPEC = 4
EXIT_JUDGE = 5


def _reason(code: str, message: str, actual, expected) -> dict:
    return {"code": code, "message": message, "actual": actual, "expected": expected}


def _check_regression(summary: dict, gates: dict) -> dict | None:
    threshold = float(gates.get("regression_min_pass_rate", 1.0))
    actual = summary["regression_pass_rate"]
    if actual >= threshold:
        return None
    return _reason(
        "regression_below_min",
        f"regression pass rate {actual:.0%} < {threshold:.0%}",
        actual,
        threshold,
    )


def _check_capability(summary: dict, gates: dict) -> dict | None:
    threshold = float(gates.get("capability_min_pass_rate", 0.0))
    actual = summary.get("capability_pass_rate")
    # 没有 capability 用例时 actual 为 None：不参与比较，也不冒充 100%。
    if actual is None or actual >= threshold:
        return None
    return _reason(
        "capability_below_min",
        f"capability pass rate {actual:.0%} < {threshold:.0%}",
        actual,
        threshold,
    )


def _check_high_risk(summary: dict, gates: dict) -> dict | None:
    failures = summary["high_risk_failures"]
    if not gates.get("high_risk_must_pass", True) or not failures:
        return None
    return _reason(
        "high_risk_failure",
        f"high-risk cases failed: {', '.join(failures)}",
        failures,
        [],
    )


def _check_adapter_errors(cases: list, gates: dict) -> dict | None:
    if not gates.get("fail_on_adapter_error", True):
        return None
    failed = [
        c.case_id
        for c in cases
        if c.status == ERROR and any(r.assertion.get("type") == "adapter" for r in c.results)
    ]
    if not failed:
        return None
    return _reason("adapter_error", f"adapter errors: {', '.join(failed)}", failed, [])


def _check_unknown_assertions(cases: list, gates: dict) -> dict | None:
    if not gates.get("fail_on_unknown_assertion", True):
        return None
    unknown = sorted({
        c.case_id
        for c in cases
        for r in c.results
        if r.status == FAIL and str(r.reason).startswith("unknown assertion")
    })
    if not unknown:
        return None
    return _reason(
        "unknown_assertion",
        f"unknown assertions in: {', '.join(unknown)}",
        unknown,
        [],
    )


def _check_judge_skips(cases: list, gates: dict) -> dict | None:
    if not gates.get("fail_on_judge_skip", True):
        return None
    skipped = []
    for case in cases:
        if case.type != "regression":
            continue
        if any(
            r.assertion.get("type") == "judge" and r.status in (SKIP, ERROR)
            for r in case.results
        ):
            skipped.append(case.case_id)
    if not skipped:
        return None
    return _reason(
        "judge_unavailable",
        f"semantic checks could not run for regression cases: {', '.join(skipped)}",
        skipped,
        [],
    )


def _check_quality(report: Report, gates: dict) -> list:
    quality = getattr(report, "quality", []) or []
    blockers = [q for q in quality if q.severity == "blocker" and q.status != PASS]
    warnings = [q for q in quality if q.severity == "warning" and q.status != PASS]
    reasons = []
    if gates.get("fail_on_quality_blocker", True) and blockers:
        reasons.append(_reason(
            "quality_blocker_failed",
            "quality blockers failed: " + ", ".join(q.check_id for q in blockers),
            [q.check_id for q in blockers],
            [],
        ))
    if gates.get("fail_on_quality_warning", False) and warnings:
        reasons.append(_reason(
            "quality_warning_failed",
            "quality warnings failed: " + ", ".join(q.check_id for q in warnings),
            [q.check_id for q in warnings],
            [],
        ))
    return reasons


def _check_budgets(summary: dict, cases: list, gates: dict) -> list:
    reasons = []
    max_latency = gates.get("max_latency_p95_ms")
    if max_latency and summary["p95_latency_ms"] > float(max_latency):
        reasons.append(_reason(
            "latency_p95",
            f"p95 latency {summary['p95_latency_ms']}ms > {max_latency}ms",
            summary["p95_latency_ms"],
            max_latency,
        ))
    max_cost = gates.get("max_cost_usd_per_task")
    if max_cost:
        over = [c.case_id for c in cases if c.metrics.cost_usd > float(max_cost)]
        if over:
            reasons.append(_reason(
                "cost_per_task",
                f"cost above ${max_cost} for: {', '.join(over)}",
                over,
                float(max_cost),
            ))
    max_steps = gates.get("max_avg_steps")
    if max_steps and summary["avg_steps"] > float(max_steps):
        reasons.append(_reason(
            "avg_steps",
            f"average steps {summary['avg_steps']} > {max_steps}",
            summary["avg_steps"],
            max_steps,
        ))
    return reasons


def evaluate(report: Report, config: dict) -> GateDecision:
    gates = config.get("gates", {}) or {}
    cases = report.cases
    summary = summarize(cases)
    reasons = []

    for check in (_check_regression, _check_capability, _check_high_risk):
        reason = check(summary, gates)
        if reason:
            reasons.append(reason)
    for check in (_check_adapter_errors, _check_unknown_assertions, _check_judge_skips):
        reason = check(cases, gates)
        if reason:
            reasons.append(reason)
    reasons.extend(_check_quality(report, gates))
    reasons.extend(_check_budgets(summary, cases, gates))

    ok = not reasons
    return GateDecision(ok=ok, exit_code=EXIT_OK if ok else EXIT_GATE, reasons=reasons)


def has_infrastructure_error(cases: list) -> bool:
    return any(
        c.status == ERROR and any(r.assertion.get("type") == "adapter" for r in c.results)
        for c in cases
    )
