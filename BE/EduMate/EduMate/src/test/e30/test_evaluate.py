import contextlib
import io
import json
import tempfile
import unittest
from pathlib import Path

import evaluate


class EvaluatorTest(unittest.TestCase):
    def test_native_cases_are_required_before_capture(self):
        for case in ("NATIVE-FALLBACK", "NATIVE-RESCUE"):
            self.assertIn(case, evaluate.CASES)
            self.assertEqual(evaluate.expected_slots(case), {"new-0", "new-1"})


    def test_counterexample_wins_over_missing_cases(self):
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary)
            (path / "corpus-lock.json").write_text(json.dumps(sorted(evaluate.CASES)), encoding="utf-8")
            case = "WORKFLOW-GENERATE-SUCCESS"
            reads = {slot: {"binding": {"owner": 1, "plan": 2, "revision": 3, "logical": number}}
                     for slot, number in (("new-0", 4), ("new-1", 5))}
            metrics = {metric: {"numerator": 1, "denominator": 2, "status": "FAIL"}
                       for metric in evaluate.METRICS}
            manifest = {slot: {"writer": "AI", "mode": "GENERATE", "outcome": "SUCCESS",
                               "kind": "original", "label": "N"} for slot in reads}
            artifact = {"caseId": case, "manifest": manifest, "reads": reads, "metrics": metrics}
            (path / f"{case}-corpus.json").write_text(json.dumps(artifact), encoding="utf-8")
            output = io.StringIO()
            with contextlib.redirect_stdout(output):
                evaluate.main(path)
            report = json.loads(output.getvalue())
            self.assertTrue(report["missing"])
            self.assertEqual(report["metrics"]["M02"]["status"], "FAIL")
            self.assertEqual(report["metrics"]["M02"]["observed"], 2)

    def test_clean_aggregate_scores_alone_cannot_clear_native_gap(self):
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary)
            (path / "corpus-lock.json").write_text(json.dumps(sorted(evaluate.CASES)), encoding="utf-8")
            def evaluate_gap():
                output = io.StringIO()
                with contextlib.redirect_stdout(output):
                    evaluate.main(path)
                return "T02_NATIVE_FALLBACK_AND_RESCUE" in json.loads(output.getvalue())["coverageGaps"]
            self.assertTrue(evaluate_gap())
            for offset, case in enumerate(("NATIVE-FALLBACK", "NATIVE-RESCUE")):
                reads = {f"new-{i}": {"binding": {"owner": 1, "plan": 2,
                         "revision": 3 + offset, "logical": 10 + i}} for i in range(2)}
                manifest = {slot: {"writer": "AI", "mode": "GENERATE", "outcome": "PARTIAL",
                                   "kind": "original", "label": "N"} for slot in reads}
                metrics = {metric: {"numerator": 1, "denominator": 1, "status": "PASS"}
                           for metric in evaluate.METRICS}
                artifact = {"caseId": case, "manifest": manifest, "reads": reads, "metrics": metrics}
                (path / f"{case}-corpus.json").write_text(json.dumps(artifact), encoding="utf-8")
                if offset == 0:
                    self.assertTrue(evaluate_gap())
            self.assertTrue(evaluate_gap())
            artifact["metrics"]["M01"] = {"numerator": 0, "denominator": 1, "status": "FAIL"}
            (path / "NATIVE-RESCUE-corpus.json").write_text(json.dumps(artifact), encoding="utf-8")
            self.assertTrue(evaluate_gap())

    def test_bad_manifest_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            (Path(temporary) / "corpus-lock.json").write_text("[]", encoding="utf-8")
            with self.assertRaises(SystemExit):
                evaluate.main(temporary)

    def test_legacy_counts_use_scored_contract_and_remain_partial(self):
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary)
            (path / "corpus-lock.json").write_text(json.dumps(sorted(evaluate.CASES)), encoding="utf-8")
            reads = {slot: {"binding": {"owner": 1, "plan": 2, "revision": revision, "logical": 4},
                            "status": "GROUNDED", "contract": True}
                     for slot, revision in (("origin", 3), ("copy", 5))}
            manifest = {slot: {"writer": "LEGACY", "mode": "HISTORY", "outcome": "SUCCESS",
                               "kind": "original" if slot == "origin" else "copy", "label": "L"}
                        for slot in reads}
            metrics = {metric: {"numerator": 0, "denominator": 0, "status": "NOT VERIFIED"}
                       for metric in evaluate.METRICS}
            artifact = {"caseId": "LEGACY-VALID", "manifest": manifest, "reads": reads, "metrics": metrics,
                        "legacy": {"total": 2, "insufficient": 0, "grounded": 1, "other": 1}}
            (path / "LEGACY-VALID-corpus.json").write_text(json.dumps(artifact), encoding="utf-8")
            output = io.StringIO()
            with contextlib.redirect_stdout(output):
                evaluate.main(path)
            result = json.loads(output.getvalue())["metrics"]["M10"]
            self.assertEqual(result, {"status": "NOT VERIFIED", "total": 2,
                                      "insufficient": 0, "grounded": 1, "other": 1})


if __name__ == "__main__":
    unittest.main()
