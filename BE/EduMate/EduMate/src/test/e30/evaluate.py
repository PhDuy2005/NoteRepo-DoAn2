"""Evaluate one fresh E30_CAPTURE directory; partial evidence never becomes a pass."""
import json
import sys
from pathlib import Path

import coverage_gaps
import side_effects


STRATEGIES = ("DETERMINISTIC", "WORKFLOW", "SINGLE_AGENT", "MULTI_AGENT")
CASES = {
    f"{strategy}-{mode}-{outcome}"
    for strategy in STRATEGIES
    for mode in ("GENERATE", "REPLAN")
    for outcome in (("SUCCESS",) if strategy == "DETERMINISTIC" else ("SUCCESS", "FALLBACK", "PARTIAL"))
}
CASES |= {"LEGACY-NULL", "LEGACY-INCOMPLETE", "LEGACY-MISMATCH", "LEGACY-VALID", "T04-MIXED-HISTORY"}
# Required cases still without adapters are deliberately listed, never silently omitted.
CASES |= {"MANUAL-ADD-PATCH-REPLACE", "SUMMARY-TIED", "NATIVE-FALLBACK", "NATIVE-RESCUE"}
METRICS = ("M01", "M02", "M03", "M04", "M05", "M06")


def expected_slots(case):
    if case.startswith("LEGACY-"):
        return {"origin", "copy"}
    if case == "T04-MIXED-HISTORY":
        return {f"{decision}-{stage}" for decision in ("v1", "legacy-valid", "legacy-null")
                for stage in ("origin", "replan-1", "replan-2", "manual-copy", "archive")}
    if case == "MANUAL-ADD-PATCH-REPLACE":
        return {"add", "patch", "replace"}
    if case in ("NATIVE-FALLBACK", "NATIVE-RESCUE"):
        return {"new-0", "new-1"}
    if case == "SUMMARY-TIED":
        return set()
    if "-GENERATE-" in case:
        return {"new-0", "new-1"}
    return {"new-0", "origin-0", "copy-0", "origin-1", "copy-1"}


