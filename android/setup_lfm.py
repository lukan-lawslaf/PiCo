"""Build the LFM2-compatible Cactus runtime for Android using the Android NDK."""
from pathlib import Path
import argparse
import os
import shutil
import subprocess
from setup_needle import PICO, MAIN, default_ndk

REVISION = "40a7123b0788f5b38c5fe0daa0d909b4286fe773"
SOURCE = PICO / ".cache/c14"
BUILD = PICO / ".cache/lfm-build"


def prepare():
    if not (PICO / ".models/lfm2.5-350m-int4").is_dir():
        import sys
        sys.path.insert(0, str(PICO))
        from setup_models import setup_phone_model
        from tempfile import TemporaryDirectory
        (PICO / ".models").mkdir(exist_ok=True)
        with TemporaryDirectory(dir=PICO) as staging:
            setup_phone_model(PICO / ".models", Path(staging))
    if not SOURCE.exists():
        subprocess.run(["git", "clone", "--depth=1", "--filter=blob:none", "--sparse",
                        "--branch", "v1.14", "https://github.com/cactus-compute/engine.git", SOURCE], check=True)
    git = ["git", "-C", SOURCE]
    if subprocess.check_output(git + ["rev-parse", "HEAD"], text=True).strip() != REVISION:
        raise RuntimeError("Cactus engine revision differs from the pinned LFM build")
    if not (SOURCE / "libs/audio/wav.h").exists():
        subprocess.run(git + ["sparse-checkout", "set", "cactus", "libs/stb", "libs/audio"], check=True)


def build(ndk):
    tools = ndk.parents[1] / "cmake/3.31.6/bin"
    cmake = tools / ("cmake.exe" if os.name == "nt" else "cmake")
    ninja = tools / ("ninja.exe" if os.name == "nt" else "ninja")
    subprocess.run([cmake, "-S", MAIN / "cpp", "-B", BUILD, "-G", "Ninja",
                    f"-DCMAKE_MAKE_PROGRAM={ninja.as_posix()}",
                    f"-DCMAKE_TOOLCHAIN_FILE={ndk.as_posix()}/build/cmake/android.toolchain.cmake",
                    "-DANDROID_ABI=arm64-v8a", "-DANDROID_PLATFORM=android-26",
                    "-DANDROID_STL=c++_static", "-DCMAKE_BUILD_TYPE=Release",
                    f"-DCACTUS_DIR={SOURCE.as_posix()}"], check=True)
    subprocess.run([cmake, "--build", BUILD, "--target", "pico_lfm", "--parallel", "4"], check=True)
    dest = MAIN / "jniLibs/arm64-v8a"
    dest.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(BUILD / "libpico_lfm.so", dest / "libpico_lfm.so")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ndk", type=Path, default=default_ndk())
    args = parser.parse_args()
    prepare()
    build(args.ndk.resolve())
