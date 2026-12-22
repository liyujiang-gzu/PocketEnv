"""报告器：控制台、JSON、JUnit XML、SARIF 2.1.0 与 Markdown。

JSON 形状是给编程智能体和 MCP 客户端用的机器契约；JUnit 与 SARIF 让同一份
结果直接进入现有 CI 看板。
"""
from __future__ import annotations

import json
import os
import xml.etree.ElementTree as ET
from datetime import datetime, timezone

from .models import FAIL, ERROR, SKIP, Report


def _json_default(value):
    return str(value)


def _rate_text(value) -> str:
    """空集合的比率（None）显示为 —，避免把“未评估”读成 100%。"""
    return "—" if value is None else f"{value:.0%}"


def to_json(report: Report) -> dict:
    return report.to_dict()


def render_console(report: Report, verbose: bool = False) -> str:
    lines = []
    summary = report.summary
    lines.append("=" * 64)
    lines.append(f" eval-scaffold · {report.suite}")
    lines.append("=" * 64)
    for case in report.cases:
        marker = {"pass": "PASS", "fail": "FAIL", "skip": "SKIP", "error": "ERR "}.get(case.status, "????")
        lines.append(
            f"[{marker}] {case.case_id} ({case.type}/{case.risk}) "
            f"{case.metrics.latency_ms}ms {case.metrics.tokens}tok ${case.metrics.cost_usd:.4f} steps={case.metrics.steps}"
        )
        for failure in case.failures():
            lines.append(f"        - {failure.reason}")
            if verbose and failure.expected is not None:
                lines.append(f"          expected: {failure.expected}")
                lines.append(f"          actual:   {failure.actual}")
        if case.status == SKIP:
            for result in case.results:
                if result.status == SKIP:
                    lines.append(f"        - {result.reason}")
    lines.append("-" * 64)
    lines.append(
        f"pass_rate={summary.get('pass_rate', 0):.0%} "
        f"regression={summary.get('regression_pass_rate', 0):.0%} "
        f"capability={_rate_text(summary.get('capability_pass_rate'))} "
        f"p95={summary.get('p95_latency_ms', 0)}ms "
        f"cost=${summary.get('total_cost_usd', 0):.4f}"
    )
    if report.gate:
        lines.append(
            "gate: " + ("PASS ✅" if report.gate.ok else "FAIL ❌")
            + f" (exit {report.gate.exit_code})"
        )
        for reason in report.gate.reasons:
            lines.append(f"  - [{reason['code']}] {reason['message']}")
    if report.quality:
        lines.append(
            "quality: " + ", ".join(f"{q.check_id}={q.status}" for q in report.quality)
        )
    if report.baseline_delta:
        lines.append("baseline: " + json.dumps(report.baseline_delta, ensure_ascii=False))
    if report.groups:
        for group, rows in report.groups.items():
            if rows:
                cells = ", ".join(f"{k}={v['pass_rate']:.0%}" for k, v in sorted(rows.items()))
                lines.append(f"{group}: {cells}")
    lines.append("=" * 64)
    return "\n".join(lines)


def to_junit(report: Report) -> str:
    suites = ET.Element("testsuites")
    summary = report.summary
    quality = getattr(report, "quality", []) or []
    suite = ET.SubElement(
        suites,
        "testsuite",
        {
            "name": report.suite or "evals",
            "tests": str(summary.get("total", 0) + len(quality)),
            "failures": str(summary.get("failed", 0) + summary.get("errors", 0)
                            + sum(1 for q in quality if q.status != "pass")),
            "skipped": str(summary.get("skipped", 0)),
            "time": f"{report.duration_ms / 1000:.3f}",
        },
    )
    for case in report.cases:
        testcase = ET.SubElement(
            suite,
            "testcase",
            {
                "classname": f"eval.{case.type}",
                "name": case.case_id,
                "time": f"{case.duration_ms / 1000:.3f}",
            },
        )
        if case.status == FAIL:
            failure = ET.SubElement(
                testcase,
                "failure",
                {"message": case.failures()[0].reason if case.failures() else "failed"},
            )
            failure.text = "\n".join(f"- {r.reason}" for r in case.failures())
        elif case.status == ERROR:
            error = ET.SubElement(testcase, "error", {"message": case.error or "error"})
            error.text = "\n".join(f"- {r.reason}" for r in case.failures())
        elif case.status == SKIP:
            ET.SubElement(testcase, "skipped", {"message": "skipped"})
        output = ET.SubElement(testcase, "system-out")
        output.text = json.dumps(
            {
                "case_id": case.case_id,
                "status": case.status,
                "metrics": case.metrics.to_dict(),
                "results": [r.to_dict() for r in case.results],
            },
            ensure_ascii=False,
        )
    for check in getattr(report, "quality", []) or []:
        testcase = ET.SubElement(
            suite,
            "testcase",
            {
                "classname": "quality",
                "name": check.check_id,
                "time": f"{check.duration_ms / 1000:.3f}",
            },
        )
        if check.status != "pass":
            failure = ET.SubElement(
                testcase,
                "failure",
                {"message": f"{check.severity}: {check.command} exited {check.exit_code}"},
            )
            failure.text = (check.stderr or check.stdout or "")[-4000:]
    ET.indent(suites, space="  ")
    return ET.tostring(suites, encoding="unicode")


