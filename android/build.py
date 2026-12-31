"""Build a signed local test APK directly with Android SDK tools and JDK 17+."""
from pathlib import Path
import argparse
import hashlib
import os
import shutil
import struct
import subprocess
import tempfile
import zipfile
import urllib.request

root = Path(__file__).resolve().parent
src = root / "app/src/main"
out = root / "build"
sdk = Path(os.getenv("ANDROID_HOME") or os.getenv("ANDROID_SDK_ROOT") or
           Path.home() / "AppData/Local/Android/Sdk")
tools = sdk / "build-tools/36.0.0"
framework = sdk / "platforms/android-36/android.jar"
jdk = Path(os.environ["JAVA_HOME"]) / "bin" if os.getenv("JAVA_HOME") else None

# Immutable inputs. No provider settings or credentials are read at build time.
LIVE_LIBS = {
    "org/java-websocket/Java-WebSocket/1.6.0/Java-WebSocket-1.6.0.jar":
        "eae29213e4f16515639c28957200f011b3967fffcada1962cf0255d24919c22f",
    "org/slf4j/slf4j-api/2.0.13/slf4j-api-2.0.13.jar":
        "e7c2a48e8515ba1f49fa637d57b4e2f590b3f5bd97407ac699c3aa5efb1204a9",
    "org/slf4j/slf4j-nop/2.0.13/slf4j-nop-2.0.13.jar":
        "8962a107b4a8bdf80b6c17e470cd3614ad3329643833ff5cf0c60c7dce9deaac",
}


def live_dependencies():
    cache = root / "build/deps"
    cache.mkdir(parents=True, exist_ok=True)
    for artifact, digest in LIVE_LIBS.items():
        path = cache / Path(artifact).name
        if path.is_file():
            data = path.read_bytes()
        else:
            with urllib.request.urlopen("https://repo.maven.apache.org/maven2/" + artifact, timeout=30) as response:
                data = response.read(2 * 1024 * 1024)
        if hashlib.sha256(data).hexdigest() != digest:
            raise SystemExit("Unexpected dependency digest for " + path.name)
        if not path.exists():
            path.write_bytes(data)
        yield path


def run(cmd, *args):
    if cmd in ("javac", "java", "keytool") and jdk:
        cmd = jdk / cmd
    subprocess.run([cmd, *args], check=True)


def bundle_lfm(apk, english):
    from setup_lfm import SOURCE
    from english_bundle import ENGLISH_DIR, ENGLISH_DIGEST, LICENSE_SHA, digest as file_digest
    folder = ENGLISH_DIR if english else root.parent / ".models/lfm2.5-350m-int4"
    expected = ENGLISH_DIGEST if english else "80063cddf81c56d6fcc830c44418ed2c9976528fa32c85fb87bd39c924d741f1"
    if not folder.is_dir() or not (SOURCE / "LICENSE").exists():
        raise SystemExit("Run setup_lfm.py first.")
    files = sorted(folder.iterdir(), key=lambda p: p.name)
    digest = hashlib.sha256()
    for path in files:
        digest.update(path.name.encode() + hashlib.sha256(path.read_bytes()).digest())
    if digest.hexdigest() != expected:
        raise SystemExit("Unexpected Cactus LFM bundle. Check the pinned INT4 download.")
    if english and file_digest(folder.parent / "LiquidAI-LICENSE") != LICENSE_SHA:
        raise SystemExit("Unexpected model license")
    with zipfile.ZipFile(apk, "a") as z:
        z.writestr("assets/lfm-sha256.txt", expected, zipfile.ZIP_DEFLATED)
        if english:
            z.write(folder.parent / "LiquidAI-LICENSE", "assets/LiquidAI-LICENSE", zipfile.ZIP_DEFLATED)
        z.write(SOURCE / "LICENSE", "assets/cactus-engine-license.txt", zipfile.ZIP_DEFLATED)
        for path in files:
            name = "assets/lfm/" + path.name
            if path.suffix != ".weights":
                z.write(path, name, zipfile.ZIP_DEFLATED)
                continue
            # mmap requires page alignment, including on Android's 16 KiB devices.
            info = zipfile.ZipInfo(name)
            offset = z.fp.tell() + 30 + len(name.encode("ascii"))
            pad = -offset % 16384
            if pad < 6:
                pad += 16384
            # Android's alignment extra field tells apksigner to preserve this
            # boundary even when earlier entries move during signing.
            info.extra = struct.pack("<HHH", 0xD935, pad - 4, 16384) + bytes(pad - 6)
            with path.open("rb") as source, z.open(info, "w") as target:
                shutil.copyfileobj(source, target)


