"""Sign in the runner temp directory and check the package, version and certificate."""
import base64
import hashlib
import json
import os
from pathlib import Path
import re
import secrets
import subprocess
import tempfile

root=Path(__file__).resolve().parents[1]
bt=Path(os.environ["ANDROID_HOME"])/"build-tools/36.0.0"
unsigned=root/"app/build/outputs/apk/release/app-release-unsigned.apk"
dist=root/"dist"
dist.mkdir(exist_ok=True)
badge=subprocess.check_output([bt/"aapt","dump","badging",unsigned],text=True)
version=re.search(r"^package: name='io.github.vadinyt.liquidicons' versionCode='(\d+)' versionName='([0-9]+\.[0-9]+\.[0-9]+)'",badge)
if not version or "launchable-activity: name='io.github.vadinyt.liquidicons.MainActivity'" not in badge:
    raise SystemExit("Incorrect application, launcher activity or version")
if re.search(r"^uses-permission",badge,re.M):
    raise SystemExit("Unexpected permission in merged APK")
name="LiquidIcons-"+version.group(2)+".apk"
with tempfile.TemporaryDirectory() as tmp:
    key=Path(tmp)/"sign.p12"
    env=dict(os.environ)
    config=env.pop("LIQUIDICONS_RELEASE","")
    release=env.get("PUBLISH_RELEASE")=="true"
    if release:
        data=json.loads(config)
        key.write_bytes(base64.b64decode(data["store"],validate=True))
        env["SIGN_PASSWORD"]=data["password"]
    else:
        env["SIGN_PASSWORD"]=secrets.token_urlsafe(28)
        subprocess.run(["keytool","-genkeypair","-noprompt","-keystore",key,"-alias","liquidicons","-keyalg","RSA","-validity","30","-dname","CN=LiquidIcons CI","-storetype","PKCS12","-storepass:env","SIGN_PASSWORD"],env=env,check=True)
    subprocess.run([bt/"zipalign","-c","-p","4",unsigned],check=True)
    subprocess.run([bt/"apksigner","sign","--ks",key,"--ks-key-alias","liquidicons","--ks-pass","env:SIGN_PASSWORD","--out",dist/name,unsigned],env=env,check=True)
    verification=subprocess.check_output([bt/"apksigner","verify","--verbose","--print-certs",dist/name],text=True)
    cert=re.search(r"Signer #1 certificate SHA-256 digest: (\w+)",verification).group(1).lower()
    if release and cert != (root/"licenses/release-certificate.sha256").read_text().strip():
        raise SystemExit("Unexpected release signing certificate")
    (dist/"signature.txt").write_text(verification)
    (dist/"SHA256SUMS").write_text(hashlib.file_digest((dist/name).open("rb"),"sha256").hexdigest()+"  "+name+"\n")
    counts=json.loads((root/"app/src/main/assets/counts.json").read_text())
    (dist/"release.json").write_text(json.dumps(dict(package="io.github.vadinyt.liquidicons",version=version.group(2),versionCode=int(version.group(1)),bytes=(dist/name).stat().st_size,certificate_sha256=cert,**counts),indent=2)+"\n")
    print((dist/"release.json").read_text())