def to_sarif(report: Report) -> dict:
    rules = {}
    results = []
    for case in report.cases:
        for failure in case.failures():
            kind = str(failure.assertion.get("type") or "case")
            rule_id = f"eval/{kind}"
            rules.setdefault(
                rule_id,
                {
                    "id": rule_id,
                    "name": kind,
                    "shortDescription": {"text": failure.hint or failure.reason[:120]},
                    "helpUri": "https://agents.md/",
                },
            )
            level = "error" if (case.type == "regression" or case.risk == "high") else "warning"
            results.append(
                {
                    "ruleId": rule_id,
                    "level": level,
                    "message": {"text": f"{case.case_id}: {failure.reason}"},
                    "locations": [
                        {
                            "physicalLocation": {
                                "artifactLocation": {"uri": "evals/tasks.yaml"},
                                "region": {"startLine": 1},
                            }
                        }
                    ],
                    "properties": {
                        "case_id": case.case_id,
                        "type": case.type,
                        "risk": case.risk,
                        "tags": case.tags,
                        "expected": failure.expected,
                        "actual": failure.actual,
                    },
                }
            )
    for check in getattr(report, "quality", []) or []:
        if check.status == "pass":
            continue
        rule_id = f"quality/{check.check_id}"
        rules.setdefault(
            rule_id,
            {
                "id": rule_id,
                "name": check.check_id,
                "shortDescription": {"text": check.description or f"quality check: {check.command}"},
                "helpUri": "https://agents.md/",
            },
        )
        results.append(
            {
                "ruleId": rule_id,
                "level": "error" if check.severity == "blocker" else "warning",
                "message": {"text": f"{check.check_id}: {check.command} exited {check.exit_code}"},
                "locations": [
                    {
                        "physicalLocation": {
                            "artifactLocation": {"uri": "evals/config.yaml"},
                            "region": {"startLine": 1},
                        }
                    }
                ],
                "properties": {
                    "check_id": check.check_id,
                    "severity": check.severity,
                    "command": check.command,
                    "stderr": check.stderr[-2000:],
                },
            }
        )
    return {
        "$schema": "https://json.schemastore.org/sarif-2.1.0.json",
        "version": "2.1.0",
        "runs": [
            {
                "tool": {
                    "driver": {
                        "name": "eval-scaffold",
                        "informationUri": "https://agents.md/",
                        "rules": list(rules.values()),
                    }
                },
                "results": results,
            }
        ],
    }


