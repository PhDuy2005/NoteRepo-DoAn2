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
    baseline = report(directory)
    if baseline["invalid"] or any(gap in baseline["coverageGaps"] for gap, _, _ in cases.values()):
        raise ValueError("Complete clean F08, T03 and T04 capture required")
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


if __name__ == "__main__":
    check(Path(sys.argv[1]))
