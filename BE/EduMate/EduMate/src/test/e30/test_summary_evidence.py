import json
import tempfile
import unittest
from pathlib import Path

import evaluate
import summary_evidence as d6
from check_history import report


class SummaryEvidenceTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.path = Path(temp.name)
        self.write("corpus-lock", sorted(evaluate.CASES))
        self.rows = [dict(owner=1, plan=2, revision=3, state=state, text=d6.ACTIVE)
                     for state in ["DRAFT", "ACTIVE", "ACTIVE"] + ["SUPERSEDED"] * 3]

    def write(self, name, value):
        (self.path / (name + ".json")).write_text(json.dumps(value), encoding="utf-8")

    def test_incomplete_evidence_never_clears_gap(self):
        for case in d6.CASES:
            self.write(case, [])
        self.write("d6-lifecycle", self.rows[:-1])
        self.write("d6-archive", [1, 2, 3, 4, "ACTIVE", 0, None])
        result = report(self.path)
        self.assertIn(d6.GAP, result["coverageGaps"])
        self.assertEqual(set(result["summaryChecks"].values()), {"NOT VERIFIED"})

    def test_wrong_text_wins_over_other_missing_cases(self):
        for name, index in [("bounds", 2), ("distribution", 2), ("bounds", 6)]:
            with self.subTest(name=name, index=index):
                values = d6.EXPECTED[name].copy()
                values[index] = d6.NEAR
                self.write("d6-" + name, values)
                result = report(self.path)
                self.assertEqual(result["summaryChecks"]["d6-" + name], "FAIL")
                self.assertEqual(result["metrics"]["M06"]["status"], "FAIL")
                self.write("d6-" + name, d6.EXPECTED[name])

    def test_binding_before_stability(self):
        self.rows[-1].update(text="changed", revision=4)
        self.write("d6-lifecycle", self.rows)
        self.assertEqual(report(self.path)["metrics"]["M05"]["status"], "NOT VERIFIED")
        self.rows[-1]["revision"] = 3
        self.write("d6-lifecycle", self.rows)
        self.assertEqual(report(self.path)["metrics"]["M05"]["status"], "FAIL")

    def test_growth_or_budget_overflow_keeps_gap(self):
        self.write("d6-selects", [7, 8])
        self.write("d6-budget", [d6.BASE + " c.", d6.BASE + " c d."])
        result = report(self.path)
        for key in ("d6-selects", "d6-budget"):
            self.assertEqual(result["summaryChecks"][key], "FAIL")
        self.assertIn(d6.GAP, result["coverageGaps"])
