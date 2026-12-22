"""命令行入口：``python3 -m evals <命令>``。

命令与退出码都是稳定契约，编程智能体只需记住一条：
**退出码 0 才算完成。**
"""
from __future__ import annotations

import argparse
import json
import os
import sys

from . import api
from .config import find_project_root
from .gate import EXIT_GATE, EXIT_INFRA, EXIT_JUDGE, EXIT_OK, EXIT_SPEC, EXIT_USAGE, has_infrastructure_error
from .graders.judge import Judge
from .quality import QualityConfigError, blocker_failed
from .report import render_console
from .spec import SpecError


def _print_json(value) -> None:
    print(json.dumps(value, ensure_ascii=False, indent=2))


def _formats(args) -> list | None:
    formats = list(args.format or [])
    if args.json and "json" not in formats:
        formats.append("json")
    if args.junit and "junit" not in formats:
        formats.append("junit")
    if args.sarif and "sarif" not in formats:
        formats.append("sarif")
    return formats or None


def _build_parser() -> argparse.ArgumentParser:
    common = argparse.ArgumentParser(add_help=False)
    common.add_argument("--root", default=None, help="项目根目录（默认向上查找 evals/tasks.yaml）")
    common.add_argument("--tasks", default=None, help="评测集路径（默认 evals/tasks.yaml）")
    common.add_argument("--config", default=None, help="配置文件路径（默认 evals/config.yaml）")
    common.add_argument("--allow-spec-change", action="store_true", help="允许规格与锁不一致（仅限人工审查场景）")
    common.add_argument("--no-spec-check", action="store_true", help="跳过规格完整性校验（不推荐）")
    common.add_argument("--quiet", action="store_true", help="只输出最终 JSON")
    common.add_argument("--verbose", action="store_true", help="输出期望值/实际值等细节")
    common.add_argument("--json", action="store_true", help="输出机器可读 JSON（stdout 只放 JSON）")

    run_common = argparse.ArgumentParser(add_help=False, parents=[common])
    run_common.add_argument("--type", default="all", choices=["all", "regression", "capability"])
    run_common.add_argument("--tag", action="append", default=[], help="只跑含该标签的用例，可重复")
    run_common.add_argument("--id", action="append", default=[], help="只跑指定用例，可重复")
    run_common.add_argument("--adapter-cmd", default=None, help="覆盖 config 里的适配器命令")
    run_common.add_argument("--judge", dest="judge", action="store_true", default=None, help="强制启用 LLM 裁判")
    run_common.add_argument("--no-judge", dest="judge", action="store_false", help="强制关闭 LLM 裁判")
    run_common.add_argument("--timeout", type=int, default=None, help="单用例超时（毫秒）")
    run_common.add_argument("--repeats", type=int, default=None, help="每条用例重复次数（pass@k / pass^k）")
    run_common.add_argument("--parallel", type=int, default=None, help="并行度")
    run_common.add_argument("--fail-fast", action="store_true", default=None, help="首个失败即停止")
    run_common.add_argument("--no-quality", action="store_true", help="跳过 lint/test/重复率等确定性质量检查")
    run_common.add_argument("--baseline", default=None, help="基线 JSON 路径，用于对比趋势")
    run_common.add_argument("--update-baseline", action="store_true", help="把本次结果写成基线")
    run_common.add_argument("--format", action="append", default=[], choices=["console", "json", "markdown", "junit", "sarif"])
    run_common.add_argument("--junit", action="store_true", help="生成 JUnit XML")
    run_common.add_argument("--sarif", action="store_true", help="生成 SARIF 2.1.0")

    parser = argparse.ArgumentParser(
        prog="evals",
        description="eval-scaffold 门禁：跑评测、判门禁、出报告。退出码 0 才算完成。",
    )
    sub = parser.add_subparsers(dest="command")

    gate = sub.add_parser("gate", parents=[run_common], help="跑评测并判门禁（默认命令）")
    gate.set_defaults(func=_cmd_gate)

    run = sub.add_parser("run", parents=[run_common], help="只跑评测并出报告，不判门禁")
    run.add_argument("--gate", action="store_true", help="同时判门禁")
    run.set_defaults(func=_cmd_run)

    lst = sub.add_parser("list", parents=[common], help="列出用例")
    lst.add_argument("--type", default="all", choices=["all", "regression", "capability"])
    lst.add_argument("--tag", action="append", default=[])
    lst.set_defaults(func=_cmd_list)

    doctor = sub.add_parser("doctor", parents=[common], help="体检：配置、适配器、规格锁、裁判、质量检查")
    doctor.set_defaults(func=_cmd_doctor)

    quality = sub.add_parser("quality", parents=[common], help="只跑 lint/test/重复率等确定性质量检查")
    quality.set_defaults(func=_cmd_quality)

    spec = sub.add_parser("spec", parents=[common], help="规格完整性：verify / update / diff")
    spec_sub = spec.add_subparsers(dest="spec_command", required=True)
    spec_verify = spec_sub.add_parser("verify", parents=[common], help="校验规格是否被改动")
    spec_verify.set_defaults(func=_cmd_spec_verify)
    spec_update = spec_sub.add_parser("update", parents=[common], help="人工确认后更新规格锁")
    spec_update.set_defaults(func=_cmd_spec_update)
    spec_diff = spec_sub.add_parser("diff", parents=[common], help="对比当前规格与旧版本")
    spec_diff.add_argument("--from", dest="from_tasks", required=True, help="旧版 tasks.yaml")
    spec_diff.set_defaults(func=_cmd_spec_diff)

    review = sub.add_parser("review", parents=[common], help="对最近一次报告做失败分诊")
    review.add_argument("--report", default=None, help="报告路径（默认 eval_reports/latest.json）")
    review.add_argument("--suggest", default=None, help="为指定用例生成 regression 用例骨架")
    review.set_defaults(func=_cmd_review)

    judge = sub.add_parser("judge", parents=[common], help="裁判校准")
    judge_sub = judge.add_subparsers(dest="judge_command", required=True)
    calibrate = judge_sub.add_parser("calibrate", parents=[common], help="用人工标注校准裁判")
    calibrate.add_argument("--labels", required=True, help="JSONL 标注文件")
    calibrate.set_defaults(func=_cmd_judge_calibrate)

    mcp = sub.add_parser("mcp", parents=[common], help="启动 MCP stdio 服务")
    mcp.set_defaults(func=_cmd_mcp)

    return parser


