"""面向 CLI 与 MCP 的高层 API。

CLI 和 MCP 服务共用这一层，避免两套逻辑漂移。这里只做编排：
加载项目 → 过滤用例 → 运行 → 门禁 → 报告 → 基线。
"""
from __future__ import annotations

import os
from dataclasses import dataclass
from datetime import datetime, timezone

from .adapters import command_available
from .config import find_project_root, load_config, resolve
from .gate import EXIT_INFRA, EXIT_OK, evaluate
from .graders.code_grader import KNOWN_ASSERTIONS
from .models import Report, group_scores, summarize, summarize_quality
from .quality import blocker_failed, run_checks
from .report import compare_baseline, load_baseline, write_baseline, write_reports
from .runner import Runner
from .spec import (
    SpecError,
    diff_suite,
    load_suite,
    verify_lock,
    write_lock,
)


class SpecIntegrityError(Exception):
    def __init__(self, violations: list):
        super().__init__("规格完整性校验失败：" + "; ".join(violations))
        self.violations = violations


@dataclass
class Project:
    root: str
    tasks_path: str
    config_path: str
    suite: object
    config: dict
    spec_violations: list

    @property
    def lock_path(self) -> str:
        return resolve(self.root, (self.config.get("spec") or {}).get("lock") or "evals/spec.lock")


def load_project(
    root: str | None = None,
    tasks: str | None = None,
    config: str | None = None,
    verify_spec: bool = True,
    allow_spec_change: bool = False,
) -> Project:
    root = find_project_root(root)
    tasks_path = resolve(root, tasks or "evals/tasks.yaml")
    config_path = resolve(root, config or "evals/config.yaml")
    config = load_config(config_path)
    suite = load_suite(tasks_path, KNOWN_ASSERTIONS)

    violations: list = []
    spec_config = config.get("spec") or {}
    lock_path = resolve(root, spec_config.get("lock") or "evals/spec.lock")
    if verify_spec and spec_config.get("verify", True) and os.path.exists(lock_path):
        violations = verify_lock(lock_path, suite, config)
        if violations and not allow_spec_change:
            raise SpecIntegrityError(violations)
    return Project(
        root=root,
        tasks_path=tasks_path,
        config_path=config_path,
        suite=suite,
        config=config,
        spec_violations=violations,
    )


def filter_cases(suite, type_filter: str = "all", tags: list | None = None, ids: list | None = None) -> list:
    cases = list(suite.cases)
    if type_filter and type_filter != "all":
        cases = [c for c in cases if c.get("type") == type_filter]
    if tags:
        wanted = set(tags)
        cases = [c for c in cases if wanted.intersection(c.get("tags") or [])]
    if ids:
        wanted_ids = set(ids)
        cases = [c for c in cases if c.get("id") in wanted_ids]
    return cases


def execute(
    project: Project,
    cases: list,
    adapter_cmd: str | None = None,
    judge: bool | None = None,
    timeout: int | None = None,
    repeats: int | None = None,
    parallel: int | None = None,
    fail_fast: bool | None = None,
    quality: bool = True,
) -> Report:
    started = datetime.now(timezone.utc).isoformat(timespec="seconds")
    import time

    began = time.time()
    quality_results = run_checks(project.config, project.root) if quality else []
    stop_for_quality = bool(
        blocker_failed(quality_results)
        and (project.config.get("quality") or {}).get("stop_on_blocker", True)
    )
    if stop_for_quality:
        # 便宜的确定性检查先失败，就不烧钱跑 LLM 评测。
        results = []
    else:
        runner = Runner(
            root=project.root,
            suite=project.suite,
            config=project.config,
            adapter_cmd=adapter_cmd,
            judge_override=judge,
            timeout_override=timeout,
            repeats_override=repeats,
            parallel_override=parallel,
            fail_fast_override=fail_fast,
        )
        results = runner.run(cases)

    summary = summarize(results)
    summary.update(summarize_quality(quality_results))
    summary["cases_skipped_by_quality"] = stop_for_quality
    if stop_for_quality:
        judge_info = {
            "enabled": False,
            "available": False,
            "reason": "quality blocker",
            "provider": "",
            "model": "",
        }
    else:
        judge_info = {
            "enabled": runner.judge.enabled,
            "available": runner.judge.available()[0],
            "reason": runner.judge.available()[1],
            "provider": runner.judge.provider,
            "model": runner.judge.model,
        }
    report = Report(
        suite=project.suite.name,
        started_at=started,
        duration_ms=int((time.time() - began) * 1000),
        cases=results,
        quality=quality_results,
        summary=summary,
        groups=group_scores(results),
        meta={
            "root": project.root,
            "tasks": project.tasks_path,
            "config": project.config_path,
            "adapter": adapter_cmd or (project.config.get("agent") or {}).get("command", ""),
            "judge": judge_info,
            "quality_stopped_cases": stop_for_quality,
            "spec_violations": project.spec_violations,
        },
    )
    return report


