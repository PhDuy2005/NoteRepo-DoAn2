"""Replay history gap controls on temporary copies of a focused capture."""
import contextlib
import io
import json
from pathlib import Path
import shutil
import sys
import tempfile

import evaluate


def report(path):
    output = io.StringIO()
    with contextlib.redirect_stdout(output):
        evaluate.main(path)
    return json.loads(output.getvalue())


def check(directory):
    cases = {
        "F08-GENERATE-LATE": ("F08_DST_WRITERS_AND_HISTORY", ("copy", "zoneId"), "UTC"),
        "F08-REPLAN-LATE": ("F08_DST_WRITERS_AND_HISTORY", ("copy", "deadlineAt"), "2026-11-01T05:30:00Z"),
        "T03-AI": ("T03_MANUAL_SOURCE_AND_OVERRIDE_HISTORY", ("audits", 1, "pinned"), True),
        "T04-MIXED-HISTORY": ("T04_LEGACY_AND_PROTECTED_HISTORY",
                              ("legacy-malformed-archive", "tuple", "reason_facts"), None),
        "T04-LEGACY-HISTORY": ("T04_LEGACY_AND_PROTECTED_HISTORY",
                               ("legacy-editable-archive-again", "override_origin_allocation_id"), None),
    }
    if (directory / "NATIVE-RESCUE-corpus.json").is_file():
        native = "T02_NATIVE_FALLBACK_AND_RESCUE"
        cases.update({"NATIVE-RESCUE": (native, ("requests",), 1),
                      "NATIVE-FALLBACK": (native, ("strategy",), "SINGLE_AGENT")})
    baseline = report(directory)
    if baseline["invalid"] or any(gap in baseline["coverageGaps"] for gap, _, _ in cases.values()):
        raise ValueError("Clean history and selected native fixtures required")
    for case, (gap, keys, replacement) in cases.items():
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary)
            shutil.copy2(directory / "corpus-lock.json", path)
            for file in directory.glob("*-corpus.json"):
                if file.name != f"{case}-corpus.json":
                    shutil.copy2(file, path)
            if gap not in report(path)["coverageGaps"]:
                raise AssertionError(f"Missing case accepted: {case}")
            target = path / f"{case}-corpus.json"
            artifact = json.loads((directory / target.name).read_text(encoding="utf-8"))
            value = artifact["history"]
            for key in keys[:-1]:
                value = value[key]
            value[keys[-1]] = replacement
            target.write_text(json.dumps(artifact), encoding="utf-8")
            corrupted = report(path)
            if gap not in corrupted["coverageGaps"] or not corrupted["invalid"]:
                raise AssertionError(f"Corrupt evidence accepted: {case}")
            print(f"PASS {case} missing and corrupt")


def check_summaries(directory):
    """Replay a fresh T09 baseline with one deletion or mutation at a time."""
    gap = "T09_SUMMARY_BOUNDARIES_AND_STABILITY"
    if gap in report(directory)["coverageGaps"]:
        raise ValueError("Complete clean T09 capture required")
    mutations = {
        "d6-bounds": ((2,), "wrong", "M06"),
        "d6-distribution": ((1,), "wrong", "M05"),
        "d6-budget": ((1,), "word " * 101, None),
        "d6-archive": ((6,), "invented session", "M06"),
        "d6-lifecycle": ((4, "text"), "changed", "M05"),
        "d6-selects": ((1,), 999, None),
        "SUMMARY-TIED-corpus": (("repeatedSummary", "text"), "changed", "M05"),
    }
    with tempfile.TemporaryDirectory() as temporary:
        path = Path(temporary)
        for file in directory.glob("*.json"):
            shutil.copy2(file, path)
        for name, (keys, replacement, metric) in mutations.items():
            target = path / (name + ".json")
            original = target.read_bytes()
            target.unlink()
            absent = report(path)
            if gap not in absent["coverageGaps"] or absent["metrics"]["M06"]["status"] != "NOT VERIFIED":
                raise AssertionError(f"Missing summary accepted: {name}")
            rows = json.loads(original)
            item = rows
            for key in keys[:-1]:
                item = item[key]
            item[keys[-1]] = replacement
            target.write_text(json.dumps(rows), encoding="utf-8")
            changed = report(path)
            if (gap not in changed["coverageGaps"] or "FAIL" not in changed["summaryChecks"].values()
                    or metric and changed["metrics"][metric]["status"] != "FAIL"):
                raise AssertionError(f"Counterexample lost: {name}")
            target.write_bytes(original)
            print(f"PASS {name} missing and corrupt")


def check_case_summaries(directory):
    """Mutate raw evidence only. Keep the original PASS scores as negative controls."""
    baseline = report(directory)
    if any(baseline["metrics"][m]["status"] != "PASS" for m in ("M05", "M06")):
        raise ValueError("Clean M05 and M06 baseline required")
    with tempfile.TemporaryDirectory() as temporary:
        path = Path(temporary)
        for file in directory.glob("*.json"):
            shutil.copy2(file, path)
        for case, keys, value, metric, verdict in [
            ("WORKFLOW-REPLAN-SUCCESS", ("repeatedSummary",), None, "M05", "NOT VERIFIED"),
            ("LEGACY-NULL", ("repeatedSummary", "revision"), 0, "M05", "NOT VERIFIED"),
            ("T04-MIXED-HISTORY", ("repeatedSummary", "text"), "changed", "M05", "FAIL"),
            ("T03-EDITS", ("summary",), None, "M06", "NOT VERIFIED"),
            ("T03-DRAFT", ("summary", "clauses"), [], "M06", "NOT VERIFIED"),
            ("F08-GENERATE-LATE", ("summary", "clauses", 0, "supported"), False, "M06", "FAIL"),
            ("LEGACY-VALID", ("summary", "text"), "wrong", "M06", "FAIL"),
        ]:
            target = path / f"{case}-corpus.json"
            original = target.read_bytes()
            artifact = json.loads(original)
            item = artifact
            for key in keys[:-1]:
                item = item[key]
            item[keys[-1]] = value
            target.write_text(json.dumps(artifact), encoding="utf-8")
            result = report(path)
            if (result["metrics"][metric]["status"] != verdict
                    or result["cases"][case]["metrics"][metric]["status"] != verdict):
                raise AssertionError(f"{case} {keys}: expected {verdict}")
            target.write_bytes(original)
            print(f"PASS {case} {keys} -> {metric} {verdict}")


if __name__ == "__main__":
    capture = Path(sys.argv[1])
    if "--case-summaries" in sys.argv[2:]:
        check_case_summaries(capture)
    else:
        check(capture)
    if "--summaries" in sys.argv[2:]:
        check_summaries(capture)
