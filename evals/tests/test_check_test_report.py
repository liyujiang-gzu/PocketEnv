# -*- coding: utf-8 -*-
"""check_test_report 的单元测试：覆盖缺失、失败与结果过期三种误判风险。"""
from __future__ import annotations

import os
import tempfile
import unittest
from pathlib import Path

from evals.check_test_report import DEFAULT_RESULTS, check

CLASS_NAME = "cn.qqtheme.pocketenv.DemoTest"
RESULT_FILE = f"TEST-{CLASS_NAME}.xml"
XML_OK = '<testsuite tests="3" failures="0" errors="0" skipped="0"></testsuite>'
SOURCE = ["app/src"]


class CheckTestReportTest(unittest.TestCase):
    def setUp(self) -> None:
        self._tmp = tempfile.TemporaryDirectory()
        self.root = Path(self._tmp.name)
        self.results = self.root / DEFAULT_RESULTS
        self.results.mkdir(parents=True)
        source = self.root / "app/src/main/Demo.kt"
        source.parent.mkdir(parents=True)
        source.write_text("class Demo", encoding="utf-8")
        self.result = self.results / RESULT_FILE
        self.result.write_text(XML_OK, encoding="utf-8")
        self._make_result_newer()

    def tearDown(self) -> None:
        self._tmp.cleanup()

    def _make_result_newer(self) -> None:
        source = self.root / "app/src/main/Demo.kt"
        os.utime(source, (1000, 1000))
        os.utime(self.result, (2000, 2000))

    def test_pass(self) -> None:
        code, message = check(self.root, DEFAULT_RESULTS, SOURCE, [CLASS_NAME])
        self.assertEqual(code, 0, message)

    def test_missing_result(self) -> None:
        code, message = check(self.root, DEFAULT_RESULTS, SOURCE, ["cn.qqtheme.pocketenv.MissingTest"])
        self.assertEqual(code, 1)
        self.assertIn("缺少测试结果", message)

    def test_failure_reported(self) -> None:
        self.result.write_text(
            '<testsuite tests="3" failures="1" errors="0"></testsuite>', encoding="utf-8"
        )
        os.utime(self.result, (2000, 2000))
        code, message = check(self.root, DEFAULT_RESULTS, SOURCE, [CLASS_NAME])
        self.assertEqual(code, 1)
        self.assertIn("failures=1", message)

    def test_empty_suite_is_not_pass(self) -> None:
        self.result.write_text(
            '<testsuite tests="0" failures="0" errors="0"></testsuite>', encoding="utf-8"
        )
        os.utime(self.result, (2000, 2000))
        code, message = check(self.root, DEFAULT_RESULTS, SOURCE, [CLASS_NAME])
        self.assertEqual(code, 1)
        self.assertIn("没有执行任何测试", message)

    def test_stale_result_rejected(self) -> None:
        source = self.root / "app/src/main/Demo.kt"
        os.utime(source, (3000, 3000))
        code, message = check(self.root, DEFAULT_RESULTS, SOURCE, [CLASS_NAME])
        self.assertEqual(code, 1)
        self.assertIn("已过期", message)

    def test_missing_results_dir(self) -> None:
        for path in self.results.iterdir():
            path.unlink()
        self.results.rmdir()
        code, message = check(self.root, DEFAULT_RESULTS, SOURCE, [CLASS_NAME])
        self.assertEqual(code, 1)
        self.assertIn("未找到测试结果目录", message)


if __name__ == "__main__":
    unittest.main()
