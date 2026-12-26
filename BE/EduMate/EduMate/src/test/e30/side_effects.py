from pathlib import Path
import json
import re


GAP = "T06_COMPLETE_NEGATIVE_REQUEST_MATRIX"
ENDPOINTS = ("EXPLANATION", "REVISION")
MISSING = "RESOURCE_NOT_FOUND"
PAIRS = {
    "ANONYMOUS": (401, "UNAUTHENTICATED"), "EXPIRED": (401, "UNAUTHENTICATED"),
    "ROLELESS": (403, "ACCESS_DENIED"), "ADMIN": (403, "ACCESS_DENIED"),
    "NO_PROFILE": (404, "PROFILE_REQUIRED"), "OTHER_OWNER": (404, MISSING),
    "A_READ_B": (404, MISSING), "FOREIGN_REVISION": (404, MISSING),
    "WRONG_WEEK": (404, MISSING),
}
SESSION_PAIRS = ("FOREIGN_SESSION", "CROSS_PLAN_SESSION", "CROSS_REVISION_SESSION", "ALLOCATION")


def required_matrix():
    """D4/T06 oracle, independent of the rows actually emitted by MockMvc."""
    requests, comparisons = {}, set()
    for endpoint in ENDPOINTS:
        explanation = endpoint == "EXPLANATION"
        pairs = dict(PAIRS)
        if explanation:
            pairs.update(dict.fromkeys(SESSION_PAIRS, (404, MISSING)))
        for name, expected in pairs.items():
            comparisons.add((endpoint, name))
            requests[endpoint, name] = requests[endpoint, name + "_ABSENT"] = expected
        requests[endpoint, "MISSING_REVISION"] = (404, MISSING)
        requests[endpoint, "STORAGE"] = (500, "INTERNAL_ERROR")
        for position in ((4, 6, 8) if explanation else (4, 6)):
            for value in ("x", "9223372036854775808", "0", "-1"):
                requests[endpoint, f"BIND_{position}_{value}"] = (400, "VALIDATION_FAILED")
        requests[endpoint, "B_OWN"] = requests[endpoint, "HISTORY"] = (200, "INSUFFICIENT_EVIDENCE" if explanation else "")
    for attempt in range(2):
        requests["EXPLANATION", f"GROUNDED_{attempt}"] = (200, "GROUNDED")
        requests["EXPLANATION", f"INSUFFICIENT_{attempt}"] = (200, "INSUFFICIENT_EVIDENCE")
        requests["REVISION", f"DRAFT_{attempt}"] = (200, "")
    requests["REVISION", "TEN_ROWS"] = (200, "")
    return requests, comparisons


def valid_path(endpoint, name, path):
    if not isinstance(path, str):
        return False
    segments = path.split("/")
    if name.startswith("BIND_"):
        _, index, value = name.split("_")
        if len(segments) <= int(index) or segments[int(index)] != value:
            return False
        segments[int(index)] = "1"
    pattern = r"/api/v1/plans/[1-9][0-9]*/revisions/[1-9][0-9]*"
    if endpoint == "EXPLANATION":
        pattern += r"/sessions/[1-9][0-9]*/explanation"
    return bool(re.fullmatch(pattern, "/".join(segments)))


def principal_for(name):
    base = name.removesuffix("_ABSENT")
    if base == "B_OWN":
        return "OTHER_OWNER"
    return base if base in {"OTHER_OWNER", "ADMIN", "ROLELESS", "NO_PROFILE", "ANONYMOUS", "EXPIRED"} else "OWNER"


