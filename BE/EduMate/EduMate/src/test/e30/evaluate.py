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
CASES |= {"LEGACY-NULL", "LEGACY-INCOMPLETE", "LEGACY-MISMATCH", "LEGACY-VALID"}
HISTORY_CASES = {"T04-MIXED-HISTORY", "T04-V1-HISTORY", "T04-LEGACY-HISTORY"}
CASES |= HISTORY_CASES
STAGES = ("origin", "replan-1", "replan-2", "manual-copy", "archive", "manual-again", "archive-again")
# Required cases still without adapters are deliberately listed, never silently omitted.
CASES |= {"SUMMARY-TIED", "NATIVE-FALLBACK", "NATIVE-RESCUE"}
DST_CASES = {f"F08-{mode}-{offset}" for mode in ("GENERATE", "REPLAN", "MANUAL")
             for offset in ("EARLY", "LATE")}
CASES |= DST_CASES
MANUAL_CASES = {"MANUAL-ADD-PATCH-REPLACE", "T03-DRAFT", "T03-EDITS", "T03-AI", "T03-RULE_BASED", "T03-MANUAL"}
CASES |= MANUAL_CASES
METRICS = ("M01", "M02", "M03", "M04", "M05", "M06")


def expected_slots(case):
    if case == "T03-DRAFT":
        return {"add", "replace"}
    if case == "T03-EDITS":
        return {"shorten", "move", "past", "future"}
    if case.startswith("T03-"):
        return {"origin", "same", "pin", "unpin", "other", "apply"}
    if case.startswith("F08-"):
        return {"origin", "copy"}
    if case.startswith("LEGACY-"):
        return {"origin", "copy"}
    if case in HISTORY_CASES:
        decisions = {"v1", "v1-pin"} if case == "T04-V1-HISTORY" else {
            "legacy-valid", "legacy-null", "legacy-malformed", "legacy-manual", "legacy-pin",
            "v1" if case == "T04-MIXED-HISTORY" else "legacy-editable"}
        return {f"{decision}-{stage}" for decision in decisions for stage in STAGES}
    if case == "MANUAL-ADD-PATCH-REPLACE":
        return {"add", "patch", "replace"}
    if case in ("NATIVE-FALLBACK", "NATIVE-RESCUE"):
        return {"new-0", "new-1"}
    if case == "SUMMARY-TIED":
        return set()
    if "-GENERATE-" in case:
        return {"new-0", "new-1"}
    return {"new-0", "origin-0", "copy-0", "origin-1", "copy-1"}


def complete_history_metrics(artifact):
    reads, manifest = artifact["reads"], artifact["manifest"]
    grounded = [r for r in reads.values() if r["status"] == "GROUNDED"]
    copies = sum(slot["kind"] == "copy" for slot in manifest.values())
    clauses = [c for r in grounded for c in r["clauses"]]
    if (not grounded or any(not r["clauses"] for r in grounded)
            or not all(c["supported"] is True for c in clauses) or len(artifact["pairs"]) != copies):
        return False
    expected = {"M01": len(grounded), "M02": sum(s["label"] == "N" for s in manifest.values()),
                "M03": len(grounded), "M04": len(grounded), "M05": copies, "M06": len(clauses)}
    for metric, count in expected.items():
        score = artifact["metrics"][metric]
        if score["status"] == "FAIL" or not score["numerator"] == score["denominator"] == count:
            return False
    return True


def verified_overlap(case, artifact):
    _, mode, offset = case.split("-")
    hour = {"GENERATE": 14, "REPLAN": 16, "MANUAL": 18}[mode]
    deadline = "2026-11-01T05:30:00Z" if offset == "EARLY" else "2026-11-01T06:30:00Z"
    minutes = (24 - hour) * 60 + (330 if offset == "EARLY" else 390)
    end = f"2026-10-31T{hour}:00:00Z"
    history = artifact["history"]
    facts = history["origin"]
    first, copy = (artifact["reads"][s] for s in ("origin", "copy"))
    binding = first["binding"]
    expected = {"schemaVersion": 1, "deadlineAt": deadline, "zoneId": "America/New_York",
                "minutesBeforeDeadline": minutes, "endAt": end, "durationMinutes": 60,
                "decisionType": "MANUAL_RESCHEDULE" if mode == "MANUAL" else mode,
                "source": "MANUAL" if mode == "MANUAL" else "RULE_BASED",
                "originRevisionId": binding["revision"], "logicalSessionId": binding["logical"]}
    factors = [{"code": "DEADLINE_DISTANCE", "endAt": end, "deadlineAt": deadline,
                "minutesBeforeDeadline": minutes}]
    return (facts == history["copy"] and all(facts[k] == v for k, v in expected.items())
            and history["copyZone"] == "UTC" and history["currentDeadline"] == "2026-11-03T12:00:00Z"
            and all(binding[k] == copy["binding"][k] for k in ("owner", "plan", "logical"))
            and binding["revision"] != copy["binding"]["revision"]
            and artifact["pairs"] == [{"original": "origin", "copy": "copy", "factsEqual": True}]
            and all(r["status"] == "GROUNDED" and r["contract"] is True
                    and r["text"] == r["expectedText"] == first["text"]
                    and f"trước hạn nộp {minutes} phút." in r["text"]
                    and json.loads(r["factors"]) == factors for r in (first, copy)))


