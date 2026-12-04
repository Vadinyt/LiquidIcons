"""Exercise the actual candidate APK through the emulator UI and Android document picker."""
import json
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

def adb(*args, binary=False):
    return subprocess.check_output(["adb",*args],text=not binary,timeout=45)

def screen():
    adb("shell","uiautomator","dump","/sdcard/liquidicons-window.xml")
    return ET.fromstring(adb("exec-out","cat","/sdcard/liquidicons-window.xml"))

def find(predicate, timeout=40):
    until=time.monotonic()+timeout
    labels=[]
    while time.monotonic()<until:
        try:
            nodes=list(screen().iter("node"))
            labels=[n.get("text") for n in nodes if n.get("text")]
            for node in nodes:
                if predicate(node): return node
        except (ET.ParseError,subprocess.CalledProcessError):
            pass
        time.sleep(.5)
    raise RuntimeError("View missing. Visible labels: "+str(labels))

def tap(node):
    x1,y1,x2,y2=map(int,re.findall(r"\d+",node.get("bounds")))
    adb("shell","input","tap",str((x1+x2)//2),str((y1+y2)//2))

def text(label):
    return find(lambda n:n.get("text","").casefold()==label.casefold())

pkg="io.github.vadinyt.liquidicons"
dist=Path("dist")
apk=next(dist.glob("*.apk"))
print(adb("install","-r",str(apk)))
adb("shell","wm","size","1080x2340")
adb("shell","wm","density","450")
adb("shell","input","keyevent","KEYCODE_WAKEUP")
adb("shell","wm","dismiss-keyguard")
adb("shell","am","start","-W","-n",pkg+"/.MainActivity")
text("Browse icons")
tap(text("Browse icons"))
tap(find(lambda n:n.get("class")=="android.widget.EditText"))
adb("shell","input","text","instagram")
adb("shell","input","keyevent","KEYCODE_BACK")
tap(find(lambda n:n.get("content-desc")=="Instagram" or n.get("text")=="Instagram"))
tap(text("Export PNG"))
tap(find(lambda n:n.get("resource-id")=="com.android.documentsui:id/action_menu_select" or
         n.get("text","").casefold()=="save"))
find(lambda n:n.get("class")=="android.widget.EditText" and n.get("package")==pkg)
export_path = adb("shell","find","/sdcard/Download","-iname","li_instagram*.png").strip().splitlines()
if not export_path or not adb("exec-out","cat",export_path[0],binary=True).startswith(bytes.fromhex("89504e470d0a1a0a")):
    raise RuntimeError("The Android document provider did not write the exported PNG")
tap(text("Apps"))
find(lambda n:"launchable activities covered" in n.get("text",""))
tap(text("Missing icons only"))
tap(text("Guide"))
text("1. Open Theme Park")
adb("shell","input","keyevent","KEYCODE_BACK")
text("About & licenses")
tap(text("About & licenses"))
tap(text("Open-source notices"))
text("Close")
tap(text("Close"))
adb("shell","input","keyevent","KEYCODE_BACK")
text("Browse icons")
evidence=Path("evidence"); evidence.mkdir(exist_ok=True)
(evidence/"home.png").write_bytes(adb("exec-out","screencap","-p",binary=True))
(evidence/"device.json").write_text(json.dumps(dict(sdk=adb("shell","getprop","ro.build.version.sdk").strip(),
    model=adb("shell","getprop","ro.product.model").strip(),apk=apk.name,tests=["install","launch","search","preview","document export","coverage","missing filter","guide","back","licenses"]),indent=2))