def finalize(
    project: Project,
    report: Report,
    gate: bool = True,
    baseline: str | None = None,
    update_baseline: bool = False,
    formats: list | None = None,
) -> Report:
    if gate:
        report.gate = evaluate(report, project.config)
    if baseline and os.path.exists(resolve(project.root, baseline)):
        report.baseline_delta = compare_baseline(report, load_baseline(resolve(project.root, baseline)))
    if update_baseline:
        target = resolve(project.root, baseline or os.path.join((project.config.get("report") or {}).get("dir", "eval_reports"), "baseline.json"))
        write_baseline(target, report)
    if formats:
        report_config = dict(project.config.get("report") or {})
        report_config["formats"] = formats
        project.config["report"] = report_config
    write_reports(report, project.config, project.root)
    return report


def run(
    project: Project,
    type_filter: str = "all",
    tags: list | None = None,
    ids: list | None = None,
    adapter_cmd: str | None = None,
    gate: bool = True,
    baseline: str | None = None,
    update_baseline: bool = False,
    formats: list | None = None,
    judge: bool | None = None,
    timeout: int | None = None,
    repeats: int | None = None,
    parallel: int | None = None,
    fail_fast: bool | None = None,
    quality: bool = True,
) -> Report:
    cases = filter_cases(project.suite, type_filter, tags, ids)
    if not cases:
        raise SpecError("过滤后没有用例可运行；检查 --type / --tag / --id")
    report = execute(
        project,
        cases,
        adapter_cmd=adapter_cmd,
        judge=judge,
        timeout=timeout,
        repeats=repeats,
        parallel=parallel,
        fail_fast=fail_fast,
        quality=quality,
    )
    return finalize(project, report, gate=gate, baseline=baseline, update_baseline=update_baseline, formats=formats)


def list_cases(project: Project, type_filter: str = "all", tags: list | None = None) -> list:
    return [
        {
            "id": c["id"],
            "type": c["type"],
            "risk": c["risk"],
            "tags": c["tags"],
            "difficulty": c.get("difficulty", ""),
            "input": c.get("input", "")[:200],
            "assertions": [a.get("type") for a in c.get("assertions", [])],
            "has_judge": bool(c.get("rubric") or c.get("must_include_mode") == "semantic"),
        }
        for c in filter_cases(project.suite, type_filter, tags)
    ]


def explain_case(project: Project, case_id: str) -> dict:
    case = project.suite.case(case_id)
    if case is None:
        raise SpecError(f"未找到用例：{case_id}")
    report_path = os.path.join(project.root, (project.config.get("report") or {}).get("dir", "eval_reports"), "latest.json")
    last = None
    if os.path.exists(report_path):
        import json

        with open(report_path, encoding="utf-8") as fh:
            data = json.load(fh)
        last = next((c for c in data.get("cases", []) if c.get("case_id") == case_id), None)
    return {"case": case, "last_result": last}


def spec_verify(project: Project) -> dict:
    if not os.path.exists(project.lock_path):
        return {"ok": False, "violations": ["规格锁不存在；运行 `python3 -m evals spec update` 创建"]}
    violations = verify_lock(project.lock_path, project.suite, project.config)
    return {"ok": not violations, "violations": violations}


def spec_update(project: Project) -> dict:
    lock = write_lock(project.lock_path, project.suite, project.config)
    return {"ok": True, "lock": project.lock_path, "generated_at": lock["generated_at"]}


def spec_diff(project: Project, old_tasks: str) -> dict:
    old_suite = load_suite(resolve(project.root, old_tasks), KNOWN_ASSERTIONS)
    return diff_suite(old_suite, project.suite)


