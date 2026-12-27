import contextlib
import io
import json
import tempfile
import unittest
from pathlib import Path

import evaluate


class PartialEvaluatorTest(unittest.TestCase):
    def test_counterexample_in_partial_case_is_not_discarded(self):
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary)
            (path / "corpus-lock.json").write_text(json.dumps(sorted(evaluate.CASES)), encoding="utf-8")
            case = "WORKFLOW-GENERATE-SUCCESS"
            manifest = {slot: {"writer": "AI", "mode": "GENERATE", "outcome": "SUCCESS",
                               "kind": "original", "label": "N"} for slot in ("new-0", "new-1")}
            reads = {"new-0": {"binding": {"owner": 1, "plan": 2, "revision": 3, "logical": 4}}}
            metrics = {metric: {"numerator": 0, "denominator": 1, "status": "FAIL"}
                       for metric in evaluate.METRICS}
            artifact = {"caseId": case, "manifest": manifest, "reads": reads, "metrics": metrics}
            (path / f"{case}-corpus.json").write_text(json.dumps(artifact), encoding="utf-8")
            output = io.StringIO()
            with contextlib.redirect_stdout(output):
                evaluate.main(path)
            report = json.loads(output.getvalue())
            self.assertIn(f"{case}: missing read slots", report["invalid"])
            self.assertEqual(report["metrics"]["M02"]["status"], "FAIL")
            self.assertEqual(report["metrics"]["M02"]["observed"], 1)
