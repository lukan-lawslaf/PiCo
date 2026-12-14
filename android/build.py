"""Build a signed local test APK directly with Android SDK tools and JDK 17+."""
from pathlib import Path
import argparse
import os
import shutil
import subprocess
import tempfile
import zipfile

root = Path(__file__).resolve().parent
src = root / "app/src/main"
out = root / "build"
sdk = Path(os.getenv("ANDROID_HOME") or os.getenv("ANDROID_SDK_ROOT") or
           Path.home() / "AppData/Local/Android/Sdk")
tools = sdk / "build-tools/36.0.0"
framework = sdk / "platforms/android-36/android.jar"
jdk = Path(os.environ["JAVA_HOME"]) / "bin" if os.getenv("JAVA_HOME") else None


def run(cmd, *args):
    if cmd in ("javac", "java", "keytool") and jdk:
        cmd = jdk / cmd
    subprocess.run([cmd, *args], check=True)


def build(lite):
    out.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=out) as folder:
        stage = Path(folder)
        classes, dex = stage / "classes", stage / "dex"
        classes.mkdir()
        dex.mkdir()
        base = stage / "base.apk"
        lib = src / "jniLibs/arm64-v8a/libpico_needle.so"
        model = src / "assets/needle3.cact"
        if not lite and not (lib.exists() and model.exists()):
            raise SystemExit("Stage the Needle assets first or use --lite for parser-only tests.")
        run(tools / "aapt2", "compile", "--dir", src / "res", "-o", stage / "res.zip")
        run(tools / "aapt2", "link", "-o", base, "--manifest", src / "AndroidManifest.xml",
            "-I", framework, "--java", stage, stage / "res.zip")
        run("javac", "-encoding", "UTF-8", "--release", "8", "-classpath", framework,
            "-d", classes, *sorted((src / "java").rglob("*.java")), *stage.rglob("R.java"))
        jar = stage / "classes.jar"
        with zipfile.ZipFile(jar, "w") as z:
            for path in sorted(classes.rglob("*.class")):
                z.write(path, path.relative_to(classes))
        run("java", "-cp", tools / "lib/d8.jar", "com.android.tools.r8.D8",
            "--lib", framework, "--min-api", "26", "--output", dex, jar)
        with zipfile.ZipFile(base, "a") as apk:
            apk.write(dex / "classes.dex", "classes.dex", zipfile.ZIP_DEFLATED)
            if not lite:
                apk.write(model, "assets/needle3.cact")
                apk.write(src / "assets/cactus-license.txt", "assets/cactus-license.txt")
                for so in lib.parent.glob("*.so"):
                    apk.write(so, "lib/arm64-v8a/" + so.name, zipfile.ZIP_DEFLATED)
        aligned = stage / "aligned.apk"
        run(tools / "zipalign", "-P", "16", "4", base, aligned)
        key = root / "debug.keystore"
        if not key.exists():
            run("keytool", "-genkeypair", "-keystore", key, "-storepass", "android",
                "-alias", "androiddebugkey", "-keypass", "android", "-keyalg", "RSA",
                "-keysize", "2048", "-validity", "3650", "-dname", "CN=Pico Local Debug")
        signer = tools / "lib/apksigner.jar"
        apk = stage / "signed.apk"
        run("java", "-jar", signer, "sign", "--ks", key, "--ks-pass", "pass:android",
            "--out", apk, aligned)
        run("java", "-jar", signer, "verify", "--verbose", apk)
        run(tools / "zipalign", "-c", "-P", "16", "4", apk)
        dest = out / ("Pico-lite.apk" if lite else "Pico.apk")
        shutil.copyfile(apk, dest)
        print(dest, dest.stat().st_size, "bytes")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--lite", action="store_true", help="omit ARM library and model")
    build(parser.parse_args().lite)