def verified_manual(case, artifact):
    reads = artifact["reads"]
    bindings = {slot: read["binding"] for slot, read in reads.items()}
    if (len({(b["owner"], b["plan"]) for b in bindings.values()}) != 1
            or len({b["revision"] for b in bindings.values()}) != len(reads)
            or not all(r["contract"] is True and r["status"] == "GROUNDED"
                       and r["text"] == r["expectedText"] and r["clauses"] for r in reads.values())):
        return False
    ids = {slot: b["logical"] for slot, b in bindings.items()}
    if case == "T03-EDITS":
        return (ids["shorten"] == ids["move"] == ids["past"] != ids["future"]
                and all(json.loads(reads[slot]["factors"])[0]["minutesBeforeDeadline"] == minutes
                        for slot, minutes in {"shorten": 11310, "move": 11190, "past": 11160,
                                              "future": 9840}.items()))
    if "add" in ids:
        draft = case == "T03-DRAFT"
        end = "2026-12-19T14:00:00Z" if draft else "2026-12-20T14:30:00Z"
        for slot, read in reads.items():
            replace = slot == "replace"
            minutes = (9840 if draft else 8370) + (1440 if replace else 0)
            deadline = "2026-12-27T10:00:00Z" if replace else "2026-12-26T10:00:00Z"
            factors = [{"code": "DEADLINE_DISTANCE", "endAt": end, "deadlineAt": deadline,
                        "minutesBeforeDeadline": minutes}]
            if replace and not draft:
                factors.append({"code": "PREFERRED_START", "preferredPeriod": "EVENING",
                                "preferredPeriodMatched": True})
            if json.loads(read["factors"]) != factors:
                return False
        return (ids["add"] != ids["replace"] and ids.get("patch", ids["add"]) == ids["add"]
                and (draft or artifact["pairs"] == [{"original": "add", "copy": "patch", "factsEqual": True}]))
    history = artifact["history"]
    facts = history["origin"]
    origin = reads["origin"]
    return (facts["source"] == case[4:] and facts["preferredPeriod"] == "EVENING"
            and facts["originRevisionId"] == bindings["origin"]["revision"]
            and facts["logicalSessionId"] == ids["origin"] and len(set(ids.values())) == 1
            and history["audits"] == [
                {"allocation_id": history[slot], "pinned": slot == "pin", "revision_id": bindings[slot]["revision"],
                 "logical_session_id": ids["origin"]} for slot in ("pin", "unpin")]
            and history["pin"] > 0 and history["unpin"] > 0 and history["pin"] != history["unpin"]
            and all(r["text"] == origin["text"] and json.loads(r["factors"]) == [{
                "code": "DEADLINE_DISTANCE", "endAt": "2026-12-18T14:00:00Z",
                "deadlineAt": "2026-12-26T10:00:00Z", "minutesBeforeDeadline": 11280}]
                    for r in reads.values())
            and len(artifact["pairs"]) == 5
            and {p["copy"] for p in artifact["pairs"] if p["original"] == "origin"
                 and p["factsEqual"] is True} == set(ids) - {"origin"})


