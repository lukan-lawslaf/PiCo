"""Join the phone's unmodified JNI predictions with expectations only after inference."""
import base64
import json
import re
import sys
from pathlib import Path

cases = json.loads(Path(__file__).with_name("needle_expected.json").read_text(encoding="utf-8"))
data = Path(sys.argv[1]).read_bytes()
lines = data.decode("utf-16" if data.startswith(b"\xff\xfe") else "utf-8-sig")
records = re.findall(r"^INSTRUMENTATION_RESULT: needle(\d+)=(\S+)", lines, re.M)
if "INSTRUMENTATION_CODE: -1" not in lines or len(records) != len(cases):
    raise SystemExit("Incomplete instrumentation run")
for i, (number, encoded) in enumerate(sorted(records)):
    row = json.loads(base64.b64decode(encoded, validate=True))
    if int(number) != i + 100 or row["query"] != cases[i]["query"]:
        raise SystemExit(f"Unexpected prompt at {i}")
    row["expected"] = cases[i]["expected"]
    print(json.dumps(row, ensure_ascii=True))
