"""Run once online to populate Pico's local Phase 1 caches."""

import argparse
import hashlib
import os
import shutil
import sys
import sysconfig
import tempfile
import zipfile
from pathlib import Path
from urllib.request import urlopen

from pico_runtime import ROOT


LFM_REVISION = "e9b5d30cb010281ad4ffdf91c20a85795c0e9cce"
LFM_BUNDLE = "lfm2.5-350m-int4"
LFM_SHA256 = "2ff2b73704c1a2507d83feaa67fde32c3d6f7f892e5eabd3583d17a9f84d2111"

# The Windows DLL extracted by the cactus-compute 4.3.1 SDK.
NEEDLE_WINDOWS_ENGINE_SHA256 = "b0e7cdb1258a7463c450376f642ca235fc630e2472ba1b6bf5585a31f86c5841"

GGUF_FILENAME = "LFM2.5-350M-Q4_0.gguf"
GGUF_REVISION = "657e078c94084481950a2d555a941481f715536b"
GGUF_SHA256 = "85e32858daafad55b7bcd6b97a1343ee0661188e8036f9862d14d6b563142f50"

LLAMA_RELEASE = "b12930"
LLAMA_ARCHIVE = f"llama-{LLAMA_RELEASE}-bin-win-cpu-x64.zip"
LLAMA_URL = f"https://github.com/ggml-org/llama.cpp/releases/download/{LLAMA_RELEASE}/{LLAMA_ARCHIVE}"
LLAMA_SHA256 = "a1ce0f00f42a8cb7f3eff56b34f5f795c4b8a727b759119209fcfeeba2293bd0"
LLAMA_COMMIT = "7d58ebd90fb169f49ef5c55c953ef8c8e1413096"
LLAMA_LICENSE_URL = f"https://raw.githubusercontent.com/ggml-org/llama.cpp/{LLAMA_COMMIT}/LICENSE"
LLAMA_LICENSE_SHA256 = "94f29bbed6a22c35b992c5c6ebf0e7c92f13b836b90f36f461c9cf2f0f1d010d"
LLAMA_ARCHIVE_FILES = (
    "llama-server.exe",
    "llama-server-impl.dll",
    "llama-common.dll",
    "llama.dll",
    "mtmd.dll",
    "ggml.dll",
    "ggml-base.dll",
    "ggml-cpu-alderlake.dll",
    "ggml-cpu-cannonlake.dll",
    "ggml-cpu-cascadelake.dll",
    "ggml-cpu-cooperlake.dll",
    "ggml-cpu-haswell.dll",
    "ggml-cpu-icelake.dll",
    "ggml-cpu-ivybridge.dll",
    "ggml-cpu-piledriver.dll",
    "ggml-cpu-sandybridge.dll",
    "ggml-cpu-sapphirerapids.dll",
    "ggml-cpu-skylakex.dll",
    "ggml-cpu-sse42.dll",
    "ggml-cpu-x64.dll",
    "ggml-cpu-zen4.dll",
    "libomp.dll",
    "LICENSE-LLVM-OpenMP",
)


def checksum(path):
    with path.open("rb") as source:
        return hashlib.file_digest(source, "sha256").hexdigest()


def require_checksum(path, expected):
    if checksum(path) != expected:
        raise RuntimeError(f"Checksum mismatch for {path.name}.")


def download_verified(url, target, expected):
    with urlopen(url, timeout=60) as response, target.open("wb") as output:
        shutil.copyfileobj(response, output)
    require_checksum(target, expected)


def setup_needle(tag):
    from cactus.agent import fetch

    library = Path(fetch.engine_cache_dir()) / fetch.lib_name(tag=tag)
    if tag != "win_amd64" or not library.is_file() or checksum(library) != NEEDLE_WINDOWS_ENGINE_SHA256:
        fetch.fetch_library(tag=tag)

    weights = Path(fetch.cache_dir(3)) / fetch.base_weights(3)
    if not weights.is_file() or checksum(weights) != fetch.MODEL_SHA256[3]:
        weights = Path(fetch.fetch_weights(3))
    print(f"Needle ready: {weights}", flush=True)