def main(directory):
    directory = Path(directory)
    lock = directory / "corpus-lock.json"
    if not lock.is_file():
        raise SystemExit("Missing pre-run corpus-lock.json; initialize before executing fixtures")
    declared = json.loads(lock.read_text(encoding="utf-8"))
    if declared != sorted(CASES):
        raise SystemExit("Manifest mismatch; create a fresh lock before running")
    totals = {metric: [0, 0, False, False] for metric in METRICS}
    missing = []
    invalid = []
    bindings = set()
    verified_native = set()
    groups = {}
    legacy = {"total": 0, "insufficient": 0, "grounded": 0, "other": 0}
    for case in sorted(CASES):
        file = directory / f"{case}-corpus.json"
        if not file.is_file():
            missing.append(case)
            continue
        if file.stat().st_mtime_ns < lock.stat().st_mtime_ns:
            invalid.append(f"{case}: predates lock")
            continue
        try:
            artifact = json.loads(file.read_text(encoding="utf-8"))
            slots = expected_slots(case)
            if (artifact["caseId"] != case or not set(artifact["reads"]) <= slots
                    or set(artifact["manifest"]) != slots):
                raise ValueError("case or slot mismatch")
            partial = set(artifact["reads"]) != slots
            case_bindings = set()
            for read in artifact["reads"].values():
                key = tuple(read["binding"][key] for key in ("owner", "plan", "revision", "logical"))
                if any(not isinstance(value, int) or value <= 0 for value in key):
                    raise ValueError("invalid canonical binding")
                if key in bindings or key in case_bindings:
                    raise ValueError("duplicate canonical binding")
                case_bindings.add(key)
            observations = {}
            for metric in METRICS:
                value = artifact["metrics"][metric]
                numerator, denominator = value["numerator"], value["denominator"]
                if not (0 <= numerator <= denominator) or value["status"] not in ("PASS", "FAIL", "NOT VERIFIED"):
                    raise ValueError("invalid metric counts")
                observations[metric] = value
            legacy_slots = sum(artifact["manifest"][slot]["label"] == "L" for slot in artifact["reads"])
            legacy_case = artifact.get("legacy")
            if legacy_slots:
                if not isinstance(legacy_case, dict):
                    raise ValueError("missing legacy scoring")
                counts = [legacy_case[key] for key in ("total", "insufficient", "grounded", "other")]
                if (any(type(value) is not int or value < 0 for value in counts)
                        or counts[0] != legacy_slots or counts[0] != sum(counts[1:])):
                    raise ValueError("invalid legacy scoring")
            bindings.update(case_bindings)
            for slot, read in artifact["reads"].items():
                declaration = artifact["manifest"][slot]
                group = "/".join((declaration["writer"], declaration["mode"], declaration["outcome"]))
                counts = groups.setdefault(group, {"reads": 0, "originals": 0, "copies": 0})
                counts["reads"] += 1
                counts["originals"] += declaration["kind"] == "original"
                counts["copies"] += declaration["kind"] == "copy"
            if legacy_slots:
                for key in legacy:
                    legacy[key] += legacy_case[key]
            for metric, value in observations.items():
                numerator, denominator = value["numerator"], value["denominator"]
                totals[metric][0] += numerator
                totals[metric][1] += denominator
                totals[metric][2] |= value["status"] == "FAIL" or numerator < denominator
                totals[metric][3] |= denominator > 0 and value["status"] == "NOT VERIFIED"
            if partial:
                invalid.append(f"{case}: missing read slots")
            elif case in {"NATIVE-FALLBACK", "NATIVE-RESCUE"} and all(
                    value["status"] != "FAIL" and value["numerator"] == value["denominator"]
                    for value in observations.values()) and all(
                    observations[metric]["status"] == "PASS" and observations[metric]["denominator"] > 0
                    for metric in ("M01", "M02", "M03", "M04", "M06")):
                verified_native.add(case)
        except (KeyError, TypeError, ValueError, json.JSONDecodeError) as error:
            invalid.append(f"{case}: {error}")
    gaps = dict(coverage_gaps.REQUIRED_GAPS)
    native_cases = {"NATIVE-FALLBACK", "NATIVE-RESCUE"}
    if verified_native == native_cases:
        gaps.pop("T02_NATIVE_FALLBACK_AND_RESCUE")
    report = {"missing": missing, "invalid": invalid, "canonicalReads": len(bindings),
              "groups": groups, "legacy": legacy, "metrics": {}}
    for metric, (numerator, denominator, failed, incomplete) in totals.items():
        status = "FAIL" if failed else "NOT VERIFIED" if missing or invalid or incomplete or denominator == 0 else "PASS"
        metric_gaps = [key for key, gap in gaps.items() if metric in gap["metrics"]]
        if status == "PASS" and metric_gaps:
            status = "NOT VERIFIED"
        report["metrics"][metric] = {"supported": numerator, "observed": denominator, "status": status,
                                     "coverageGaps": metric_gaps}
    side_metrics, side_errors = side_effects.score(directory)
    report["metrics"].update(side_metrics)
    report["sideEffectEvidenceGaps"] = side_errors + [
        "Complete Q and the full M07 principal/key/existence comparison matrix are not established"]
    report["metrics"]["M10"] = {"status": "NOT VERIFIED", **legacy}
    report["coverageGaps"] = gaps
    print(json.dumps(report, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    if len(sys.argv) != 3 or sys.argv[1] not in ("init", "evaluate"):
        raise SystemExit("usage: evaluate.py init|evaluate EMPTY_CAPTURE_DIRECTORY")
    target = Path(sys.argv[2])
    if sys.argv[1] == "init":
        target.mkdir(parents=True, exist_ok=True)
        if any(target.iterdir()):
            raise SystemExit("Capture directory must be empty")
        (target / "corpus-lock.json").write_text(json.dumps(sorted(CASES), indent=2), encoding="utf-8")
    else:
        main(target)
