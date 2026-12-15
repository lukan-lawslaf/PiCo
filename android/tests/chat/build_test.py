"""Build a separate, same-key instrumentation APK for manual phone tests."""
from pathlib import Path
import sys

root = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(root))
import build

build.src = Path(__file__).parent / "app/src/main"
build.out = root / "build/chat"
build.build(True)
