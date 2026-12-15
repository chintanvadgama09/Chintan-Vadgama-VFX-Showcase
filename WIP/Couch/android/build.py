"""
Builds the Couch app for Android (app/Couch.apk) with the plain Android SDK tools. No Gradle.

    python android/build.py

Needs JDK 17 or newer, and the Android SDK with platforms;android-36 and build-tools;37.0.0.
It finds them through JAVA_HOME and ANDROID_HOME, or in their usual folders.

The app is signed with private/android.keystore, made on the first build. Keep that file:
phones only accept an update signed with the same key. It never goes into Git.
"""

import os
import re
import secrets
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
COUCH = HERE.parent
OUT = HERE / "build"
APK = COUCH / "app" / "Couch.apk"
SITE_APK = COUCH.parent / "TC" / "Couch.apk"     # the website copy: phones anywhere download it there
PRIVATE = COUCH / "private"
KEYSTORE = PRIVATE / "android.keystore"
KEY_PASS = PRIVATE / "android-keystore-password.txt"
PLATFORM, BUILD_TOOLS, MIN_SDK, TARGET_SDK = "android-36", "37.0.0", 26, 36
EXE = ".exe" if os.name == "nt" else ""
BAT = ".bat" if os.name == "nt" else ""


def first(*paths):
    for p in paths:
        if p and Path(p).is_dir():
            return Path(p)
    return None


def find_sdk():
    home = Path.home()
    sdk = first(os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT"),
                Path(os.environ.get("LOCALAPPDATA", home)) / "Android" / "Sdk", home / "AndroidTools" / "sdk")
    if not sdk or not (sdk / "build-tools" / BUILD_TOOLS).is_dir() or not (sdk / "platforms" / PLATFORM).is_dir():
        sys.exit(f"Android SDK with {PLATFORM} and build-tools {BUILD_TOOLS} not found. Set ANDROID_HOME.")
    return sdk


def find_jdk():
    jdk = first(os.environ.get("JAVA_HOME"), Path.home() / "AndroidTools" / "jdk17")
    if jdk and (jdk / "bin" / f"javac{EXE}").is_file():
        return jdk
    javac = shutil.which("javac")
    if javac:
        return Path(javac).resolve().parent.parent
    sys.exit("JDK 17 or newer not found. Set JAVA_HOME.")


def run(cmd, env=None):
    print("  ", Path(str(cmd[0])).stem, *[str(c) for c in cmd[1:3]], "...")
    subprocess.run([str(c) for c in cmd], check=True, env=env)


def version():
    text = (HERE / "src" / "com" / "chintanart" / "couch" / "Proto.java").read_text("utf-8")
    name = re.search(r'APP_VERSION = "([\d.]+)"', text)[1]
    parts = [int(x) for x in name.split(".")] + [0, 0]
    return name, parts[0] * 10000 + parts[1] * 100 + parts[2]


def signing_key(jdk, env):
    """The app's own key, made once. Its password is random and stays next to it."""
    PRIVATE.mkdir(exist_ok=True)
    if not KEY_PASS.is_file():
        KEY_PASS.write_text(secrets.token_urlsafe(24), "utf-8")
    password = KEY_PASS.read_text("utf-8").strip()
    env = {**env, "COUCH_KEY_PASS": password}
    if not KEYSTORE.is_file():
        run([jdk / "bin" / f"keytool{EXE}", "-genkeypair", "-keystore", KEYSTORE, "-alias", "couch",
             "-keyalg", "RSA", "-keysize", "3072", "-validity", "36500", "-dname", "CN=Couch",
             "-storepass:env", "COUCH_KEY_PASS", "-keypass:env", "COUCH_KEY_PASS", "-noprompt"], env)
    return env


def main():
    sdk, jdk = find_sdk(), find_jdk()
    tools = sdk / "build-tools" / BUILD_TOOLS
    android_jar = sdk / "platforms" / PLATFORM / "android.jar"
    env = {**os.environ, "JAVA_HOME": str(jdk)}
    name, code = version()
    print(f"Building Couch {name} for Android")

    shutil.rmtree(OUT, ignore_errors=True)
    OUT.mkdir()
    # The phone page goes inside the app, so the controls look and work the same as in the browser.
    shutil.copytree(COUCH / "web" / "phone", OUT / "assets" / "web")

    run([tools / f"aapt2{EXE}", "compile", "--dir", HERE / "res", "-o", OUT / "res.zip"])
    run([tools / f"aapt2{EXE}", "link", "-I", android_jar, "--manifest", HERE / "AndroidManifest.xml",
         "--min-sdk-version", MIN_SDK, "--target-sdk-version", TARGET_SDK,
         "--version-code", code, "--version-name", name, "-A", OUT / "assets",
         "--java", OUT / "gen", "-o", OUT / "base.apk", OUT / "res.zip"])

    sources = sorted((HERE / "src").rglob("*.java")) + sorted((OUT / "gen").rglob("*.java"))
    (OUT / "classes").mkdir()
    run([jdk / "bin" / f"javac{EXE}", "-source", "8", "-target", "8", "-bootclasspath", android_jar,
         "-encoding", "UTF-8", "-Xlint:all,-options", "-Werror", "-d", OUT / "classes", *sources])
    with zipfile.ZipFile(OUT / "classes.jar", "w") as z:
        for f in sorted((OUT / "classes").rglob("*.class")):
            z.write(f, f.relative_to(OUT / "classes").as_posix())
    run([tools / f"d8{BAT}", "--release", "--min-api", MIN_SDK, "--lib", android_jar,
         "--output", OUT, OUT / "classes.jar"], env)

    # A fresh zip with the code added. Entries keep how aapt2 stored them: Android needs
    # resources.arsc uncompressed.
    with zipfile.ZipFile(OUT / "base.apk") as src, zipfile.ZipFile(OUT / "unaligned.apk", "w") as z:
        for info in src.infolist():
            z.writestr(info, src.read(info.filename), compress_type=info.compress_type)
        z.write(OUT / "classes.dex", "classes.dex", compress_type=zipfile.ZIP_DEFLATED)
    run([tools / f"zipalign{EXE}", "-f", "-p", "4", OUT / "unaligned.apk", OUT / "aligned.apk"])

    env = signing_key(jdk, env)
    APK.parent.mkdir(exist_ok=True)
    run([tools / f"apksigner{BAT}", "sign", "--ks", KEYSTORE, "--ks-key-alias", "couch",
         "--ks-pass", "env:COUCH_KEY_PASS", "--key-pass", "env:COUCH_KEY_PASS", "--out", APK, OUT / "aligned.apk"], env)
    run([tools / f"apksigner{BAT}", "verify", APK], env)
    APK.with_suffix(".apk.idsig").unlink(missing_ok=True)
    if SITE_APK.parent.is_dir():
        shutil.copyfile(APK, SITE_APK)
        print(f"Copied to {SITE_APK} for the website (public once pushed)")
    print(f"Done: {APK} ({APK.stat().st_size // 1024} KB)")


if __name__ == "__main__":
    main()
