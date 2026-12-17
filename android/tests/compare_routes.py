"""Check independent dry-run rows against the same 26 frozen Needle targets."""
import base64
import json
from pathlib import Path
import re
import sys

from needle_score import typed_equal


def main():
    expected = json.loads(Path(__file__).with_name("needle_expected.json").read_text(encoding="utf-8"))
    data = Path(sys.argv[1]).read_bytes()
    log = data.decode("utf-16" if data.startswith(b"\xff\xfe") else "utf-8-sig")
    rows = sorted(re.findall(r"^INSTRUMENTATION_RESULT: route(\d+)=(\S+)", log, re.M))
    if len(rows) != len(expected) or "INSTRUMENTATION_CODE: -1" not in log or "boundary=passed" not in log:
        raise SystemExit("Incomplete comparison or validation test failure")
    results = []
    for i, (number, encoded) in enumerate(rows):
        row = json.loads(base64.b64decode(encoded, validate=True))
        if int(number) != i + 100 or row["query"] != expected[i]["query"]:
            raise SystemExit(f"Unexpected prompt at {i}")
        target = expected[i]["expected"]
        row["match"] = typed_equal(row["call"], target)
        row["target"] = target["name"]
        results.append(row)
    accepted = [r for r in results if r["call"] is not None]
    retries = [r for r in results if " → Needle " in r["trace"]]
    print("# Pico English 1K on the CMF Phone 2 Pro\n")
    print("One independent English prompt per tool. The real router runs with a fresh conversation, "
          "saved memory and live timer data disabled. No Android tool executes. "
          "A match requires the exact function and typed arguments from [the target file](../needle_expected.json).\n")
    print(f"- {len(accepted)} of {len(rows)} requests produced a validated proposal. "
          f"{sum(r['match'] for r in accepted)} matched the full expected call.")
    print(f"- {len(retries)} requests reached a second Needle pass. "
          f"{sum(r['match'] for r in retries)} retries recovered an exact call.")
    print("- Synthetic checks passed for threshold boundaries, invalid seconds and missing negation flags.\n")
    print("See [Needle alone](needle.md) for the raw predictions and confidence sweep. "
          "A validated result is a proposal before any device permission or confirmation.\n")
    print("| Request | Expected tool | Decision | Trace | Time |")
    print("|---|---|---|---|---:|")
    for r in results:
        decision = "Exact" if r["match"] else "**Wrong**" if r["call"] else "No call"
        trace = r["trace"].replace("|", "&#124;").replace("\n", " ")
        print(f"| {r['query']} | `{r['target']}` | {decision} | {trace} | {r['ms']} ms |")


if __name__ == "__main__":
    main()
