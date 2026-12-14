"""Download the pinned voice models once. Runtime loading uses local files."""

import shutil
import tarfile
from pathlib import Path
from tempfile import TemporaryDirectory

from pico_runtime import ROOT
from setup_models import checksum, download_verified, require_checksum


WHISTLE_WEIGHTS = ROOT / ".models" / "whistle" / "whistle.cact"
HEART_NANO_DIR = ROOT / ".models" / "sanotts" / "heartnano-dsp"
HEART_NANO_ARCHIVE = "heartnano-dsp-s48k65.tar.gz"
HEART_NANO_URL = f"https://github.com/Ampixa/sanoTTS/releases/download/voices-v2/{HEART_NANO_ARCHIVE}"
HEART_NANO_SHA256 = "c869dd28617b0c92b13c1096df2cc655f8fc8009be59fdf73f4b349e325f72bd"
HEART_NANO_FILES = {
    "dsp_decoder.npz": "caca0d0ab83ff2b774e61d28bd5dd409e053ba9f8632b48a3f1c8a003fc44029",
    "front_q8.bin": "a8681189df2e8299800c56179b66d8c274cc6756cee2114492ef9b6898354acb",
    "model_q8.bin": "27dd30dadd949fe5b733849550f15a0c9b3d018e2a5277cc5c0081430ed07d0b",
    "nano_q8_meta.h": "fb6298b5d2cb595139151796374e32d87532f05f6b7340d942f2d963e68d5692",
    "meta.json": "f05669fa2aff9394cf3a4fff523b35efd821ec0eac7d9dd0c01d25883a3c0ce5",
}


def setup_whistle():
    from cactus.agent import fetch

    model = fetch.WHISTLE
    expected = fetch.MODEL_SHA256[model]
    if WHISTLE_WEIGHTS.is_file() and checksum(WHISTLE_WEIGHTS) == expected:
        return

    repo = fetch.MODEL_REPOS[model]
    revision = fetch.MODEL_REVISIONS[model]
    url = f"https://huggingface.co/{repo}/resolve/{revision}/{WHISTLE_WEIGHTS.name}"
    WHISTLE_WEIGHTS.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=WHISTLE_WEIGHTS.parent) as staging:
        model_file = Path(staging) / WHISTLE_WEIGHTS.name
        download_verified(url, model_file, expected)
        model_file.replace(WHISTLE_WEIGHTS)


def setup_heart_nano():
    if all(
        (HEART_NANO_DIR / name).is_file() and checksum(HEART_NANO_DIR / name) == expected
        for name, expected in HEART_NANO_FILES.items()
    ):
        return

    HEART_NANO_DIR.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=HEART_NANO_DIR.parent) as staging:
        stage = Path(staging)
        archive_path = stage / HEART_NANO_ARCHIVE
        download_verified(HEART_NANO_URL, archive_path, HEART_NANO_SHA256)
        with tarfile.open(archive_path, "r:gz") as archive:
            for name, expected in HEART_NANO_FILES.items():
                member = archive.getmember(name)
                if not member.isfile():
                    raise RuntimeError(f"Unexpected Heart Nano archive member: {name}")
                target = stage / name
                with archive.extractfile(member) as source, target.open("wb") as output:
                    shutil.copyfileobj(source, output)
                require_checksum(target, expected)

        HEART_NANO_DIR.mkdir(exist_ok=True)
        for name in HEART_NANO_FILES:
            (stage / name).replace(HEART_NANO_DIR / name)


def load_heart_nano():
    """Load the offline English voice with sanoTTS's bundled NumPy phonemizer."""
    if not all((HEART_NANO_DIR / name).is_file() for name in HEART_NANO_FILES):
        raise FileNotFoundError("Heart Nano is missing. Run setup_voice.py while online.")

    from sanotts import Synthesizer

    return Synthesizer(voice="heart-nano", voice_dir=HEART_NANO_DIR, nano_g2p="lexicon")


def main():
    setup_whistle()
    setup_heart_nano()
    print(f"Whistle ready at {WHISTLE_WEIGHTS}")
    print(f"Heart Nano ready at {HEART_NANO_DIR}")


if __name__ == "__main__":
    main()