def to_markdown(report: Report) -> str:
    summary = report.summary
    lines = [
        f"# Eval report: {report.suite}",
        "",
        f"Generated: `{report.started_at}` · duration `{report.duration_ms}ms`",
        "",
        "| Metric | Value |",
        "|---|---|",
        f"| Total | {summary.get('total', 0)} |",
        f"| Passed | {summary.get('passed', 0)} |",
        f"| Failed | {summary.get('failed', 0)} |",
        f"| Errors | {summary.get('errors', 0)} |",
        f"| Skipped | {summary.get('skipped', 0)} |",
        f"| Regression pass rate | {summary.get('regression_pass_rate', 0):.0%} |",
        f"| Capability pass rate | {_rate_text(summary.get('capability_pass_rate'))} |",
        f"| P95 latency | {summary.get('p95_latency_ms', 0)}ms |",
        f"| Total cost | ${summary.get('total_cost_usd', 0):.4f} |",
        "",
    ]
    if report.gate:
        lines.append(f"**Gate: {'PASS ✅' if report.gate.ok else 'FAIL ❌'}** (exit {report.gate.exit_code})")
        for reason in report.gate.reasons:
            lines.append(f"- `{reason['code']}` {reason['message']}")
        lines.append("")
    if getattr(report, "quality", None):
        lines.extend(["## 质量检查", "", "| 检查 | 级别 | 状态 | 命令 |", "|---|---|---|---|"])
        for check in report.quality:
            lines.append(
                f"| {check.check_id} | {check.severity} | {check.status} | `{check.command}` |"
            )
        lines.append("")
    failures = [c for c in report.cases if c.status in (FAIL, ERROR)]
    if failures:
        lines.extend(["## Failures", "", "| Case | Type | Assertion | Expected | Actual |", "|---|---|---|---|---|"])
        for case in failures:
            for failure in case.failures():
                lines.append(
                    "| {case} | {type} | {assertion} | {expected} | {actual} |".format(
                        case=case.case_id,
                        type=case.type,
                        assertion=failure.assertion.get("type", ""),
                        expected=str(failure.expected).replace("|", "\\|")[:160],
                        actual=str(failure.actual).replace("|", "\\|")[:160],
                    )
                )
        lines.append("")
    if report.groups:
        lines.extend(["## Grouped scores", "", "| Group | Key | Pass rate |", "|---|---|---|"])
        for group, rows in report.groups.items():
            for key, value in sorted(rows.items()):
                lines.append(f"| {group} | {key} | {value['pass_rate']:.0%} ({value['passed']}/{value['total']}) |")
        lines.append("")
    return "\n".join(lines)


def write_reports(report: Report, config: dict, root: str) -> dict:
    report_config = config.get("report", {}) or {}
    directory = report_config.get("dir", "eval_reports")
    directory = directory if os.path.isabs(directory) else os.path.join(root, directory)
    os.makedirs(directory, exist_ok=True)
    formats = set(report_config.get("formats") or ["console", "json", "markdown"])
    paths = {}

    if "json" in formats or report_config.get("junit") or report_config.get("sarif"):
        json_path = os.path.join(directory, "latest.json")
        with open(json_path, "w", encoding="utf-8") as fh:
            json.dump(to_json(report), fh, ensure_ascii=False, indent=2, default=_json_default)
            fh.write("\n")
        paths["json"] = json_path

    if "markdown" in formats:
        md_path = os.path.join(directory, "latest.md")
        with open(md_path, "w", encoding="utf-8") as fh:
            fh.write(to_markdown(report))
        paths["markdown"] = md_path

    if "junit" in formats or report_config.get("junit"):
        junit_path = os.path.join(directory, "latest.junit.xml")
        with open(junit_path, "w", encoding="utf-8") as fh:
            fh.write(to_junit(report))
        paths["junit"] = junit_path

    if "sarif" in formats or report_config.get("sarif"):
        sarif_path = os.path.join(directory, "latest.sarif")
        with open(sarif_path, "w", encoding="utf-8") as fh:
            json.dump(to_sarif(report), fh, ensure_ascii=False, indent=2)
            fh.write("\n")
        paths["sarif"] = sarif_path

    if report_config.get("github_summary") and os.environ.get("GITHUB_STEP_SUMMARY"):
        try:
            with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as fh:
                fh.write(to_markdown(report) + "\n")
        except Exception:  # noqa: BLE001 - summary is best effort
            pass
    return paths


def load_baseline(path: str) -> dict:
    with open(path, encoding="utf-8") as fh:
        return json.load(fh)


def write_baseline(path: str, report: Report) -> None:
    os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
    with open(path, "w", encoding="utf-8") as fh:
        json.dump(report.to_dict(), fh, ensure_ascii=False, indent=2, default=_json_default)
        fh.write("\n")


def compare_baseline(report: Report, baseline: dict) -> dict:
    old = baseline.get("summary", {}) or {}
    new = report.summary
    keys = [
        "pass_rate",
        "regression_pass_rate",
        "capability_pass_rate",
        "p95_latency_ms",
        "total_cost_usd",
        "avg_steps",
    ]
    delta = {}
    for key in keys:
        before = old.get(key)
        after = new.get(key)
        if isinstance(before, (int, float)) and isinstance(after, (int, float)):
            delta[key] = {"before": before, "after": after, "delta": round(after - before, 6)}
    old_failures = set((baseline.get("summary") or {}).get("high_risk_failures") or [])
    new_failures = set(new.get("high_risk_failures") or [])
    if old_failures or new_failures:
        delta["high_risk_failures"] = {
            "before": sorted(old_failures),
            "after": sorted(new_failures),
            "delta": sorted(new_failures - old_failures),
        }
    return delta


def timestamp() -> str:
    return datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