def _load(args):
    return api.load_project(
        root=args.root,
        tasks=args.tasks,
        config=args.config,
        verify_spec=not args.no_spec_check,
        allow_spec_change=args.allow_spec_change,
    )


def _load_diagnostic(args):
    """诊断类命令不因规格被改动而提前退出，先把问题展示出来。"""
    return api.load_project(
        root=args.root,
        tasks=args.tasks,
        config=args.config,
        verify_spec=False,
        allow_spec_change=True,
    )


def _finish(report, args, gate: bool) -> int:
    if not args.quiet and not args.json and "json" not in (args.format or []):
        print(render_console(report, verbose=args.verbose))
    else:
        _print_json(report.to_dict())
    if gate:
        if report.gate and not report.gate.ok:
            if has_infrastructure_error(report.cases):
                return EXIT_INFRA
            return report.gate.exit_code
        return EXIT_OK
    if has_infrastructure_error(report.cases):
        return EXIT_INFRA
    return EXIT_OK


def _cmd_gate(args) -> int:
    project = _load(args)
    report = api.run(
        project,
        type_filter=args.type,
        tags=args.tag,
        ids=args.id,
        adapter_cmd=args.adapter_cmd,
        gate=True,
        baseline=args.baseline,
        update_baseline=args.update_baseline,
        formats=_formats(args),
        judge=args.judge,
        timeout=args.timeout,
        repeats=args.repeats,
        parallel=args.parallel,
        fail_fast=args.fail_fast,
        quality=not args.no_quality,
    )
    return _finish(report, args, gate=True)


def _cmd_run(args) -> int:
    project = _load(args)
    report = api.run(
        project,
        type_filter=args.type,
        tags=args.tag,
        ids=args.id,
        adapter_cmd=args.adapter_cmd,
        gate=bool(args.gate),
        baseline=args.baseline,
        update_baseline=args.update_baseline,
        formats=_formats(args),
        judge=args.judge,
        timeout=args.timeout,
        repeats=args.repeats,
        parallel=args.parallel,
        fail_fast=args.fail_fast,
        quality=not args.no_quality,
    )
    return _finish(report, args, gate=bool(args.gate))


def _cmd_list(args) -> int:
    project = _load_diagnostic(args)
    cases = api.list_cases(project, args.type, args.tag)
    if args.json:
        _print_json(cases)
    else:
        for case in cases:
            judge = " judge" if case["has_judge"] else ""
            print(
                f"{case['id']:<24} {case['type']:<11} {case['risk']:<6} "
                f"{','.join(case['tags']) or '-':<24}{judge}  {case['input']}"
            )
    return EXIT_OK