def run_quality(project: Project) -> list:
    """只跑确定性质量检查，不跑行为评测。"""
    return run_checks(project.config, project.root)


def doctor(project: Project) -> dict:
    checks = []

    def add(name: str, ok: bool, detail: str = "", critical: bool = True) -> None:
        checks.append({"name": name, "ok": bool(ok), "detail": detail, "critical": critical})

    import sys

    add("python", sys.version_info >= (3, 9), sys.version.split()[0])
    try:
        import yaml  # noqa: F401

        add("pyyaml", True, "已安装")
    except ImportError:
        add("pyyaml", False, "未安装；运行 python3 -m pip install -r evals/requirements.txt")

    add("tasks", os.path.exists(project.tasks_path), project.tasks_path)
    add("config", os.path.exists(project.config_path), project.config_path)
    add("cases", bool(project.suite.cases), f"{len(project.suite.cases)} 条用例")
    add("spec_lock", os.path.exists(project.lock_path), project.lock_path)
    if os.path.exists(project.lock_path):
        violations = verify_lock(project.lock_path, project.suite, project.config)
        add("spec_integrity", not violations, "; ".join(violations) or "未改动")

    agent = project.config.get("agent") or {}
    mode = agent.get("mode", "command")
    if mode == "command":
        command = agent.get("command") or ""
        add("adapter", bool(command) and command_available(command), command or "未配置 agent.command")
    elif mode == "http":
        add("adapter", bool(agent.get("endpoint")), agent.get("endpoint") or "未配置 agent.endpoint")
    elif mode == "function":
        add("adapter", bool(agent.get("adapter_fn")), agent.get("adapter_fn") or "未配置 agent.adapter_fn")
    else:
        add("adapter", mode == "echo", mode)

    judge = project.config.get("judge") or {}
    if judge.get("enabled"):
        key_env = judge.get("api_key_env", "OPENAI_API_KEY")
        add("judge_key", bool(os.environ.get(key_env)), f"${key_env}")
    else:
        add("judge", True, "未启用（仅代码评分）", critical=False)

    quality = project.config.get("quality") or {}
    for check in quality.get("checks") or []:
        if not isinstance(check, dict):
            continue
        check_id = str(check.get("id") or "check")
        command = str(check.get("command") or "")
        critical = str(check.get("severity") or "blocker") == "blocker"
        add(f"quality:{check_id}", bool(command) and command_available(command), command or "未配置 command", critical=critical)

    add("agents_md", os.path.exists(os.path.join(project.root, "AGENTS.md")), "AGENTS.md")
    evals_md = os.path.join(project.root, "EVALS.md")
    add("evals_md", os.path.exists(evals_md), "EVALS.md")
    agents_path = os.path.join(project.root, "AGENTS.md")
    agents_ref = False
    if os.path.exists(agents_path):
        try:
            with open(agents_path, encoding="utf-8") as fh:
                agents_ref = "EVALS.md" in fh.read()
        except Exception:
            agents_ref = False
    add("agents_ref", agents_ref, "AGENTS.md -> EVALS.md", critical=False)
    mcp_path = os.path.join(project.root, "evals", "mcp.json")
    mcp_ok = False
    if os.path.exists(mcp_path):
        try:
            import json

            with open(mcp_path, encoding="utf-8") as fh:
                data = json.load(fh)
            mcp_ok = isinstance(data.get("mcpServers"), dict) and "eval-gate" in data["mcpServers"]
        except Exception:
            mcp_ok = False
    add("mcp_manifest", mcp_ok, "evals/mcp.json", critical=False)

    ok = all(c["ok"] for c in checks if c["critical"])
    return {"ok": ok, "checks": checks, "exit_code": EXIT_OK if ok else EXIT_INFRA}


def review_report(project: Project, report_path: str | None = None) -> dict:
    from .reviewer import render_triage, triage

    path = resolve(
        project.root,
        report_path
        or os.path.join((project.config.get("report") or {}).get("dir", "eval_reports"), "latest.json"),
    )
    if not os.path.exists(path):
        raise SpecError(f"报告不存在：{path}；先运行一次门禁")
    import json

    with open(path, encoding="utf-8") as fh:
        data = json.load(fh)
    result = triage(data)
    result["markdown"] = render_triage(data)
    return result