def check_weights(apk):
    with zipfile.ZipFile(apk) as z, apk.open("rb") as raw:
        for info in z.infolist():
            if info.filename.endswith(".weights"):
                raw.seek(info.header_offset + 26)
                name_len, extra_len = struct.unpack("<HH", raw.read(4))
                if info.compress_type or (raw.tell() + name_len + extra_len) % 16384:
                    raise SystemExit(f"Cannot mmap {info.filename} at {raw.tell()+name_len+extra_len} in {apk.name}, extra={extra_len}")


def build(lite, english=False):
    out.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=out) as folder:
        stage = Path(folder)
        classes, dex = stage / "classes", stage / "dex"
        classes.mkdir()
        dex.mkdir()
        base = stage / "base.apk"
        lib = src / "jniLibs/arm64-v8a/libpico_needle.so"
        model = src / "assets/needle3.cact"
        mirage = src / "assets/mirage.cact"
        reverse = lib.with_name("libpico_reverse.so")
        if not lite and not (lib.exists() and reverse.exists() and model.exists() and mirage.exists()):
            raise SystemExit("Run setup_needle.py first or use --lite for parser-only tests.")
        lfm = lib.with_name("libpico_lfm.so")
        if not lite and not lfm.exists():
            raise SystemExit("Run setup_lfm.py first or use --lite for parser-only tests.")
        run(tools / "aapt2", "compile", "--dir", src / "res", "-o", stage / "res.zip")
        run(tools / "aapt2", "link", "-o", base, "--manifest", src / "AndroidManifest.xml",
            *(["--replace-version", "--version-name", "0.23-english-chat"] if english else []),
            "-I", framework, "--java", stage, stage / "res.zip")
        deps = list(live_dependencies()) if src == root / "app/src/main" else []
        run("javac", "-encoding", "UTF-8", "--release", "8", "-classpath", os.pathsep.join(map(str, [framework, *deps])),
            "-d", classes, *sorted((src / "java").rglob("*.java")), *stage.rglob("R.java"))
        jar = stage / "classes.jar"
        with zipfile.ZipFile(jar, "w") as z:
            for path in sorted(classes.rglob("*.class")):
                z.write(path, path.relative_to(classes))
            for dep in deps:
                with zipfile.ZipFile(dep) as archive:
                    for name in archive.namelist():
                        if name.endswith(".class") and not name.startswith("META-INF/") and name != "module-info.class":
                            z.writestr(name, archive.read(name))
        run("java", "-cp", tools / "lib/d8.jar", "com.android.tools.r8.D8",
            "--lib", framework, "--min-api", "26", "--output", dex, jar)
        with zipfile.ZipFile(base, "a") as apk:
            apk.write(dex / "classes.dex", "classes.dex", zipfile.ZIP_DEFLATED)
            if deps:
                apk.writestr("META-INF/services/org.slf4j.spi.SLF4JServiceProvider",
                             "org.slf4j.nop.NOPServiceProvider\n")
                apk.write(src / "assets/live-notices.txt", "assets/live-notices.txt", zipfile.ZIP_DEFLATED)
                # Both app builds validate online and Live calls against the same registry.
                apk.write(src / "assets/tools.json", "assets/tools.json")
                if lite:
                    apk.writestr("assets/operator-fixture", b"test")
            if not lite:
                apk.write(model, "assets/needle3.cact")
                apk.write(mirage, "assets/mirage.cact")
                apk.write(src / "assets/cactus-license.txt", "assets/cactus-license.txt")
                for so in (lib, reverse, lfm):
                    apk.write(so, "lib/arm64-v8a/" + so.name, zipfile.ZIP_DEFLATED)
        aligned = stage / "aligned.apk"
        run(tools / "zipalign", "-P", "16", "4", base, aligned)
        if not lite:
            bundle_lfm(aligned, english)
            check_weights(aligned)
        key = root / "debug.keystore"
        if not key.exists():
            run("keytool", "-genkeypair", "-keystore", key, "-storepass", "android",
                "-alias", "androiddebugkey", "-keypass", "android", "-keyalg", "RSA",
                "-keysize", "2048", "-validity", "3650", "-dname", "CN=Pico Local Debug")
        signer = tools / "lib/apksigner.jar"
        apk = stage / "signed.apk"
        run("java", "-jar", signer, "sign", "--ks", key, "--ks-pass", "pass:android",
            "--alignment-preserved", "true", "--out", apk, aligned)
        run("java", "-jar", signer, "verify", "--verbose", apk)
        run(tools / "zipalign", "-c", "-P", "16", "4", apk)
        if not lite:
            check_weights(apk)
        dest = out / ("Pico-lite.apk" if lite else "Pico-English.apk" if english else "Pico.apk")
        shutil.copyfile(apk, dest)
        print(dest, dest.stat().st_size, "bytes")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--lite", action="store_true", help="omit ARM library and model")
    mode.add_argument("--english", action="store_true", help="bundle the verified Pico English INT4 export")
    args = parser.parse_args()
    build(args.lite, args.english)
