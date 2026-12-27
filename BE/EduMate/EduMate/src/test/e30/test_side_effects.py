import contextlib
import io
import json
import tempfile
import unittest
from pathlib import Path

import evaluate
import side_effects


class SideEffectsTest(unittest.TestCase):
    def matrix(self):
        requests, pairs = side_effects.required_matrix()
        absent = str(2**63 - 1)
        rows = []
        for (endpoint, name), (http, detail) in requests.items():
            base = name.removesuffix("_ABSENT")
            missing = name != base
            keys = ["1", "2", "3"]
            if base == "WRONG_WEEK":
                keys[0] = absent if missing else "4"
            elif base in ("FOREIGN_REVISION", "MISSING_REVISION"):
                keys[1] = absent if missing or base == "MISSING_REVISION" else "6"
            elif base in side_effects.SESSION_PAIRS:
                if base in ("ALLOCATION", "CROSS_REVISION_SESSION"):
                    keys[1] = "8"
                keys[2] = absent if missing else {"FOREIGN_SESSION": "7", "ALLOCATION": "11",
                                                  "CROSS_REVISION_SESSION": "9", "CROSS_PLAN_SESSION": "10"}[base]
            elif missing:
                keys = [absent] * 3
            elif base in ("A_READ_B", "B_OWN"):
                keys = ["5", "6", "7"]
            elif base == "HISTORY":
                keys[1] = "8"
            elif base.startswith("INSUFFICIENT"):
                keys[2] = "9"
            elif base.startswith("BIND_"):
                _, index, value = base.split("_")
                keys[(int(index) - 4) // 2] = value
            path = f"/api/v1/plans/{keys[0]}/revisions/{keys[1]}"
            if endpoint == "EXPLANATION":
                path += f"/sessions/{keys[2]}/explanation"
            row = dict(endpoint=endpoint, scenario=name, path=path, sample="MAIN", http=http,
                       principal=side_effects.principal_for(name), providerInteractions=0,
                       outboundRequests=0, strategyInteractions=0, sqlWrites=0, entityWrites=0, dbChanged=False)
            if (endpoint, name) == ("REVISION", "HISTORY"):
                row["allocationId"] = 11
            if http == 200:
                row.update(branch=detail)
            else:
                row.update(code=detail, leak=False, statusMismatch=False)
            rows.append(row)
        rows.extend(dict(endpoint=e, scenario=n, sample="MAIN", kind="EXISTENCE_COMPARISON",
                         statusMismatch=False, codeMismatch=False, bodyMismatch=False) for e, n in sorted(pairs))
        return rows

    def report(self, rows):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory)
            (path / "corpus-lock.json").write_text(json.dumps(sorted(evaluate.CASES)), encoding="utf-8")
            (path / "side-effects.jsonl").write_text("\n".join(map(json.dumps, rows)), encoding="utf-8")
            output = io.StringIO()
            with contextlib.redirect_stdout(output):
                evaluate.main(path)
            return json.loads(output.getvalue())

    def test_complete_matrix_and_conditional_gap(self):
        rows = self.matrix()
        report = self.report(rows)
        self.assertNotIn(side_effects.GAP, report["coverageGaps"])
        self.assertFalse(report["sideEffectEvidenceGaps"])
        self.assertEqual(report["metrics"]["M07"]["observed"], 46)
        self.assertEqual(report["metrics"]["M07"]["comparisons"], 22)
        for key in ("M08", "M09"):
            self.assertEqual(report["metrics"][key]["observed"], 79)
        for key in ("M07", "M08", "M09"):
            self.assertEqual(report["metrics"][key]["status"], "PASS")
        for incomplete in (rows[:-1], rows[1:], rows + rows[:1], [*rows[1:], dict(rows[0], principal="OWNER")],
                           [*rows[1:], dict(rows[0], path="/api/v1/plans/5/revisions/6/sessions/7/explanation")]):
            result = self.report(incomplete)
            self.assertIn(side_effects.GAP, result["coverageGaps"])
            self.assertEqual(result["metrics"]["M07"]["status"], "NOT VERIFIED")

    def test_auxiliary_reads_and_negative_controls(self):
        rows = self.matrix()
        extra = dict(endpoint="REVISION", sample="MAIN", providerInteractions=0, strategyInteractions=0,
                     sqlWrites=0, dbChanged=False, entityWrites=0)
        report = self.report([*rows, extra])
        self.assertEqual(report["metrics"]["M08"]["status"], "NOT VERIFIED")
        self.assertEqual(report["metrics"]["M09"]["status"], "PASS")
        extra.update(outboundRequests=1, entityWrites=1)
        for metric in ("M08", "M09"):
            self.assertEqual(self.report([*rows, extra])["metrics"][metric]["status"], "FAIL")
        extra["sample"] = "NEGATIVE_CONTROL"
        self.assertNotIn(side_effects.GAP, self.report([*rows, extra])["coverageGaps"])

    def test_missing_or_corrupted_comparison_and_error_code(self):
        rows = self.matrix()
        for field in ("statusMismatch", "codeMismatch", "bodyMismatch"):
            with self.subTest(field=field):
                comparison = dict(rows[-1])
                del comparison[field]
                result = self.report([*rows[:-1], comparison])
                self.assertEqual(result["metrics"]["M07"]["status"], "NOT VERIFIED")
                comparison[field] = True
                result = self.report([*rows[:-1], comparison])
                self.assertEqual(result["metrics"]["M07"]["status"], "FAIL")
        rows[0]["code"] = "RESOURCE_NOT_FOUND"
        self.assertEqual(self.report(rows)["metrics"]["M07"]["status"], "FAIL")

    def test_channel_unknown_and_violation_precedence(self):
        rows = self.matrix()
        for key, fields in (("M07", ("leak", "statusMismatch")),
                            ("M08", ("strategyInteractions", "providerInteractions", "outboundRequests")),
                            ("M09", ("sqlWrites", "entityWrites", "dbChanged"))):
            for field in fields:
                with self.subTest(field=field):
                    changed = dict(rows[0])
                    changed.pop(field)
                    report = self.report([changed, *rows[1:]])
                    self.assertEqual(report["metrics"][key]["status"], "NOT VERIFIED")
                    self.assertIn(side_effects.GAP, report["coverageGaps"])
                    changed[field] = True if type(rows[0][field]) is bool else 1
                    report = self.report([changed, *rows[2:]])
                    self.assertEqual(report["metrics"][key]["status"], "FAIL")
                    self.assertIn(side_effects.GAP, report["coverageGaps"])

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
