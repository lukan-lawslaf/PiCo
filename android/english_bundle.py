"""Verify and unpack the reviewed Google Colab export without modifying stock weights."""
import argparse
import hashlib
import tempfile
import zipfile
from pathlib import Path

ENGLISH_DIGEST = "91868e2b7b24d2d37da4137b00d58c9dcd4747e753c7aa65b03b1629631afd3a"
ENGLISH_DIR = Path(__file__).resolve().parents[1] / ".models" / ("english-" + ENGLISH_DIGEST[:12]) / "lfm"
ARCHIVE_SHA = "0b080c8b65b9aad67675ba512862ac47d2b328cad5267b3e52511e297405a0b5"
LICENSE_SHA = "4d28ca14dedc0b3d0fcc2b3339f0e79931faa33874f3d24f522183a8fc70068c"


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def install(archive):
    home = ENGLISH_DIR.parent
    home.parent.mkdir(exist_ok=True)
    with archive.open("rb") as source:
        if hashlib.file_digest(source, "sha256").hexdigest() != ARCHIVE_SHA:
            raise SystemExit("Unknown Cactus export. Expected the verified Pico English INT4 ZIP.")
        if not home.exists():
            with tempfile.TemporaryDirectory(dir=home.parent) as stage:
                unpack = Path(stage) / "bundle"
                with zipfile.ZipFile(source) as zipped:
                    zipped.extractall(unpack)
                unpack.rename(home)
    if digest(home / "LiquidAI-LICENSE") != LICENSE_SHA:
        raise SystemExit("Unexpected model license")
    print("Pico English assets:", ENGLISH_DIR)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    install(parser.parse_args().archive)
