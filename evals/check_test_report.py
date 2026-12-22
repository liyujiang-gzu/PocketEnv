#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""校验全量单测结果：领域用例只读 JUnit XML，不重复执行 Gradle。

背景：门禁的 unit-tests 质量检查已经跑过全量 ``:app:testDebugUnitTest``；
若每条领域用例再用 ``--tests`` 跑一遍子集，同一套测试会执行两次。
本脚本让领域用例复用该次结果，只做两项确定性校验：

1. 结果文件存在且对应测试类确实执行过（防用例被悄悄删掉）；
2. 结果不比源码旧（防 ``--no-quality`` 时读到上一次的陈旧结果而假绿）。
"""
from __future__ import annotations

import sys
import xml.etree.ElementTree as ET
from pathlib import Path

RESULTS_DIR = "app/build/test-results/testDebugUnitTest"
SOURCE_PATHS = ["app/src", "app/build.gradle.kts", "gradle/libs.versions.toml"]


def _newest_source_mtime(root: Path) -> float:
    newest = 0.0
    for rel in SOURCE_PATHS:
        path = root / rel
        if path.is_file():
            newest = max(newest, path.stat().st_mtime)
        elif path.is_dir():
            for item in path.rglob("*"):
                if item.is_file():
                    newest = max(newest, item.stat().st_mtime)
    return newest


def check(root: Path, classes: list[str]) -> tuple[int, str]:
    """返回 (退出码, 说明)。0 表示指定测试类的结果齐全且全部通过。"""
    results_dir = root / RESULTS_DIR
    if not results_dir.is_dir():
        return 1, f"未找到测试结果目录：{results_dir}\n请先运行 ./gradlew :app:testDebugUnitTest"

    files = [results_dir / f"TEST-{name}.xml" for name in classes]
    missing = [path.name for path in files if not path.is_file()]
    if missing:
        return 1, "缺少测试结果：" + "、".join(missing) + "\n请先运行全量 ./gradlew :app:testDebugUnitTest"

    oldest = min(path.stat().st_mtime for path in files)
    if _newest_source_mtime(root) > oldest:
        return 1, "测试结果早于源码改动，已过期；请重新运行 ./gradlew :app:testDebugUnitTest"

    problems = []
    for path in files:
        try:
            root_node = ET.parse(path).getroot()
        except ET.ParseError as exc:
            problems.append(f"{path.name}: 无法解析（{exc}）")
            continue
        tests = int(root_node.get("tests", "0"))
        failures = int(root_node.get("failures", "0"))
        errors = int(root_node.get("errors", "0"))
        if tests == 0:
            problems.append(f"{path.stem.removeprefix('TEST-')}: 没有执行任何测试")
        if failures or errors:
            problems.append(
                f"{path.stem.removeprefix('TEST-')}: failures={failures} errors={errors}"
            )
    if problems:
        return 1, "\n".join(problems)
    return 0, f"{len(files)} 个测试类的全量结果均通过"


def main(argv: list[str]) -> int:
    classes = argv[1:]
    if not classes:
        print("用法: python3 evals/check_test_report.py <测试类名> [<测试类名> ...]", file=sys.stderr)
        return 2
    root = Path(__file__).resolve().parent.parent
    code, message = check(root, classes)
    print(message, file=sys.stdout if code == 0 else sys.stderr)
    return code


if __name__ == "__main__":
    sys.exit(main(sys.argv))
