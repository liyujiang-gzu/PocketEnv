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


def evaluate(report: Report, config: dict) -> GateDecision:
    gates = config.get("gates", {}) or {}
    cases = report.cases
    summary = summarize(cases)
    reasons = []

    reg_min = float(gates.get("regression_min_pass_rate", 1.0))
    if summary["regression_pass_rate"] < reg_min:
        reasons.append(
            {
                "code": "regression_below_min",
                "message": f"regression pass rate {summary['regression_pass_rate']:.0%} < {reg_min:.0%}",
                "actual": summary["regression_pass_rate"],
                "expected": reg_min,
            }
        )

    high_risk = summary["high_risk_failures"]
    if gates.get("high_risk_must_pass", True) and high_risk:
        reasons.append(
            {
                "code": "high_risk_failure",
                "message": f"high-risk cases failed: {', '.join(high_risk)}",
                "actual": high_risk,
                "expected": [],
            }
        )

    if gates.get("fail_on_adapter_error", True):
        adapter_errors = [
            c.case_id
            for c in cases
            if c.status == ERROR and any(r.assertion.get("type") == "adapter" for r in c.results)
        ]
        if adapter_errors:
            reasons.append(
                {
                    "code": "adapter_error",
                    "message": f"adapter errors: {', '.join(adapter_errors)}",
                    "actual": adapter_errors,
                    "expected": [],
                }
            )

    if gates.get("fail_on_unknown_assertion", True):
        unknown = [
            c.case_id
            for c in cases
            for r in c.results
            if r.status == FAIL and str(r.reason).startswith("unknown assertion")
        ]
        if unknown:
            reasons.append(
                {
                    "code": "unknown_assertion",
                    "message": f"unknown assertions in: {', '.join(sorted(set(unknown)))}",
                    "actual": sorted(set(unknown)),
                    "expected": [],
                }
            )

    if gates.get("fail_on_judge_skip", True):
        skipped = []
        for c in cases:
            if c.type != "regression":
                continue
            for r in c.results:
                if r.assertion.get("type") == "judge" and r.status in (SKIP, ERROR):
                    skipped.append(c.case_id)
                    break
        if skipped:
            reasons.append(
                {
                    "code": "judge_unavailable",
                    "message": f"semantic checks could not run for regression cases: {', '.join(skipped)}",
                    "actual": skipped,
                    "expected": [],
                }
            )

    quality = getattr(report, "quality", []) or []
    blockers = [q for q in quality if q.severity == "blocker" and q.status != PASS]
    warnings = [q for q in quality if q.severity == "warning" and q.status != PASS]
    if gates.get("fail_on_quality_blocker", True) and blockers:
        reasons.append(
            {
                "code": "quality_blocker_failed",
                "message": "quality blockers failed: " + ", ".join(q.check_id for q in blockers),
                "actual": [q.check_id for q in blockers],
                "expected": [],
            }
        )
    if gates.get("fail_on_quality_warning", False) and warnings:
        reasons.append(
            {
                "code": "quality_warning_failed",
                "message": "quality warnings failed: " + ", ".join(q.check_id for q in warnings),
                "actual": [q.check_id for q in warnings],
                "expected": [],
            }
        )

    max_latency = gates.get("max_latency_p95_ms")
    if max_latency and summary["p95_latency_ms"] > float(max_latency):
        reasons.append(
            {
                "code": "latency_p95",
                "message": f"p95 latency {summary['p95_latency_ms']}ms > {max_latency}ms",
                "actual": summary["p95_latency_ms"],
                "expected": max_latency,
            }
        )

    max_cost = gates.get("max_cost_usd_per_task")
    if max_cost:
        over = [
            c.case_id for c in cases if c.metrics.cost_usd > float(max_cost)
        ]
        if over:
            reasons.append(
                {
                    "code": "cost_per_task",
                    "message": f"cost above ${max_cost} for: {', '.join(over)}",
                    "actual": over,
                    "expected": float(max_cost),
                }
            )

    max_steps = gates.get("max_avg_steps")
    if max_steps and summary["avg_steps"] > float(max_steps):
        reasons.append(
            {
                "code": "avg_steps",
                "message": f"average steps {summary['avg_steps']} > {max_steps}",
                "actual": summary["avg_steps"],
                "expected": max_steps,
            }
        )

    ok = not reasons
    return GateDecision(ok=ok, exit_code=EXIT_OK if ok else EXIT_GATE, reasons=reasons)


def has_infrastructure_error(cases: list) -> bool:
    return any(
        c.status == ERROR and any(r.assertion.get("type") == "adapter" for r in c.results)
        for c in cases
    )
