"""Build and stage the Android arm64 Cactus runtime and models before assembling the APK."""

import argparse
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import sys
from tempfile import TemporaryDirectory
from urllib.request import urlopen


ANDROID = Path(__file__).resolve().parent
PICO = ANDROID.parent
MAIN = ANDROID / "app" / "src" / "main"
ENGINE_VERSION = "4.2.2"
ENGINE_REVISION = "7a7cdaecce37d83bea9060a1b8be81daba02c00c"
ENGINE_URL = (f"https://huggingface.co/Cactus-Compute/cactus/resolve/{ENGINE_REVISION}"
              f"/releases/{ENGINE_VERSION}/android-arm64")
ENGINE_CACHE = PICO / ".cache" / "android-needle" / ENGINE_VERSION
ENGINE_FILES = {
    "cactus.h": "79d1afac0ae2945590b55253de71a69c4e8ac79bd4e7d5d53bafd4ece36bab1b",
    "libcactus.a": "c46f6455475f7af2c03490ad4f2723f5fe928c90096e1b23aaec4b00493b59ea",
}
MODEL_REVISION = "d6c7d6a2e9655505e0f8e23339356dd1705900eb"
MODEL_FILE = "needle3.cact"
MODEL_URL = f"https://huggingface.co/Cactus-Compute/needle3/resolve/{MODEL_REVISION}/{MODEL_FILE}"
MODEL_HASH = "c9d915eca282ed42d1a09b143b592adb4cc6744ffe2d294adf5cfc5548170c38"
MIRAGE_REVISION = "3d03cee88c0acbe4e71b94b567ab14e6e55f40c9"
MIRAGE_FILE = "mirage.cact"
MIRAGE_URL = f"https://huggingface.co/Cactus-Compute/mirage/resolve/{MIRAGE_REVISION}/{MIRAGE_FILE}"
MIRAGE_HASH = "4249a0f7515272ff76b9414bec17d7e7daf84b15b66c7fb4f17fce1e66f9f237"
LICENSE_FILE = "cactus-license.txt"
LICENSE_URL = f"{ENGINE_URL.rsplit('/', 1)[0]}/LICENSE"
LICENSE_HASH = "cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30"
NDK_VERSION = "27.2.12479018"


def valid_file(path, sha256):
    if not path.is_file():
        return False
    with path.open("rb") as source:
        return hashlib.file_digest(source, "sha256").hexdigest() == sha256


def download_if_needed(path, url, sha256):
    if valid_file(path, sha256):
        return

    path.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=path.parent) as temporary:
        staged = Path(temporary) / path.name
        print(f"Downloading {path.name}", flush=True)
        with urlopen(url, timeout=60) as response, staged.open("wb") as output:
            shutil.copyfileobj(response, output)
        if not valid_file(staged, sha256):
            raise RuntimeError(f"Downloaded {path.name} failed SHA-256 verification")
        staged.replace(path)


def find_compiler(ndk):
    compiler_name = "clang++.exe" if sys.platform == "win32" else "clang++"
    compiler = next((ndk / "toolchains" / "llvm" / "prebuilt").glob(f"*/bin/{compiler_name}"), None)
    if compiler is None:
        raise FileNotFoundError(f"Android NDK compiler is missing at {ndk}. Pass --ndk with its path.")
    return compiler


def default_ndk():
    ndk = os.environ.get("ANDROID_NDK_HOME") or os.environ.get("ANDROID_NDK_ROOT")
    if ndk:
        return Path(ndk)
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if sdk:
        sdk_dir = Path(sdk)
    elif sys.platform == "win32":
        user_local = Path.home() / "AppData" / "Local"
        sdk_dir = Path(os.environ.get("LOCALAPPDATA", user_local)) / "Android" / "Sdk"
        if not sdk_dir.is_dir():
            sdk_dir = user_local / "Android" / "Sdk"
    elif sys.platform == "darwin":
        sdk_dir = Path.home() / "Library" / "Android" / "sdk"
    else:
        sdk_dir = Path.home() / "Android" / "Sdk"
    return sdk_dir / "ndk" / NDK_VERSION


def stage_asset(cached, url, sha256):
    target = MAIN / "assets" / cached.name
    if valid_file(target, sha256):
        return target

    download_if_needed(cached, url, sha256)
    target.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=target.parent) as temporary:
        staged = Path(temporary) / target.name
        shutil.copyfile(cached, staged)
        staged.replace(target)
    return target


def build_engine(compiler, reverse=False):
    for filename, sha256 in ENGINE_FILES.items():
        download_if_needed(ENGINE_CACHE / filename, f"{ENGINE_URL}/{filename}", sha256)

    output = MAIN / "jniLibs" / "arm64-v8a" / ("libpico_reverse.so" if reverse else "libpico_needle.so")
    output.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=output.parent) as temporary:
        staged = Path(temporary) / output.name
        subprocess.run([
            compiler, "--target=aarch64-linux-android26", "-shared", "-fPIC", "-O2", "-std=c++17",
            "-static-libstdc++", "-fvisibility=hidden", "-Wl,--exclude-libs,ALL", "-Wl,--strip-all",
            "-Wl,-z,defs", "-Wl,-z,max-page-size=16384", "-Wl,-soname," + output.name,
            *(["-DPICO_REVERSED"] if reverse else []),
            "-I", ENGINE_CACHE, MAIN / "cpp" / "needle_jni.cpp", ENGINE_CACHE / "libcactus.a",
            "-landroid", "-llog", "-o", staged,
        ], check=True)
        staged.replace(output)
    return output


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ndk", type=Path, default=default_ndk(), help="Android NDK installation path")
    args = parser.parse_args()
    try:
        engine = build_engine(find_compiler(args.ndk))
        build_engine(find_compiler(args.ndk), reverse=True)
        cached_model = PICO / ".cache" / "cactus" / "models" / "needle3" / MODEL_REVISION / MODEL_FILE
        weights = stage_asset(cached_model, MODEL_URL, MODEL_HASH)
        cached_mirage = PICO / ".cache" / "cactus" / "models" / "mirage" / MIRAGE_REVISION / MIRAGE_FILE
        vision_weights = stage_asset(cached_mirage, MIRAGE_URL, MIRAGE_HASH)
        stage_asset(ENGINE_CACHE / LICENSE_FILE, LICENSE_URL, LICENSE_HASH)
    except (OSError, RuntimeError, subprocess.CalledProcessError) as error:
        parser.exit(1, f"Needle setup failed: {error}\n")
    print(f"Needle library: {engine}")
    print(f"Needle weights: {weights}")
    print(f"Mirage weights: {vision_weights}")


if __name__ == "__main__":
    main()
