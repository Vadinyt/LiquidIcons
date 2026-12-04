"""Exercise the actual candidate APK through the emulator UI and Android document picker."""
import io
import json
import zipfile
from fixture import install, install_apk
from pathlib import Path
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

def adb(*args, binary=False):
    return subprocess.check_output(["adb",*args],text=not binary,timeout=45)

def screen():
    path="/sdcard/liquidicons-window.xml"
    adb("shell","rm","-f",path)
    output=adb("shell","uiautomator","dump",path)
    if "dumped to:" not in output.lower():
        raise RuntimeError("UIAutomator produced no fresh hierarchy: "+output)
    return ET.fromstring(adb("exec-out","cat",path))

def find(predicate, timeout=90):
    until=time.monotonic()+timeout
    labels=[]
    while time.monotonic()<until:
        try:
            nodes=list(screen().iter("node"))
            labels=[n.get("text") for n in nodes if n.get("text")]
            for node in nodes:
                if predicate(node): return node
        except (ET.ParseError,subprocess.CalledProcessError,subprocess.TimeoutExpired,RuntimeError):
            pass
        time.sleep(2)
    raise RuntimeError("View missing. Visible labels: "+str(labels))

def tap(node):
    x1,y1,x2,y2=map(int,re.findall(r"\d+",node.get("bounds")))
    adb("shell","input","tap",str((x1+x2)//2),str((y1+y2)//2))

def text(label):
    return find(lambda n:n.get("text","").casefold()==label.casefold())

def save_document():
    tap(find(lambda n:n.get("resource-id")=="com.android.documentsui:id/action_menu_select" or
             n.get("text","").casefold()=="save"))

def exported(pattern):
    found=adb("shell","find","/sdcard/Download","-iname",pattern).strip().splitlines()
    if not found: raise RuntimeError("Missing document: "+pattern)
    return adb("exec-out","cat",found[0],binary=True)


def launch_candidate(package):
    component = package + "/.MainActivity"
    deadline = time.monotonic() + 120
    last = ""
    while time.monotonic() < deadline:
        try:
            resolve = subprocess.run(
                ["adb", "shell", "cmd", "package", "resolve-activity", "--brief", "-n", component],
                capture_output=True, text=True, timeout=20
            )
            if resolve.returncode == 0 and (component in resolve.stdout or (package + "/" + package + ".MainActivity") in resolve.stdout):
                start = subprocess.run(
                    ["adb", "shell", "am", "start", "-W", "-n", component],
                    capture_output=True, text=True, timeout=45
                )
                last = start.stdout + start.stderr
                print(last, flush=True)
                if start.returncode == 0 and "Error:" not in last and "Error type" not in last and "Exception" not in last:
                    return
            else:
                last = resolve.stdout + resolve.stderr
                print("Activity not ready:", last, flush=True)
        except subprocess.TimeoutExpired as exc:
            last = str(exc)
            print(last, flush=True)
        time.sleep(5)
    raise RuntimeError("Unable to start candidate: " + last)

def diagnostics(exc_type, exc_value, traceback):
    sys.__excepthook__(exc_type, exc_value, traceback)
    evidence = Path("evidence")
    evidence.mkdir(exist_ok=True)
    for name, args in (
        ("logcat.txt", ("logcat", "-d", "-t", "1500")),
        ("crash.txt", ("logcat", "-b", "crash", "-d")),
        ("activity.txt", ("shell", "dumpsys", "activity", "activities")),
        ("package.txt", ("shell", "dumpsys", "package", "io.github.vadinyt.liquidicons")),
        ("screen.png", ("exec-out", "screencap", "-p")),
    ):
        try:
            (evidence / name).write_bytes(adb(*args, binary=True))
        except Exception as error:
            print("Diagnostic failed:", name, error, flush=True)
    if (evidence / "crash.txt").exists():
        print((evidence / "crash.txt").read_text(errors="replace")[-12000:], flush=True)

sys.excepthook = diagnostics

pkg="io.github.vadinyt.liquidicons"
dist=Path("dist")
apk=next(dist.glob("*.apk"))
print(adb("shell","df","-h","/data"),flush=True)
install()
install_apk(apk)
adb("shell","wm","size","1080x2340")
adb("shell","wm","density","450")
adb("shell","input","keyevent","KEYCODE_WAKEUP")
adb("shell","wm","dismiss-keyguard")
launch_candidate(pkg)
tap(text("Browse icons"))
tap(find(lambda n:n.get("class")=="android.widget.EditText"))
adb("shell","input","text","instagram")
if "mInputShown=true" in adb("shell","dumpsys","input_method"):
    adb("shell","input","keyevent","KEYCODE_BACK")
tap(find(lambda n:n.get("content-desc")=="Instagram" or n.get("text")=="Instagram"))
tap(text("Export PNG"))
save_document()
find(lambda n:n.get("class")=="android.widget.EditText" and n.get("package")==pkg)
if not exported("li_instagram*.png").startswith(bytes.fromhex("89504e470d0a1a0a")):
    raise RuntimeError("Invalid exported PNG")
tap(text("Apps"))
find(lambda n:"launchable activities covered" in n.get("text",""))
tap(text("Missing icons only"))
tap(text("Aaa preview fixture"))
find(lambda n:"Liquid Clear preview from" in n.get("text",""))
tap(text("Export PNG"))
save_document()
text("Aaa preview fixture")
if not exported("io.github.vadinyt.iconpack.fixture*.png").startswith(bytes.fromhex("89504e470d0a1a0a")):
    raise RuntimeError("Invalid generated monochrome PNG")
tap(text("Aaa preview fixture"))
tap(text("Save request"))
save_document()
text("Aaa preview fixture")
with zipfile.ZipFile(io.BytesIO(exported("icon-request-io.github.vadinyt.iconpack.fixture*.zip"))) as archive:
    data=json.loads(archive.read("request.json"))
    assert data["package"]=="io.github.vadinyt.iconpack.fixture" and data["activity"]=="android.app.Activity"
    assert archive.read(data["preview"]).startswith(bytes.fromhex("89504e470d0a1a0a"))
tap(text("Guide"))
text("1. Open Theme Park")
adb("shell","input","keyevent","KEYCODE_BACK")
text("About & licenses")
tap(text("About & licenses"))
tap(text("Open-source notices"))
text("Close")
tap(text("Close"))
# Wait for the dialog window to disappear before sending Back to the activity.
find(lambda n:n.get("text")=="Open-source notices" and n.get("package")==pkg)
deadline=time.monotonic()+30
while time.monotonic()<deadline:
    try:
        if not any(n.get("text","").casefold()=="close" for n in screen().iter("node")):
            break
    except (RuntimeError,ET.ParseError,subprocess.CalledProcessError,subprocess.TimeoutExpired):
        pass
    time.sleep(1)
else:
    raise RuntimeError("License dialog did not dismiss")
adb("shell","input","keyevent","KEYCODE_BACK")
text("Browse icons")
evidence=Path("evidence"); evidence.mkdir(exist_ok=True)
(evidence/"home.png").write_bytes(adb("exec-out","screencap","-p",binary=True))
(evidence/"device.json").write_text(json.dumps(dict(sdk=adb("shell","getprop","ro.build.version.sdk").strip(),
    model=adb("shell","getprop","ro.product.model").strip(),apk=apk.name,tests=["install","launch","search","preview","document export","coverage","missing filter","native monochrome preview and PNG export","request ZIP and metadata","guide","back","licenses"]),indent=2))
