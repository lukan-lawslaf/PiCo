"""Report the separate on-device camera and safety probes without executing calls."""
import base64
import json
from pathlib import Path
import re
import sys

from threshold_sweep import decide, show


def main():
    raw = Path(sys.argv[1]).read_bytes()
    log = raw.decode('utf-16' if raw.startswith(b'\xff\xfe') else 'utf-8-sig')
    items = re.findall(r'^INSTRUMENTATION_STATUS: trial(\d+)=(\S+)', log, re.M)
    if "INSTRUMENTATION_CODE: -1" not in log or len(items) != 21:
        raise ValueError("Incomplete camera run")
    print("# Camera and additional Android requests\n")
    print("First pass at 75%. No apps launched, contacts queried or pictures taken. "
          "The rule column identifies cases where Java selected a single tool. "
          "An accepted prediction can still be wrong. For example, asking how to take a photo "
          "can also open Camera. The shutter always stays under user control.\n")
    print("| Request | Rule | Native call and confidence | Passed first check |")
    print("|---|---|---|---|")
    for i, (index, encoded) in enumerate(items):
        row = json.loads(base64.b64decode(encoded, validate=True))
        if row["variant"] != "camera" or int(index) != 100+i:
            raise ValueError("Invalid camera capture")
        row["expected"] = None  # Use only the gate, no accuracy label for this exploratory set.
        passed = "Yes" if decide(row, 75, False)[0] == "direct" else "No"
        print(f"| {row['query']} | {row['rule'] or '—'} | {show(row['first'])} | {passed} |")


if __name__ == "__main__":
    main()
