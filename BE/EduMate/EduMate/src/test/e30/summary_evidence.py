"""Independent D6 literals from T09 fixture inputs, never renderer output."""
import json

GAP = "T09_SUMMARY_BOUNDARIES_AND_STABILITY"
SINGLE = "Tuần này bạn dành 60 phút cho một phiên học vào thứ Hai."
NEAR = SINGLE + " Có 1 phiên kết thúc trong vòng 24 giờ trước hạn nộp."
BASE = "a " * 98 + "b."
PARTIAL = ("Tuần này bạn có 240 phút học trong 5 phiên trải trên 3 ngày."
           " Thứ Ba có nhiều giờ học nhất với 120 phút."
           " Công việc bắt đầu lúc 8:00 thứ Hai chiếm 150 phút trên tổng 240 phút,"
           " chia thành 3 phiên. Có 2 công việc được chia thành ít nhất hai phiên.")
FULL = PARTIAL + " Có 2 phiên kết thúc trong vòng 24 giờ trước hạn nộp."
TIED = ("Tuần này bạn có 120 phút học trong 2 phiên trải trên 2 ngày."
        " Có 2 ngày cùng có nhiều giờ học nhất, mỗi ngày 60 phút."
        " Có 2 công việc cùng nhiều thời gian nhất, mỗi công việc 60 phút.")
ACTIVE = ("Tuần này bạn có 120 phút học trong 2 phiên trải trên 1 ngày."
          " Công việc này được chia thành 2 phiên.")
EXPECTED = {
    "bounds": [NEAR, NEAR, SINGLE, SINGLE, "Tuần này bạn dành 60 phút cho một phiên học.", None, None],
    "distribution": [FULL, FULL, PARTIAL],
    "budget": [BASE + " c.", BASE],
}
CASES = {"d6-" + key for key in (*EXPECTED, "archive", "lifecycle", "selects")}


def positive(value):
    return type(value) is int and value > 0


def binding(row):
    key = tuple(row[k] for k in ("owner", "plan", "revision"))
    if not all(map(positive, key)):
        raise ValueError("invalid revision identity")
    return key


def check(name, rows, failures):
    """Malformed or unbound evidence cannot establish an observed mismatch."""
    if name == "tie":
        first, repeat = rows["summary"], rows["repeatedSummary"]
        if binding(first) != binding(repeat):
            raise ValueError("unbound tie")
        if first["text"] != repeat["text"]:
            failures.add("M05")
        if first["text"] != TIED or repeat["text"] != TIED or any(
                c["supported"] is False for c in first["clauses"]):
            failures.add("M06")
        return (first["expectedText"] == TIED and len(first["clauses"]) == 5
                and all(c["supported"] is True for c in first["clauses"])
                and rows["metrics"]["M06"] == {"numerator": 5, "denominator": 5, "status": "PASS"})
    if not isinstance(rows, list):
        raise ValueError("expected observations")
    if name == "lifecycle":
        states = ["DRAFT", "ACTIVE", "ACTIVE"] + ["SUPERSEDED"] * 3
        if [r["state"] for r in rows] != states or len({binding(r) for r in rows}) != 1:
            raise ValueError("missing stage or changed binding")
        texts = [r["text"] for r in rows]
        if texts != [texts[0]] * 6:
            failures.add("M05")
        if texts != [ACTIVE] * 6:
            failures.add("M06")
    elif name == "archive":
        owner, plan, requested, actual, state, count, summary = rows
        if (not all(map(positive, rows[:4])) or actual != requested or state != "ACTIVE"
                or type(count) is not int or count != 0):
            raise ValueError("expected empty applied archive")
        if summary is not None:
            failures.add("M06")
    elif name == "selects":
        small, large = rows
        if not all(map(positive, rows)):
            raise ValueError("missing query counts")
        if small != large:
            failures.add("T09")
    else:
        expected = EXPECTED[name]
        if len(rows) != len(expected):
            raise ValueError("incomplete observations")
        if name == "distribution" and rows[0] != rows[1]:
            failures.add("M05")
        if rows != expected:
            failures.add("T09" if name == "budget" else "M06")
    return True


def evaluate(directory, lock, tied):
    results = {}
    failed = set()
    for case in sorted(CASES | {"d6-tie"}):
        errors = set()
        try:
            if case == "d6-tie":
                rows = tied
            else:
                path = directory / (case + ".json")
                if path.stat().st_mtime_ns < lock.stat().st_mtime_ns:
                    raise ValueError("stale")
                rows = json.loads(path.read_text(encoding="utf-8"))
            valid = check(case[3:], rows, errors)
        except (OSError, KeyError, TypeError, ValueError, IndexError):
            valid = False
        results[case] = "FAIL" if errors else "PASS" if valid else "NOT VERIFIED"
        failed.update(errors)
    return results, failed


def validate_case(artifact, scores):
    """Recheck raw observations even when the saved scorer verdict is PASS."""
    def mark(metric, status="NOT VERIFIED"):
        if scores[metric]["status"] != "FAIL":
            scores[metric]["status"] = status

    reads = artifact["reads"]
    paired = any(slot["kind"] == "copy" for slot in artifact["manifest"].values())
    summary = artifact.get("summary")
    try:
        key = binding(summary)
        if key not in {binding(row["binding"]) for row in reads.values()} or not summary["text"].strip():
            raise ValueError("missing or unbound summary")
    except (KeyError, TypeError, ValueError, AttributeError):
        if paired:
            mark("M05")
        mark("M06")
        return
    if paired:
        repeat = artifact.get("repeatedSummary")
        try:
            if binding(repeat) != key or not repeat["text"].strip():
                mark("M05")
            elif repeat["text"] != summary["text"]:
                mark("M05", "FAIL")
        except (KeyError, TypeError, ValueError, AttributeError):
            mark("M05")

    clauses = summary.get("clauses")
    grounded = [row for row in reads.values() if row.get("status") == "GROUNDED"]
    count = sum(len(row.get("clauses", [])) for row in grounded)
    if not summary.get("expectedText"):
        mark("M06")
    elif summary["text"] != summary["expectedText"]:
        mark("M06", "FAIL")
    if not isinstance(clauses, list) or not clauses:
        mark("M06")
        return
    if count + len(clauses) != scores["M06"]["denominator"]:
        mark("M06")
    for clause in clauses:
        if clause.get("supported") is False:
            mark("M06", "FAIL")
        elif clause.get("supported") is not True or not all(
                isinstance(clause.get(k), str) and clause[k].strip() for k in ("name", "evidence")):
            mark("M06")