def setup_desktop_model(models, staging):
    from huggingface_hub import hf_hub_download

    target = models / GGUF_FILENAME
    if target.is_file() and checksum(target) == GGUF_SHA256:
        print(f"Keeping existing GGUF model: {target}")
        return

    print(f"Downloading {GGUF_FILENAME} from Liquid AI", flush=True)
    downloaded = hf_hub_download(
        "LiquidAI/LFM2.5-350M-GGUF",
        filename=GGUF_FILENAME,
        revision=GGUF_REVISION,
        cache_dir=staging / "hub",
    )
    # Hugging Face can return a link to the downloaded blob.
    model = Path(downloaded).resolve(strict=True)
    require_checksum(model, GGUF_SHA256)
    model.replace(target)
    print(f"GGUF model ready: {target}")


def setup_llama(cache, staging):
    target = cache / "llama"
    marker = target / ".release"
    if marker.is_file() and marker.read_text(encoding="ascii").strip() == LLAMA_SHA256:
        if all((target / name).is_file() for name in (*LLAMA_ARCHIVE_FILES, "LICENSE")):
            print(f"Keeping existing llama.cpp runtime: {target}")
            return
    if target.exists():
        raise RuntimeError(f"Incomplete or different llama.cpp release at {target}. Move it aside before retrying.")

    print(f"Downloading the llama.cpp {LLAMA_RELEASE} Windows CPU runtime", flush=True)
    archive = staging / LLAMA_ARCHIVE
    download_verified(LLAMA_URL, archive, LLAMA_SHA256)

    runtime = staging / "llama"
    runtime.mkdir()
    with zipfile.ZipFile(archive) as bundle:
        for name in LLAMA_ARCHIVE_FILES:
            bundle.extract(name, runtime)
    download_verified(LLAMA_LICENSE_URL, runtime / "LICENSE", LLAMA_LICENSE_SHA256)
    (runtime / ".release").write_text(LLAMA_SHA256 + "\n", encoding="ascii")
    runtime.rename(target)
    print(f"llama.cpp runtime ready: {target}")


def setup_phone_model(models, staging):
    from huggingface_hub import hf_hub_download

    target = models / LFM_BUNDLE
    if (target / "config.txt").is_file() and (target / "token_embeddings.weights").is_file():
        print(f"Keeping existing Cactus LFM bundle: {target}")
        return
    if target.exists():
        raise RuntimeError(f"Incomplete LFM bundle at {target}. Move it aside before retrying.")

    downloaded = hf_hub_download(
        "Cactus-Compute/LFM2.5-350M",
        filename=f"weights/{LFM_BUNDLE}.zip",
        revision=LFM_REVISION,
        cache_dir=staging / "hub",
    )
    archive = Path(downloaded)
    require_checksum(archive, LFM_SHA256)
    extracted = staging / LFM_BUNDLE
    with zipfile.ZipFile(archive) as bundle:
        bundle.extractall(extracted)
    if not (extracted / "config.txt").is_file() or not (extracted / "token_embeddings.weights").is_file():
        raise RuntimeError("The downloaded Cactus LFM bundle is missing its config or token weights.")
    extracted.rename(target)
    print(f"Cactus LFM bundle ready: {target}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--phone-weights", action="store_true", help="Also cache the Cactus LFM bundle for mobile.")
    args = parser.parse_args()

    cache = ROOT / ".cache"
    models = ROOT / ".models"
    models.mkdir(exist_ok=True)
    cache.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=cache) as path:
        staging = Path(path)
        os.environ.update(
            XDG_CACHE_HOME=str(cache),
            HF_HOME=str(staging),
            HF_HUB_CACHE=str(staging / "hub"),
            HF_XET_CACHE=str(staging / "xet"),
            HF_HUB_OFFLINE="0",
            HF_HUB_DISABLE_TELEMETRY="1",
            CACTUS_TELEMETRY="0",
        )
        tag = sysconfig.get_platform().replace("-", "_") if sys.platform == "win32" else None
        setup_needle(tag)

        if tag == "win_amd64":
            setup_llama(cache, staging)
            setup_desktop_model(models, staging)
        if tag != "win_amd64" or args.phone_weights:
            setup_phone_model(models, staging)


if __name__ == "__main__":
    main()