def _cmd_doctor(args) -> int:
    project = _load_diagnostic(args)
    result = api.doctor(project)
    if args.json:
        _print_json(result)
    else:
        for check in result["checks"]:
            marker = "OK  " if check["ok"] else ("FAIL" if check["critical"] else "WARN")
            print(f"[{marker}] {check['name']:<16} {check['detail']}")
        print("doctor:", "PASS ✅" if result["ok"] else "FAIL ❌")
    return EXIT_OK if result["ok"] else EXIT_INFRA


def _cmd_quality(args) -> int:
    project = _load_diagnostic(args)
    results = api.run_quality(project)
    failed = blocker_failed(results)
    payload = {
        "ok": not failed,
        "exit_code": EXIT_OK if not failed else EXIT_GATE,
        "checks": [q.to_dict() for q in results],
    }
    if args.json:
        _print_json(payload)
    else:
        for check in results:
            marker = "PASS" if check.status == "pass" else ("FAIL" if check.severity == "blocker" else "WARN")
            print(f"[{marker}] {check.check_id:<20} {check.command}  ({check.duration_ms}ms)")
        print("quality:", "PASS ✅" if not failed else "FAIL ❌")
    return payload["exit_code"]


def _cmd_spec_verify(args) -> int:
    project = _load_diagnostic(args)
    result = api.spec_verify(project)
    _print_json(result)
    return EXIT_OK if result["ok"] else EXIT_SPEC


def _cmd_spec_update(args) -> int:
    project = _load_diagnostic(args)
    result = api.spec_update(project)
    _print_json(result)
    return EXIT_OK


def _cmd_spec_diff(args) -> int:
    project = _load_diagnostic(args)
    result = api.spec_diff(project, args.from_tasks)
    _print_json(result)
    return EXIT_OK


def _cmd_review(args) -> int:
    project = _load_diagnostic(args)
    result = api.review_report(project, args.report)
    if args.suggest:
        from .reviewer import suggest_regression

        explained = api.explain_case(project, args.suggest)
        last = explained.get("last_result") or {}
        failures = last.get("failures") or []
        if not failures:
            raise SpecError(f"用例 {args.suggest} 最近一次没有失败记录")
        print(suggest_regression(explained["case"], failures[0]))
        return EXIT_OK
    print(result["markdown"])
    return EXIT_OK


def _cmd_judge_calibrate(args) -> int:
    project = _load(args)
    judge = Judge(project.config)
    result = judge.calibrate(args.labels)
    _print_json(result)
    if result.get("total", 0) == 0:
        return EXIT_USAGE
    return EXIT_OK if result["agreement"] >= result.get("min_agreement", 0.8) else EXIT_JUDGE


def _cmd_mcp(args) -> int:
    from .mcp_server import serve

    root = args.root or os.getcwd()
    try:
        root = find_project_root(root)
    except SpecError:
        pass
    return serve(root)


def main(argv: list | None = None) -> int:
    parser = _build_parser()
    args = parser.parse_args(argv)
    if not getattr(args, "command", None):
        args = parser.parse_args(["gate", *(argv if argv is not None else sys.argv[1:])])
    try:
        return args.func(args)
    except api.SpecIntegrityError as exc:
        print("规格完整性校验失败（退出码 4）：", file=sys.stderr)
        for violation in exc.violations:
            print(f"  - {violation}", file=sys.stderr)
        print(
            "如果这是人工批准的规格变更，请运行：python3 -m evals spec update",
            file=sys.stderr,
        )
        return EXIT_SPEC
    except SpecError as exc:
        print(f"配置/规格错误（退出码 2）：{exc}", file=sys.stderr)
        return EXIT_USAGE
    except QualityConfigError as exc:
        print(f"质量检查配置错误（退出码 2）：{exc}", file=sys.stderr)
        return EXIT_USAGE
    except Exception as exc:  # noqa: BLE001 - 运行器/适配器错误统一归为基础设施
        from .runner import RunnerError

        if isinstance(exc, RunnerError):
            print(f"基础设施错误（退出码 3）：{exc}", file=sys.stderr)
            return EXIT_INFRA
        print(f"未预期错误（退出码 3）：{exc}", file=sys.stderr)
        return EXIT_INFRA


if __name__ == "__main__":
    sys.exit(main())
