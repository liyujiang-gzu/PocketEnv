# -*- coding: utf-8 -*-
"""空 capability 集合的汇总口径：没有用例不等于 100%。"""
from __future__ import annotations

import unittest

from evals.eval_engine.gate import evaluate
from evals.eval_engine.models import PASS, CaseResult, Report, summarize
from evals.eval_engine.report import to_markdown


class SummaryTest(unittest.TestCase):
    def test_empty_capability_is_not_one_hundred_percent(self) -> None:
        summary = summarize([])
        self.assertIsNone(summary["capability_pass_rate"])
        self.assertEqual(summary["capability_total"], 0)

    def test_capability_rate_with_cases(self) -> None:
        case = CaseResult(case_id="C01", type="capability", status=PASS)
        summary = summarize([case])
        self.assertEqual(summary["capability_pass_rate"], 1.0)

    def test_gate_ignores_empty_capability(self) -> None:
        report = Report(summary=summarize([]), cases=[])
        decision = evaluate(report, {"gates": {"capability_min_pass_rate": 0.5}})
        self.assertTrue(decision.ok, decision.reasons)

    def test_markdown_renders_placeholder(self) -> None:
        report = Report(summary=summarize([]), cases=[])
        self.assertIn("| Capability pass rate | — |", to_markdown(report))


if __name__ == "__main__":
    unittest.main()