def verified_chain(artifact):
    """Cross-check the stored tuples and GETs through both independent archive cycles."""
    reads, evidence = artifact["reads"], artifact["history"]
    decisions = {key.removesuffix("-origin") for key in reads if key.endswith("-origin")}
    expected_pairs = {(f"{d}-origin", f"{d}-{stage}") for d in decisions for stage in STAGES[1:]}
    if (len(artifact["pairs"]) != len(expected_pairs)
            or {(p["original"], p["copy"]) for p in artifact["pairs"] if p["factsEqual"] is True} != expected_pairs
            or len(set(evidence["removed"])) != 2 or artifact["legacy"]["other"] != 0):
        return False
    revisions = {}
    owners = set()
    for decision in decisions:
        key = f"{decision}-origin"
        base = evidence[key]["tuple"]
        editable = decision in ("v1", "legacy-editable")
        if base["pinned"] != (not editable) or (editable and evidence["audit"] != evidence[key]["id"]):
            return False
        if base["logical_session_id"] in evidence["removed"]:
            return False
        insufficient = {"legacy-null": None, "legacy-malformed": "{broken",
                        "legacy-manual": {"code": "MANUAL_EDIT"}, "legacy-pin": {"code": "PRESERVED_PIN"}}
        raw = base["reason_facts"]
        if decision in insufficient:
            if (None if raw is None else json.loads(raw)) != insufficient[decision]:
                return False
        elif decision.startswith("v1"):
            facts = json.loads(raw)
            if (facts["schemaVersion"] != 1 or facts["zoneId"] != "UTC"
                    or facts["deadlineAt"] != "2026-12-26T10:00:00Z"
                    or facts["originRevisionId"] != reads[key]["binding"]["revision"]):
                return False
        elif json.loads(raw)["code"] != "AVAILABLE_BEFORE_DEADLINE":
            return False
        for stage in STAGES:
            slot = f"{decision}-{stage}"
            row, read = evidence[slot], reads[slot]
            binding = read["binding"]
            owners.add((binding["owner"], binding["plan"]))
            original = stage == "origin"
            legacy_origin = not original and decision.startswith("legacy-") and decision != "legacy-null"
            if (row["tuple"] != base or binding["logical"] != base["logical_session_id"]
                    or revisions.setdefault(stage, binding["revision"]) != binding["revision"]
                    or row["zone_id"] != ("UTC" if original else "Europe/London")
                    or row["override_origin_allocation_id"] != (evidence["audit"] if editable and not original else None)
                    or row["explanation_origin_revision_id"] != (revisions["origin"] if legacy_origin else None)
                    or read["contract"] is not True or read["text"] != read["expectedText"]
                    or any(read[k] != reads[key][k] for k in ("status", "text", "factors"))):
                return False
            if decision in insufficient:
                if read["status"] != "INSUFFICIENT_EVIDENCE" or read["text"] is not None or json.loads(read["factors"]):
                    return False
            elif read["status"] != "GROUNDED" or not read["text"] or not json.loads(read["factors"]):
                return False
    return (len(owners) == 1 and len(set(revisions.values())) == len(STAGES)
            and list(revisions.values()) == sorted(revisions.values()))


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
    verified_dst = set()
    verified_edits = set()
    verified_history = set()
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
            elif case in HISTORY_CASES | MANUAL_CASES | DST_CASES:
                if not complete_history_metrics(artifact):
                    invalid.append(f"{case}: inconsistent history scores")
                elif case in HISTORY_CASES and verified_chain(artifact):
                    verified_history.add(case)
                elif case in MANUAL_CASES and verified_manual(case, artifact):
                    verified_edits.add(case)
                elif case in DST_CASES and verified_overlap(case, artifact):
                    verified_dst.add(case)
                else:
                    invalid.append(f"{case}: invalid history")
            elif case in {"NATIVE-FALLBACK", "NATIVE-RESCUE"} and all(
                    value["status"] != "FAIL" and value["numerator"] == value["denominator"]
                    for value in observations.values()) and all(
                    observations[metric]["status"] == "PASS" and observations[metric]["denominator"] > 0
                    for metric in ("M01", "M02", "M03", "M04", "M06")):
                verified_native.add(case)
        except (IndexError, KeyError, TypeError, ValueError, json.JSONDecodeError) as error:
            invalid.append(f"{case}: {error}")
    gaps = dict(coverage_gaps.REQUIRED_GAPS)
    native_cases = {"NATIVE-FALLBACK", "NATIVE-RESCUE"}
    if verified_history == HISTORY_CASES:
        gaps.pop("T04_LEGACY_AND_PROTECTED_HISTORY")
    if verified_edits == MANUAL_CASES:
        gaps.pop("T03_MANUAL_SOURCE_AND_OVERRIDE_HISTORY")
    if verified_dst == DST_CASES:
        gaps.pop("F08_DST_WRITERS_AND_HISTORY")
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