def check_bindings(paths, allocation):
    """Derive resource keys from successful reads, then check negative paths against them."""
    absent = str(2**63 - 1)
    a = paths["EXPLANATION", "GROUNDED_0"]
    b = paths["EXPLANATION", "B_OWN"]
    history = paths["EXPLANATION", "HISTORY"]
    insufficient = paths["EXPLANATION", "INSUFFICIENT_0"]
    foreign = paths["EXPLANATION", "CROSS_PLAN_SESSION"][2]
    if (type(allocation) is not int or str(allocation) != paths["EXPLANATION", "ALLOCATION"][2]
            or len({a[2], b[2], insufficient[2], foreign, str(allocation), absent}) != 6
            or len({a[1], b[1], history[1], absent}) != 4 or len({a[0], b[0], absent}) != 3
            or history[0] != a[0]
            or history[2] != a[2] or insufficient[:2] != a[:2] or insufficient[2] == a[2]):
        return False
    for (endpoint, scenario), keys in paths.items():
        size = 3 if endpoint == "EXPLANATION" else 2
        name = scenario.removesuffix("_ABSENT")
        missing = scenario != name
        target = a
        if name in ("B_OWN", "A_READ_B"):
            target = b
        elif name.startswith("INSUFFICIENT_"):
            target = insufficient
        elif name == "HISTORY":
            target = history
        elif name == "WRONG_WEEK":
            plan = paths["REVISION", name][0]
            if plan in (a[0], b[0], absent):
                return False
            target = (absent if missing else plan, *a[1:])
        elif name in ("MISSING_REVISION", "FOREIGN_REVISION"):
            target = (a[0], b[1] if name == "FOREIGN_REVISION" and not missing else absent, a[2])
        elif name in SESSION_PAIRS:
            base = history if name in ("CROSS_REVISION_SESSION", "ALLOCATION") else a
            session = paths[endpoint, name][2]
            if session in (base[2], absent):
                return False
            if name == "FOREIGN_SESSION" and session != b[2]:
                return False
            if name == "CROSS_REVISION_SESSION" and session != insufficient[2]:
                return False
            target = (*base[:2], absent if missing else session)
        elif name.startswith("BIND_"):
            _, position, value = name.split("_")
            target = list(a)
            target[(int(position) - 4) // 2] = value
        if missing and name in PAIRS and name not in ("WRONG_WEEK", "FOREIGN_REVISION"):
            target = (absent,) * size
        if tuple(target[:size]) != keys:
            return False
    return True


def accumulate(item, endpoint, channels, comparison=False):
    group = item["byEndpoint"].setdefault(endpoint, {"observed": 0, "violations": 0, "channels": {}})
    count, failures = ("comparisons", "disclosures") if comparison else ("observed", "violations")
    failed = any(value for value in channels.values() if value is not None)
    for bucket in (item, group):
        bucket[count] = bucket.get(count, 0) + 1
        bucket[failures] = bucket.get(failures, 0) + int(failed)
    for name, value in channels.items():
        channel = group["channels"].setdefault(name, {"total": 0, "max": 0, "unknown": 0})
        if value is None:
            channel["unknown"] += 1
        else:
            channel["total"] += value
            channel["max"] = max(channel["max"], value)


def score(directory):
    """Aggregate observed requests; missing scope evidence cannot produce PASS."""
    path = Path(directory) / "side-effects.jsonl"
    result = {metric: {"status": "NOT VERIFIED", "observed": 0, "violations": 0,
                       "byEndpoint": {}, "coverageGaps": [GAP]} for metric in ("M07", "M08", "M09")}
    errors = []
    lock = Path(directory) / "corpus-lock.json"
    if not lock.is_file() or not path.is_file():
        return result, ["corpus-lock.json or side-effects.jsonl missing"]
    if path.stat().st_mtime_ns < lock.stat().st_mtime_ns:
        return result, ["side-effects.jsonl predates lock"]
    required, pairs = required_matrix()
    paths, compared = {}, set()
    allocation = None
    for line_no, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        try:
            row = json.loads(line)
            endpoint = row["endpoint"]
            if endpoint not in ENDPOINTS:
                raise ValueError("invalid endpoint")
            if row["sample"] == "NEGATIVE_CONTROL":
                continue
            if row["sample"] != "MAIN":
                raise ValueError("invalid sample")
            name = row.get("scenario")
            key = endpoint, name
            if row.get("kind") == "EXISTENCE_COMPARISON":
                flags = {f: int(row[f]) if type(row.get(f)) is bool else None
                         for f in ("statusMismatch", "codeMismatch", "bodyMismatch")}
                accumulate(result["M07"], endpoint, flags, comparison=True)
                if name is not None:
                    if key not in pairs or key in compared:
                        raise ValueError("unexpected or duplicate existence comparison")
                    compared.add(key)
                continue

            for metric, fields in (("M08", ("providerInteractions", "strategyInteractions", "outboundRequests")),
                                   ("M09", ("sqlWrites", "entityWrites", "dbChanged"))):
                channels = {}
                for field in fields:
                    value = row.get(field)
                    expected_type = bool if field == "dbChanged" else int
                    channels[field] = int(value) if type(value) is expected_type and value >= 0 else None
                accumulate(result[metric], endpoint, channels)

            expected = required.get(key)
            security = expected and expected[0] in (401, 403, 404)
            if (security or (not expected and ("leak" in row or "statusMismatch" in row))
                    or row.get("leak") is True or row.get("statusMismatch") is True):
                flags = {f: int(row[f]) if type(row.get(f)) is bool else None
                         for f in ("leak", "statusMismatch")}
                if security:
                    for field, target in zip(("http", "code"), expected):
                        flags[field + "Mismatch"] = (int(row[field] != target)
                                                      if type(row.get(field)) is type(target) else None)
                accumulate(result["M07"], endpoint, flags)
            if row.get("kind") is not None:
                raise ValueError("unexpected request kind")
            if name is None:
                # Other E30 fixtures contribute to Q, never to the required matrix.
                continue
            if (not expected or key in paths or row.get("principal") != principal_for(name)
                    or not valid_path(endpoint, name, row.get("path"))):
                raise ValueError(f"unexpected, duplicate or invalid request {key}")
            status, detail = expected
            if row.get("http") != status or row.get("branch" if status == 200 else "code") != detail:
                raise ValueError(f"missing or unexpected D4 outcome {key}")
            if key == ("REVISION", "HISTORY"):
                allocation = row.get("allocationId")
            paths[key] = tuple(row["path"].split("/")[4::2])
        except (ValueError, TypeError, KeyError) as error:
            errors.append(f"side-effects.jsonl:{line_no}: {error}")
    if required.keys() == paths.keys() and not check_bindings(paths, allocation):
        errors.append("T06 principal/resource paths do not match successful reads")
    for metric, item in result.items():
        missing = pairs - compared if metric == "M07" else set()
        item["missingComparisons"] = sorted(missing)
        item["missingRequests"] = sorted(required.keys() - paths.keys())
        unknown = [f"{endpoint}.{name}" for endpoint, group in item["byEndpoint"].items()
                   for name, channel in group["channels"].items() if channel["unknown"]]
        item["unknownChannels"] = unknown
        if item["violations"] or item.get("disclosures"):
            item["status"] = "FAIL"
        elif not (errors or missing or item["missingRequests"] or unknown):
            item["status"] = "PASS"
            item["coverageGaps"] = []
    return result, errors
