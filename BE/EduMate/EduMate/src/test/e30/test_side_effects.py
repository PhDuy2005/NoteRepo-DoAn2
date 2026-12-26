import json
import tempfile
import unittest
from pathlib import Path

import side_effects


class SideEffectsTest(unittest.TestCase):
    def test_partial_observation_and_counterexamples(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory)
            (path / "corpus-lock.json").write_text("[]", encoding="utf-8")
            base = {"endpoint": "EXPLANATION", "sample": "MAIN", "providerInteractions": 0,
                    "sqlWrites": 0, "entityWrites": 0, "dbChanged": False, "leak": False}
            records = [base, {**base, "endpoint": "REVISION", "providerInteractions": 2,
                              "sqlWrites": 1, "leak": True},
                       {**base, "sample": "NEGATIVE_CONTROL", "providerInteractions": 8}]
            (path / "side-effects.jsonl").write_text(
                "\n".join(map(json.dumps, records)) + "\n{broken", encoding="utf-8")
            metrics, errors = side_effects.score(path)
            self.assertTrue(errors)
            self.assertEqual(metrics["M07"]["status"], "FAIL")
            self.assertEqual(metrics["M08"]["status"], "FAIL")
            self.assertEqual(metrics["M09"]["status"], "FAIL")
            self.assertEqual(metrics["M08"]["observed"], 2)
            self.assertEqual(metrics["M08"]["byEndpoint"]["REVISION"]["channels"]["providerInteractions"]["max"], 2)

    def test_existence_disclosure_fails_even_with_incomplete_evidence(self):
        for field in ("statusMismatch", "codeMismatch", "bodyMismatch"):
            with self.subTest(field=field), tempfile.TemporaryDirectory() as directory:
                path = Path(directory)
                (path / "corpus-lock.json").write_text("[]", encoding="utf-8")
                comparison = {"endpoint": "REVISION", "sample": "MAIN",
                              "kind": "EXISTENCE_COMPARISON", "statusMismatch": False,
                              "codeMismatch": False, "bodyMismatch": False}
                comparison[field] = True
                (path / "side-effects.jsonl").write_text(json.dumps(comparison), encoding="utf-8")
                metrics, errors = side_effects.score(path)
                self.assertFalse(errors)
                self.assertEqual(metrics["M07"]["observed"], 0)
                self.assertEqual(metrics["M07"]["comparisons"], 1)
                self.assertEqual(metrics["M07"]["disclosures"], 1)
                self.assertEqual(metrics["M07"]["status"], "FAIL")
                self.assertEqual(metrics["M08"]["status"], "NOT VERIFIED")

    def test_status_mismatch_alone_is_failure(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory)
            (path / "corpus-lock.json").write_text("[]", encoding="utf-8")
            record = {"endpoint": "EXPLANATION", "sample": "MAIN", "dbChanged": False,
                      "statusMismatch": True}
            (path / "side-effects.jsonl").write_text(json.dumps(record), encoding="utf-8")
            metrics, _ = side_effects.score(path)
            self.assertEqual(metrics["M07"]["status"], "FAIL")

    def test_zero_sample_and_clean_partial_remain_unverified(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory)
            (path / "corpus-lock.json").write_text("[]", encoding="utf-8")
            metrics, _ = side_effects.score(path)
            self.assertEqual(metrics["M09"]["status"], "NOT VERIFIED")
            record = {"endpoint": "EXPLANATION", "sample": "MAIN", "providerInteractions": 0,
                      "sqlWrites": 0, "entityWrites": 0, "dbChanged": False}
            (path / "side-effects.jsonl").write_text(json.dumps(record), encoding="utf-8")
            metrics, _ = side_effects.score(path)
            self.assertEqual(metrics["M08"]["status"], "NOT VERIFIED")
            self.assertEqual(metrics["M08"]["observed"], 1)
            self.assertEqual(metrics["M07"]["observed"], 0)


if __name__ == "__main__":
    unittest.main()
