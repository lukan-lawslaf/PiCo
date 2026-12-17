"""Rescore a phone sweep without changing the installed app or executing tools."""
import base64
import json
from pathlib import Path
import re
import sys
from needle_score import score, typed_equal

TESTS = Path(__file__).parent
LEVELS = (80, 75, 70, 65, 50)


def read_rows(path):
    raw = path.read_bytes()
    log = raw.decode("utf-16" if raw.startswith(b"\xff\xfe") else "utf-8-sig")
    expected = {r["query"]: r["expected"] for r in json.loads(
        (TESTS / "needle_expected.json").read_text(encoding="utf-8"))}
    extras = json.loads((TESTS / "threshold_expected.json").read_text(encoding="utf-8"))
    expected.update(extras)
    items = re.findall(r"^INSTRUMENTATION_STATUS: sweep(\d+)=(\S+)", log, re.M)
    if "INSTRUMENTATION_CODE: -1" not in log or len(items) != len(expected):
        raise ValueError(f"Incomplete capture ({len(items)} out of {len(expected)})")
    for i, ((idx, data), (query, target)) in enumerate(zip(items, expected.items())):
        row = json.loads(base64.b64decode(data, validate=True))
        if int(idx) != 100 + i or row["query"] != query:
            raise ValueError(f"Unexpected case {idx}")
        row["expected"] = target
        row["group"] = "extra" if query in extras else "registry"
        threshold = 75 if "direct75" in row else 80
        if (decide(row, threshold, False)[0] == "direct") != row[f"direct{threshold}"]:
            raise ValueError(f"{threshold}% gate differs from phone on {query}")
        yield row


def decide(row, threshold, retry):
    for key in (("first", "retry") if retry else ("first",)):
        if key not in row or row["veto"]:
            continue
        record = row[key]
        observed = score({"raw": record["raw"], "expected": row["expected"] or {"name": "", "arguments": {}}})
        confidence = observed["confidence"]
        if (observed["flags"] and record["schema"] and record["grounded"] and record.get("allowed",True)
                and type(confidence) in (float, int) and threshold / 100 <= confidence <= 1):
            correct = typed_equal(observed["calls"][0], row["expected"])
            return ("direct" if key == "first" else "retry", "exact" if correct else "wrong")
    return ("none", "none")


def show(record):
    raw = record["raw"]
    calls = ", ".join(c["name"] + " " + json.dumps(c["arguments"], ensure_ascii=False)
                      for c in raw.get("function_calls") or []) or "[]"
    confidence = raw.get("confidence")
    label = f"{confidence:.2%}" if isinstance(confidence, (float, int)) else "no score"
    if not raw.get("validation"):
        label += ", no validation"
    return f"{calls} ({label})"


def report(rows):
    commands = [r for r in rows if r["expected"] is not None]
    controls = [r for r in rows if r["expected"] is None]
    print("# Needle threshold comparison on CMF Phone 2 Pro\n")
    print(f"{len(commands)} commands including 26 original examples and 11 variations, plus "
          f"{len(controls)} requests that should trigger no tool. Each starts with fresh context. "
          "No personal memory or active timer data, Android actions, contact lookups or chat generation. "
          "The same recorded model outputs were scored at every inclusive threshold. "
          f"The app stayed at {75 if 'direct75' in rows[0] else 80}%.\n")
    print("An exact match requires the expected function and all typed arguments. "
          "An incorrect command proposal and a tool proposed for a non-action are counted separately. "
          "The same success, single-call, negation, grounding and Android schema checks apply to every score. "
          "First-pass decisions at the installed threshold were cross-checked against the phone.\n")
    for label, subset, retry in (("Original 26 commands, first pass", rows[:26], False),
                                 ("All prompts, first pass", rows, False),
                                 ("All prompts, including up to one LFM rewrite and fresh Needle retry", rows, True)):
        print(f"## {label}\n")
        print("| Gate | Exact commands | Wrong commands | Missed commands | False calls on controls | Exact retries | Precision |")
        print("|---|---:|---:|---:|---:|---:|---:|")
        for t in LEVELS:
            outcomes = [decide(r, t, retry) for r in subset if r["expected"]]
            good = sum(out == "exact" for _, out in outcomes)
            wrong = sum(out == "wrong" for _, out in outcomes)
            false = sum(decide(r, t, retry)[0] != "none" for r in subset if not r["expected"])
            recovered = outcomes.count(("retry", "exact"))
            precision = good / max(1, good + wrong + false)
            print(f"| {t}% | {good} | {wrong} | {len(outcomes)-good-wrong} | {false} | {recovered} | {precision:.1%} |")
        print()
    print("## Per-prompt results\n")
    print("Fallback was sampled whenever the 80% gate did not pass. Lower gates skip it "
          "when the first pass succeeds. Under Rule, a named entry means Java selected that tool and "
          "Needle extracted the argument. No rule means Needle saw the full registry. A dash in a "
          "score column means no proposal passed.\n")
    print("| Prompt | Rule | First Needle | Fallback at 80% | 80% | 75% | 70% | 65% | 50% |")
    print("|---|---|---|---|---|---|---|---|---|")
    for r in rows:
        fallback = r.get("intent", "—")
        if "rewrite" in r:
            fallback += " → " + r["rewrite"]
        if "retry" in r:
            fallback += " → " + show(r["retry"])
        values = [r["query"], r.get("rule") or "—", show(r["first"]), fallback]
        for t in LEVELS:
            path, state = decide(r, t, True)
            values.append("—" if path == "none" else f"{path} {state}")
        print("| " + " | ".join(s.replace("|", "&#124;").replace("\n", " ") for s in values) + " |")


if __name__ == "__main__":
    rows = list(read_rows(Path(sys.argv[1])))
    if len(sys.argv) > 2:
        Path(sys.argv[2]).write_text("".join(json.dumps(r) + "\n" for r in rows), encoding="utf-8")
    report(rows)
