"""运行器、评分器、报告器与 MCP 服务共用的数据结构。

落盘后的 JSON 形状是对外契约：编程智能体靠它判断要修什么。
字段名保持稳定，只做增量扩展。
"""
from __future__ import annotations

from dataclasses import dataclass, field
from typing import Any


# 结果状态。skip 与 error 刻意分开：被跳过的检查绝不能算通过。
PASS = "pass"
FAIL = "fail"
SKIP = "skip"
ERROR = "error"


@dataclass
class GradeResult:
    """一条检查结果：断言、轨迹规则、红线或裁判判定。"""

    status: str
    reason: str
    assertion: dict = field(default_factory=dict)
    expected: Any = None
    actual: Any = None
    score: float = 0.0
    evidence: dict = field(default_factory=dict)
    hint: str = ""
    severity: str = "major"

    def __post_init__(self) -> None:
        if self.status == PASS:
            self.score = 1.0
        elif self.status in (FAIL, ERROR) and self.score == 0.0:
            self.score = 0.0

    @property
    def passed(self) -> bool:
        return self.status == PASS

    def to_dict(self) -> dict:
        return {
            "status": self.status,
            "passed": self.passed,
            "reason": self.reason,
            "assertion": self.assertion,
            "expected": self.expected,
            "actual": self.actual,
            "score": self.score,
            "evidence": self.evidence,
            "hint": self.hint,
            "severity": self.severity,
        }


@dataclass
class Metrics:
    latency_ms: int = 0
    tokens: int = 0
    cost_usd: float = 0.0
    steps: int = 0

    def to_dict(self) -> dict:
        return {
            "latency_ms": self.latency_ms,
            "tokens": self.tokens,
            "cost_usd": self.cost_usd,
            "steps": self.steps,
        }


@dataclass
class QualityResult:
    """一条确定性质量检查（lint / typecheck / test / build / 重复率 / 安全扫描）。"""

    check_id: str
    command: str
    severity: str = "blocker"  # blocker | warning
    status: str = PASS
    exit_code: int = 0
    duration_ms: int = 0
    stdout: str = ""
    stderr: str = ""
    description: str = ""
    tags: list = field(default_factory=list)

    @property
    def passed(self) -> bool:
        return self.status == PASS

    def to_dict(self) -> dict:
        return {
            "check_id": self.check_id,
            "command": self.command,
            "severity": self.severity,
            "status": self.status,
            "passed": self.passed,
            "exit_code": self.exit_code,
            "duration_ms": self.duration_ms,
            "stdout": self.stdout[-4000:],
            "stderr": self.stderr[-4000:],
            "description": self.description,
            "tags": self.tags,
        }


@dataclass
class CaseResult:
    """单条用例的结果；同一用例可能重复运行 k 次。"""

    case_id: str
    type: str = "regression"
    risk: str = "low"
    tags: list = field(default_factory=list)
    difficulty: str = ""
    adapter: str = ""
    workspace: str = ""
    status: str = PASS
    results: list = field(default_factory=list)  # list[GradeResult]
    metrics: Metrics = field(default_factory=Metrics)
    attempts: int = 1
    pass_at_k: bool = True
    pass_all_k: bool = True
    error: str = ""
    duration_ms: int = 0

    @property
    def passed(self) -> bool:
        return self.status == PASS

    def failures(self) -> list:
        return [r for r in self.results if r.status in (FAIL, ERROR)]

    def to_dict(self) -> dict:
        return {
            "case_id": self.case_id,
            "type": self.type,
            "risk": self.risk,
            "tags": self.tags,
            "difficulty": self.difficulty,
            "adapter": self.adapter,
            "workspace": self.workspace,
            "status": self.status,
            "passed": self.passed,
            "attempts": self.attempts,
            "pass_at_k": self.pass_at_k,
            "pass_all_k": self.pass_all_k,
            "duration_ms": self.duration_ms,
            "metrics": self.metrics.to_dict(),
            "error": self.error,
            "results": [r.to_dict() for r in self.results],
            "failures": [r.to_dict() for r in self.failures()],
        }


