from pathlib import Path
import json


def score(directory):
    """Aggregate observed requests; missing scope evidence cannot produce PASS."""
    path = Path(directory) / "side-effects.jsonl"
    result = {metric: {"status": "NOT VERIFIED", "observed": 0, "violations": 0,
                       "byEndpoint": {}} for metric in ("M07", "M08", "M09")}
    errors = []
    lock = Path(directory) / "corpus-lock.json"
    if not path.is_file():
        return result, ["side-effects.jsonl missing"]
    if path.stat().st_mtime_ns < lock.stat().st_mtime_ns:
        return result, ["side-effects.jsonl predates lock"]
    for line_no, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        try:
            record = json.loads(line)
            endpoint = record["endpoint"]
            if endpoint not in ("EXPLANATION", "REVISION"):
                raise ValueError("invalid endpoint")
            if record["sample"] == "NEGATIVE_CONTROL":
                continue
            if record["sample"] != "MAIN":
                raise ValueError("invalid sample")
            if record.get("kind") == "EXISTENCE_COMPARISON":
                fields = ("statusMismatch", "codeMismatch", "bodyMismatch")
                if any(type(record.get(field)) is not bool for field in fields):
                    raise ValueError("invalid existence comparison")
                item = result["M07"]
                group = item["byEndpoint"].setdefault(endpoint, {"observed": 0, "violations": 0, "channels": {}})
                failed = any(record[field] for field in fields)
                # These compare already counted requests. Keep the comparison unit separate.
                for bucket in (item, group):
                    bucket["comparisons"] = bucket.get("comparisons", 0) + 1
                    bucket["disclosures"] = bucket.get("disclosures", 0) + int(failed)
                for field in fields:
                    channel = group["channels"].setdefault(field, {"total": 0, "max": 0, "unknown": 0})
                    value = int(record[field])
                    channel["total"] += value
                    channel["max"] = max(channel["max"], value)
                continue
            values = {}
            for key in ("providerInteractions", "strategyInteractions", "outboundRequests", "sqlWrites", "entityWrites"):
                value = record.get(key)
                if value is not None and (type(value) is not int or value < 0):
                    raise ValueError("invalid count")
                values[key] = value
            if type(record["dbChanged"]) is not bool:
                raise ValueError("invalid fingerprint")
            leak = record.get("leak")
            if leak is not None and type(leak) is not bool:
                raise ValueError("invalid leakage")
            status_mismatch = record.get("statusMismatch")
            if status_mismatch is not None and type(status_mismatch) is not bool:
                raise ValueError("invalid status mismatch")
            observations = {
                "M08": {"providerInteractions": values["providerInteractions"],
                        "outboundRequests": values["outboundRequests"],
                        "strategyInteractions": values["strategyInteractions"]},
                "M09": {"sqlWrites": values["sqlWrites"], "entityWrites": values["entityWrites"],
                        "dbChanged": int(record["dbChanged"])},
            }
            if leak is not None or status_mismatch is not None:
                observations["M07"] = {"leak": None if leak is None else int(leak), "statusMismatch":
                                       None if status_mismatch is None else int(status_mismatch)}
            for metric, channels in observations.items():
                item = result[metric]
                group = item["byEndpoint"].setdefault(endpoint, {"observed": 0, "violations": 0,
                                                                 "channels": {}})
                failure = any(value is not None and value > 0 for name, value in channels.items()
                              if name != "strategyInteractions")
                item["observed"] += 1
                item["violations"] += int(failure)
                group["observed"] += 1
                group["violations"] += int(failure)
                for name, value in channels.items():
                    channel = group["channels"].setdefault(name, {"total": 0, "max": 0, "unknown": 0})
                    if value is None:
                        channel["unknown"] += 1
                    else:
                        channel["total"] += value
                        channel["max"] = max(channel["max"], value)
        except (ValueError, TypeError, KeyError, json.JSONDecodeError) as error:
            errors.append(f"side-effects.jsonl:{line_no}: {error}")
    for item in result.values():
        if item["violations"] or item.get("disclosures"):
            item["status"] = "FAIL"
    # Request logs currently do not prove complete Q or the full M07 comparison matrix.
    return result, errors
