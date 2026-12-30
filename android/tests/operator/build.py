"""Build synthetic fixture with the locally installed Android SDK and JDK."""
from pathlib import Path
import os
import subprocess
import tempfile
import zipfile

here = Path(__file__).resolve().parent
android = here.parents[1]
out = android / "build" / "operator"
sdk = Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or Path.home() / "AppData/Local/Android/Sdk")
tools = sdk / "build-tools/36.0.0"
framework = sdk / "platforms/android-36/android.jar"
jdk = Path(os.environ["JAVA_HOME"]) / "bin" if os.getenv("JAVA_HOME") else None

def run(*args):
    command = str(jdk / args[0]) if jdk and args[0] in ("java", "javac") else str(args[0])
    subprocess.run([command, *map(str, args[1:])], check=True)

out.mkdir(parents=True, exist_ok=True)
with tempfile.TemporaryDirectory(dir=out) as directory:
    stage = Path(directory)
    classes, dex = stage / "classes", stage / "dex"
    classes.mkdir()
    dex.mkdir()
    base = stage / "base.apk"
    run(tools / "aapt2", "compile", "--dir", here / "res", "-o", stage / "res.zip")
    run(tools / "aapt2", "link", "-o", base, "--manifest", here / "AndroidManifest.xml", "-I", framework, "--java", stage, stage / "res.zip")
    run("javac", "-encoding", "UTF-8", "--release", "8", "-classpath", framework, "-d", classes, here / "MainActivity.java", *stage.rglob("R.java"))
    jar = stage / "classes.jar"
    with zipfile.ZipFile(jar, "w") as archive:
        for path in classes.rglob("*.class"):
            archive.write(path, path.relative_to(classes))
    run("java", "-cp", tools / "lib/d8.jar", "com.android.tools.r8.D8", "--lib", framework, "--min-api", "26", "--output", dex, jar)
    with zipfile.ZipFile(base, "a") as archive:
        archive.write(dex / "classes.dex", "classes.dex")
    aligned = stage / "aligned.apk"
    run(tools / "zipalign", "4", base, aligned)
    apk = out / "fixture.apk"
    run("java", "-jar", tools / "lib/apksigner.jar", "sign", "--ks", android / "debug.keystore", "--ks-pass", "pass:android", "--out", apk, aligned)
    run("java", "-jar", tools / "lib/apksigner.jar", "verify", "--verbose", apk)
    print(apk)