@dataclass
class GateDecision:
    ok: bool
    exit_code: int
    reasons: list = field(default_factory=list)

    def to_dict(self) -> dict:
        return {"ok": self.ok, "exit_code": self.exit_code, "reasons": self.reasons}


@dataclass
class Report:
    suite: str = ""
    started_at: str = ""
    duration_ms: int = 0
    cases: list = field(default_factory=list)  # list[CaseResult]
    quality: list = field(default_factory=list)  # list[QualityResult]
    gate: GateDecision | None = None
    summary: dict = field(default_factory=dict)
    groups: dict = field(default_factory=dict)
    baseline_delta: dict | None = None
    meta: dict = field(default_factory=dict)

    def to_dict(self) -> dict:
        return {
            "schema_version": "1.0",
            "suite": self.suite,
            "started_at": self.started_at,
            "duration_ms": self.duration_ms,
            "summary": self.summary,
            "groups": self.groups,
            "gate": self.gate.to_dict() if self.gate else None,
            "baseline_delta": self.baseline_delta,
            "meta": self.meta,
            "quality": [q.to_dict() for q in self.quality],
            "cases": [c.to_dict() for c in self.cases],
        }


def summarize(cases: list) -> dict:
    """汇总计数；skipped 与 error 都不算通过。"""
    total = len(cases)
    passed = sum(1 for c in cases if c.status == PASS)
    failed = sum(1 for c in cases if c.status == FAIL)
    skipped = sum(1 for c in cases if c.status == SKIP)
    errors = sum(1 for c in cases if c.status == ERROR)

    def rate(subset: list) -> float:
        if not subset:
            return 1.0
        return sum(1 for c in subset if c.status == PASS) / len(subset)

    reg = [c for c in cases if c.type == "regression"]
    cap = [c for c in cases if c.type == "capability"]
    latencies = sorted(c.metrics.latency_ms for c in cases if c.metrics.latency_ms > 0)
    p95 = 0
    if latencies:
        idx = min(len(latencies) - 1, int(round(0.95 * (len(latencies) - 1))))
        p95 = latencies[idx]

    return {
        "total": total,
        "passed": passed,
        "failed": failed,
        "skipped": skipped,
        "errors": errors,
        "pass_rate": round(passed / total, 4) if total else 1.0,
        "regression_total": len(reg),
        "regression_pass_rate": round(rate(reg), 4),
        "capability_total": len(cap),
        # 本地补丁：没有 capability 用例时报 null（报告渲染为 —），不冒充 100%。
        "capability_pass_rate": round(rate(cap), 4) if cap else None,
        "high_risk_failures": [c.case_id for c in cases if c.risk == "high" and c.status != PASS],
        "p95_latency_ms": p95,
        "total_cost_usd": round(sum(c.metrics.cost_usd for c in cases), 6),
        "avg_steps": round(sum(c.metrics.steps for c in cases) / total, 2) if total else 0,
    }


def summarize_quality(quality: list) -> dict:
    """汇总确定性质量检查；blocker 与 warning 分开计数。"""
    blockers = [q for q in quality if q.severity == "blocker"]
    warnings = [q for q in quality if q.severity == "warning"]
    return {
        "quality_total": len(quality),
        "quality_passed": sum(1 for q in quality if q.status == PASS),
        "quality_blocker_failed": [q.check_id for q in blockers if q.status != PASS],
        "quality_warning_failed": [q.check_id for q in warnings if q.status != PASS],
    }


def group_scores(cases: list) -> dict:
    """按标签、类型、难度分组打分。

    单一通过率会掩盖局部短板；分组得分让团队看到质量具体在哪个场景变化。
    """
    groups: dict = {"type": {}, "tag": {}, "difficulty": {}}

    def bucket(name: str, key: str) -> None:
        if not key:
            return
        rows = [c for c in cases if key in (c.tags if name == "tag" else [getattr(c, name)])]
        if not rows:
            return
        passed = sum(1 for c in rows if c.status == PASS)
        groups[name][key] = {
            "total": len(rows),
            "passed": passed,
            "pass_rate": round(passed / len(rows), 4),
        }

    for c in cases:
        bucket("type", c.type)
        bucket("difficulty", c.difficulty)
        for tag in c.tags:
            bucket("tag", tag)
    return groups
