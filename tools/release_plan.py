"""Release eligibility and public asset verification for the trusted main workflow."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[1]
SEMVER = re.compile(r"v?(\d+)\.(\d+)\.(\d+)")
def semver(tag):
    m = SEMVER.fullmatch(tag)
    return tuple(map(int, m.groups())) if m else None

def required_assets(version):
    return {f"LiquidIcons-{version}.apk", "SHA256SUMS", "signature.txt", "release.json"}

def complete(release, version):
    return (not release.get("draft") and not release.get("prerelease")
            and required_assets(version) <= {a["name"] for a in release.get("assets", [])
                                               if a.get("state") == "uploaded" and a.get("size", 0) > 0})

def decide(version, releases):
    target = semver(version)
    if target is None:
        raise ValueError("Invalid stable versionName")
    tag = "v" + version
    existing = [r for r in releases if r.get("tag_name") == tag]
    if existing:
        if len(existing) != 1 or not complete(existing[0], version):
            raise ValueError("Existing release is a draft, prerelease or incomplete; refusing to overwrite it")
        return False, None, "Version already published; no duplicate release"
    stable = [r for r in releases if not r.get("draft") and not r.get("prerelease")
              and semver(r.get("tag_name", "")) is not None]
    latest = max(stable, key=lambda r: semver(r["tag_name"]), default=None)
    if latest and target <= semver(latest["tag_name"]):
        raise ValueError("Version must be newer than the latest stable version")
    return True, latest, "New stable version"

def gh(*args):
    return subprocess.check_output(["gh", *args], text=True)

def output(publish, reason):
    print(reason)
    with open(os.environ["GITHUB_OUTPUT"], "a") as f:
        f.write("publish=" + str(publish).lower() + "\n")

def plan():
    head = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip()
    expected = os.environ.get("EXPECTED_SHA", "")
    if expected and head != expected:
        raise ValueError("Checkout does not match expected commit")
    if os.environ.get("REQUESTED", "false") != "true":
        output(False, "Validation only; permanent signing disabled")
        return
    if os.environ.get("CHECK_MAIN") == "true":
        remote = subprocess.check_output(["git", "ls-remote", "origin", "refs/heads/main"],
                                         cwd=ROOT, text=True).split()
        if not remote or remote[0] != head:
            output(False, "Main advanced; obsolete publication skipped")
            return
    gradle = (ROOT / "app/build.gradle.kts").read_text()
    version = re.search(r'versionName\s*=\s*"([0-9]+\.[0-9]+\.[0-9]+)"', gradle)
    code = re.search(r"versionCode\s*=\s*(\d+)", gradle)
    if not version or not code:
        raise ValueError("Could not read stable application version")
    version, code = version.group(1), int(code.group(1))
    repo = os.environ["GITHUB_REPOSITORY"]
    pages = json.loads(gh("api", "--paginate", "--slurp", f"repos/{repo}/releases?per_page=100"))
    releases = [item for page in pages for item in page]
    publish, latest, reason = decide(version, releases)
    if publish and latest:
        metadata = json.loads(gh("release", "download", latest["tag_name"], "--repo", repo,
                                 "--pattern", "release.json", "--output", "-"))
        if metadata["version"] != latest["tag_name"].removeprefix("v"):
            raise ValueError("Previous release metadata does not match its tag")
        if code <= int(metadata["versionCode"]):
            raise ValueError("versionCode must increase")
    if publish:
        refs = subprocess.check_output(["git", "ls-remote", "origin", f"refs/tags/v{version}",
                                         f"refs/tags/v{version}^{{}}"], cwd=ROOT, text=True).splitlines()
        if refs:
            resolved = refs[-1].split()[0]
            if resolved != head:
                raise ValueError("Existing tag points to another commit")
    output(publish, reason)

def verify(path, dist):
    release = json.loads(path.read_text())
    metadata = json.loads((dist / "release.json").read_text())
    version = metadata["version"]
    if release["tag_name"] != "v" + version or not complete(release, version):
        raise ValueError("Public release is incomplete or has an incorrect tag")
    assets = {a["name"]: a for a in release["assets"]}
    for name in sorted(required_assets(version)):
        file = dist / name
        asset = assets[name]
        if asset["size"] != file.stat().st_size:
            raise ValueError("Public release asset size mismatch: " + name)
        digest = asset.get("digest")
        if digest:
            with file.open("rb") as f:
                actual = hashlib.file_digest(f, "sha256").hexdigest()
            if digest != "sha256:" + actual:
                raise ValueError("Public release asset digest mismatch: " + name)
    print("All four public release assets verified")

def self_test():
    assert decide("2.0.0", [])[0]
    existing = {"tag_name": "v2.0.0", "draft": False, "prerelease": False,
                "assets": [{"name": n, "state": "uploaded", "size": 1}
                           for n in required_assets("2.0.0")]}
    assert not decide("2.0.0", [existing])[0]
    assert decide("2.0.1", [existing])[0]
    for version, releases in [("1.9.9", [existing]), ("2.0.0", [{**existing, "draft": True}]),
                              ("2.0.0", [{**existing, "assets": []}]), ("bad", [])]:
        try:
            decide(version, releases)
        except ValueError:
            pass
        else:
            raise AssertionError("Invalid release plan accepted")
    print("Release guard tests passed")

if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("--self-test", action="store_true")
    p.add_argument("--verify", type=Path)
    p.add_argument("--dist", type=Path, default=ROOT / "dist")
    a = p.parse_args()
    if a.self_test:
        self_test()
    elif a.verify:
        verify(a.verify, a.dist)
    else:
        plan()
