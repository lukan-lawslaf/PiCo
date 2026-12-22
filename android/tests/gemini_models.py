"""Check Google's list of Live models for this developer's key without printing credentials."""
import json
import os
import re
from pathlib import Path
from http.client import HTTPSConnection

def credentials():
    for name in ("GEMINI_API_KEY", "Gemini_key", "GOOGLE_API_KEY"):
        if os.getenv(name):
            return os.environ[name].strip()
    path = Path(__file__).resolve().parents[2] / ".env"
    if path.is_file():
        for line in path.read_text(encoding="utf-8-sig").splitlines():
            match = re.match(r"^\s*(?:export\s+)?(?:gemini_key|gemini_api_key|google_api_key)\s*=\s*([^#\s]+)", line, re.I)
            if match:
                return match[1].strip("'\"")
    raise SystemExit("Set GEMINI_API_KEY locally first.")

def list_models(method="bidiGenerateContent"):
    key = credentials()
    if not re.fullmatch(r"[A-Za-z0-9_.-]{16,256}", key):
        raise SystemExit("Invalid Gemini key format.")
    conn = HTTPSConnection("generativelanguage.googleapis.com", timeout=20)
    try:
        conn.request("GET", "/v1beta/models?pageSize=1000", headers={"x-goog-api-key":key})
        response = conn.getresponse()
        if response.status != 200:
            raise SystemExit(f"Google model listing returned HTTP {response.status}.")
        data = json.loads(response.read())
        return [row["name"] for row in data["models"]
                if method in row.get("supportedGenerationMethods", [])
                and re.fullmatch(r"models/[a-z0-9.-]+",row.get("name",""))]
    except (OSError, ValueError, KeyError) as ex:
        raise SystemExit("Gemini model list check failed: " + type(ex).__name__) from None
    finally:
        conn.close()

if __name__ == "__main__":
    import sys
    print(list_models("generateContent" if "--studio" in sys.argv else "bidiGenerateContent"))
