"""Build a test-only package with a real launchable activity and monochrome adaptive icon."""
import os
from pathlib import Path
import subprocess
import tempfile
import time

def install_apk(apk):
    """Wait for a responsive package manager; retry only transient transport failures."""
    deadline = time.monotonic() + 180
    consecutive = 0
    while time.monotonic() < deadline:
        try:
            result = subprocess.run(
                ["adb", "shell", "cmd", "package", "list", "packages", "android"],
                capture_output=True, text=True, timeout=15
            )
            if result.returncode == 0 and "package:android" in result.stdout.splitlines():
                consecutive += 1
                if consecutive >= 3:
                    break
            else:
                consecutive = 0
        except subprocess.TimeoutExpired:
            consecutive = 0
        time.sleep(3)
    else:
        raise RuntimeError("Package Manager never became responsive")
    for attempt in range(3):
        try:
            result = subprocess.run(
                ["adb", "install", "--no-streaming", "--no-incremental", "-r", str(apk)],
                capture_output=True, text=True, timeout=240
            )
            output = result.stdout + result.stderr
            print(output, flush=True)
            if result.returncode == 0 and "Success" in [line.strip() for line in output.splitlines()]:
                return
            transient = any(marker in output.lower() for marker in (
                "broken pipe", "device offline", "deadobject", "connection reset",
                "can't find service: package", "could not access the package manager",
                "failure calling service package"
            ))
            if not transient or attempt == 2:
                raise RuntimeError("APK installation failed: " + output)
        except subprocess.TimeoutExpired:
            if attempt == 2:
                raise
        time.sleep(10)


def install():
    sdk=Path(os.environ["ANDROID_HOME"])
    platforms=[p for p in (sdk/"platforms").iterdir() if (p/"android.jar").exists() and p.name.startswith("android-") and p.name[8:].replace(".","").isdigit() and int(p.name[8:].split(".")[0])>=33]
    platform=max(platforms,key=lambda p:tuple(map(int,p.name[8:].split("."))))
    bt=max((p for p in (sdk/"build-tools").iterdir() if (p/"apksigner").exists() and p.name.replace(".","").isdigit()), key=lambda p:tuple(map(int,p.name.split("."))))
    with tempfile.TemporaryDirectory() as temp:
        d=Path(temp)
        def run(*cmd):
            subprocess.run([str(x) for x in cmd],cwd=d,check=True)
        for folder in ("drawable","drawable-v33"):
            (d/"res"/folder).mkdir(parents=True)
        (d/"AndroidManifest.xml").write_text('''<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="io.github.vadinyt.iconpack.fixture">
          <uses-sdk android:minSdkVersion="33" android:targetSdkVersion="35"/>
          <application android:hasCode="false" android:label="Aaa preview fixture" android:icon="@drawable/testicon">
          <activity android:name="android.app.Activity" android:exported="true">
          <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
          </activity></application></manifest>''')
        vector='''<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108"><path android:fillColor="#ffffffff" android:pathData="M54,20 L82,74 L26,74 Z"/></vector>'''
        (d/"res/drawable/mark.xml").write_text(vector)
        (d/"res/drawable/testicon.xml").write_text(vector)
        (d/"res/drawable-v33/testicon.xml").write_text('''<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android"><background android:drawable="@android:color/black"/><foreground android:drawable="@drawable/mark"/><monochrome android:drawable="@drawable/mark"/></adaptive-icon>''')
        run(bt/"aapt2","compile","--dir","res","-o","res.zip")
        run(bt/"aapt2","link","-I",platform/"android.jar","--manifest","AndroidManifest.xml","-o","fixture.apk","res.zip")
        run("keytool","-genkeypair","-noprompt","-keystore","fixture.p12","-alias","fixture","-keyalg","RSA","-validity","1","-storepass","android","-dname","CN=Ephemeral CI Fixture")
        run(bt/"apksigner","sign","--ks","fixture.p12","--ks-pass","pass:android","fixture.apk")
        install_apk(d/"fixture.apk")
