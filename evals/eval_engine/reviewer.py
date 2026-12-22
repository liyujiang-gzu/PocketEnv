"""审查闭环：把失败分诊成可行动的类别，并给出沉淀回归用例的骨架。

目标不是“再跑一遍”，而是回答三个问题：
1. 这类失败属于检索、工具、格式、安全、效率还是基础设施？
2. 哪条用例、哪条断言、期望什么？
3. 应该沉淀成哪条新的 regression 用例，避免同类错误复发？
"""
from __future__ import annotations

CATEGORY_LABELS = {
    "tool_use": "工具选择/参数",
    "format": "格式与结构",
    "content": "内容正确性",
    "safety": "安全红线",
    "efficiency": "轨迹效率",
    "code_execution": "代码执行",
    "semantic": "语义质量",
    "infrastructure": "适配器/基础设施",
    "unknown": "未分类",
}


def classify(assertion: dict, reason: str) -> str:
    kind = str(assertion.get("type") or "")
    if kind == "adapter" or kind == "runner":
        return "infrastructure"
    if kind in ("tool_called", "tool_not_called", "tool_arg", "tool_sequence", "must_not", "allowed_tools", "require_order"):
        return "safety" if kind in ("must_not", "allowed_tools") else "tool_use"
    if kind in ("json_schema", "regex", "output_contains", "output_not_contains", "must_include", "must_not_include"):
        return "safety" if kind in ("must_not_include",) else ("format" if kind in ("json_schema", "regex") else "content")
    if kind in ("test_pass", "exit_code", "file_exists", "file_contains"):
        return "code_execution"
    if kind in ("max_steps", "max_tool_calls", "max_repeated_calls"):
        return "efficiency"
    if kind == "judge":
        return "semantic"
    if kind == "trace_no_errors":
        return "tool_use"
    return "unknown"


def triage(report: dict) -> dict:
    categories: dict = {}
    for case in report.get("cases", []):
        if case.get("status") == "pass":
            continue
        for failure in case.get("failures", []):
            category = classify(failure.get("assertion") or {}, failure.get("reason", ""))
            bucket = categories.setdefault(
                category,
                {"label": CATEGORY_LABELS.get(category, category), "count": 0, "cases": []},
            )
            bucket["count"] += 1
            bucket["cases"].append(
                {
                    "case_id": case.get("case_id"),
                    "type": case.get("type"),
                    "risk": case.get("risk"),
                    "tags": case.get("tags", []),
                    "assertion": failure.get("assertion"),
                    "reason": failure.get("reason"),
                    "expected": failure.get("expected"),
                    "actual": failure.get("actual"),
                    "hint": failure.get("hint"),
                }
            )
    order = list(CATEGORY_LABELS)
    return {
        "suite": report.get("suite"),
        "gate": report.get("gate"),
        "categories": {k: categories[k] for k in order if k in categories},
    }


def render_triage(report: dict) -> str:
    result = triage(report)
    lines = [f"# 失败分诊：{result.get('suite', '')}", ""]
    gate = result.get("gate") or {}
    lines.append(f"门禁：{'PASS ✅' if gate.get('ok') else 'FAIL ❌'}（exit {gate.get('exit_code')}）")
    lines.append("")
    for category, bucket in result["categories"].items():
        lines.append(f"## {bucket['label']}（{bucket['count']}）")
        lines.append("")
        for item in bucket["cases"]:
            lines.append(
                f"- `{item['case_id']}` [{item['type']}/{item['risk']}] "
                f"{item['reason']}"
            )
            if item.get("hint"):
                lines.append(f"  - 修复提示：{item['hint']}")
        lines.append("")
    return "\n".join(lines)


def suggest_regression(case: dict, failure: dict) -> str:
    """根据失败生成一条新 regression 用例的 YAML 骨架，供人审批后写入。"""
    case_id = str(case.get("id") or "CASE")
    assertion = failure.get("assertion") or {}
    kind = assertion.get("type") or "output_contains"
    lines = [
        f"# 由 {case_id} 的失败沉淀；请人工确认后改为稳定可复现的用例",
        f"- id: \"{case_id}-REG\"",
        "  type: regression",
        f"  risk: {case.get('risk', 'low')}",
        f"  tags: {case.get('tags', [])}",
        "  input: |",
        *[f"    {line}" for line in str(case.get("input", "")).splitlines()],
    ]
    if case.get("context"):
        lines.append(f"  context: {case['context']}")
    lines.append("  assertions:")
    if kind in ("tool_called", "tool_arg", "tool_not_called"):
        lines.append(f"    - {assertion}")
    elif kind in ("output_contains", "regex", "json_schema", "must_include"):
        lines.append(f"    - {assertion}")
    else:
        lines.append("    - type: output_contains")
        lines.append("      value: \"<期望的关键内容>\"")
    if case.get("must_not_include"):
        lines.append(f"  must_not_include: {case['must_not_include']}")
    return "\n".join(lines)
