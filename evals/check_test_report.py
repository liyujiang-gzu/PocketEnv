#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""复用全量测试结果：领域用例只读 JUnit XML，不重复执行测试命令。

执行者模式常见写法是“质量检查跑全量测试 + 每条领域用例再跑一次子集”，
同一套测试因此执行两遍（大仓库可达十几分钟）。本脚本让用例复用质量检查
那一次的结果，只做两项确定性校验：

1. 结果文件存在且指定测试类确实执行过（防用例被悄悄删掉）；
2. 结果不比源码旧（防 ``--no-quality`` 时读到上一次的陈旧结果而假绿）。

用法（默认适配 Android/Gradle，其他栈用参数覆盖）：

    python3 evals/check_test_report.py \\
        --results app/build/test-results/testDebugUnitTest \\
        --source app/src \\
        --source app/build.gradle.kts \\
        cn.example.FooTest cn.example.BarTest

在 tasks.yaml 里作为 test_pass 断言使用：

    - type: test_pass
      command: "python3 evals/check_test_report.py cn.example.FooTest"
      timeout_ms: 60000

退出码：0 通过；1 结果缺失/失败/过期；2 用法错误。
"""
from __future__ import annotations

import argparse
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

DEFAULT_RESULTS = "app/build/test-results/testDebugUnitTest"
DEFAULT_SOURCES = ["app/src"]


def _newest_mtime(paths: list[Path]) -> float:
    newest = 0.0
    for path in paths:
        if path.is_file():
            newest = max(newest, path.stat().st_mtime)
        elif path.is_dir():
            for item in path.rglob("*"):
                if item.is_file():
                    newest = max(newest, item.stat().st_mtime)
    return newest


def check(root: Path, results_dir: str, sources: list[str], classes: list[str]) -> tuple[int, str]:
    results = results_dir if Path(results_dir).is_absolute() else root / results_dir
    if not results.is_dir():
        return 1, f"未找到测试结果目录：{results}\n请先运行全量测试命令"

    files = [results / f"TEST-{name}.xml" for name in classes]
    missing = [path.name for path in files if not path.is_file()]
    if missing:
        return 1, "缺少测试结果：" + "、".join(missing) + "\n请先运行全量测试命令"

    source_paths = [Path(p) if Path(p).is_absolute() else root / p for p in sources]
    oldest = min(path.stat().st_mtime for path in files)
    if _newest_mtime(source_paths) > oldest:
        return 1, "测试结果早于源码改动，已过期；请重新运行全量测试命令"

    problems = []
    for path in files:
        try:
            node = ET.parse(path).getroot()
        except ET.ParseError as exc:
            problems.append(f"{path.name}: 无法解析（{exc}）")
            continue
        tests = int(node.get("tests", "0"))
        failures = int(node.get("failures", "0"))
        errors = int(node.get("errors", "0"))
        if tests == 0:
            problems.append(f"{path.stem.removeprefix('TEST-')}: 没有执行任何测试")
        if failures or errors:
            problems.append(f"{path.stem.removeprefix('TEST-')}: failures={failures} errors={errors}")
    if problems:
        return 1, "\n".join(problems)
    return 0, f"{len(files)} 个测试类的全量结果均通过"


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="校验全量测试结果，供领域用例复用")
    parser.add_argument("classes", nargs="+", help="测试类全名")
    parser.add_argument("--results", default=DEFAULT_RESULTS, help="JUnit XML 目录")
    parser.add_argument("--source", action="append", dest="sources", default=None,
                        help="源码路径，可重复；用于判断结果是否过期")
    args = parser.parse_args(argv[1:])
    root = Path(__file__).resolve().parent.parent
    code, message = check(root, args.results, args.sources or DEFAULT_SOURCES, args.classes)
    print(message, file=sys.stdout if code == 0 else sys.stderr)
    return code


if __name__ == "__main__":
    sys.exit(main(sys.argv))
