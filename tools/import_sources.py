"""Import verified upstream files. The source index keeps the original path and hash."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil
import subprocess
from collections import Counter, defaultdict
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
UPSTREAM = {
    "lawnicons": ("LawnchairLauncher/lawnicons", "eca359be1f5e11c3293fff4bff7529493e5a50f7"),
    "frost": ("dkanada/frost", "bbfbe76f224feea565cb5b0f26a91e992ad8c77e"),
    "phosphor": ("phosphor-icons/core", "2b75f3ad12b420c9504ef05df8d2564a28f8500e"),
}
XML = {"lawnicons": "app/assets/appfilter.xml", "frost": "app/src/main/res/xml/appfilter.xml"}
COMPONENT = re.compile(r"ComponentInfo\{([a-zA-Z][\w]*(?:\.[\w]+)+)/([\w.$]+)\}")
SELECTION = json.loads((ROOT / "art/selection.json").read_text())

def checkout(folder, repo, commit):
    if not (folder / ".git").exists():
        folder.mkdir(parents=True, exist_ok=True)
        subprocess.run(["git", "init", "-q", str(folder)], check=True)
        subprocess.run(["git", "-C", str(folder), "fetch", "-q", "--depth=1", "https://github.com/" + repo, commit], check=True)
        subprocess.run(["git", "-C", str(folder), "checkout", "-q", "--detach", "FETCH_HEAD"], check=True)
    actual = subprocess.check_output(["git", "-C", str(folder), "rev-parse", "HEAD"], text=True).strip()
    if actual != commit:
        raise ValueError(f"{folder} must be at {commit}")

def read_filter(path):
    parser = ET.XMLParser(target=ET.TreeBuilder(insert_comments=True))
    label = ""
    for item in ET.parse(path, parser=parser).getroot():
        if item.tag is ET.Comment:
            label = (item.text or "").strip()
            continue
        if item.tag != "item":
            continue
        matched = COMPONENT.fullmatch(item.get("component", ""))
        if not matched:
            continue
        package, activity = matched.groups()
        activity = package + activity if activity.startswith(".") else activity
        if "." not in activity or activity.endswith("archive.ReactivateActivity"):
            continue
        name = " ".join((item.get("name") or label or item.get("drawable", "")).split())
        yield package + "/" + activity, item.get("drawable", ""), name

def export_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=1) + "\n")

def import_assets(base):
    (ROOT / "licenses").mkdir(exist_ok=True)
    for key, (repo, commit) in UPSTREAM.items():
        checkout(base / key, repo, commit)
        shutil.copyfile(base / key / "LICENSE", ROOT / "licenses" / (key + ".txt"))
    lawn = base / "lawnicons"
    excluded = {obj["file"] for obj in json.loads((lawn / "low-quality-icons.json").read_text())["icons"]}
    curated = set(SELECTION["sample"]) | set(SELECTION["fills"]) | set(sum(SELECTION["categories"].values(), []))
    curated.update("samsung_wallet samsung_sound_assistant samsung_theme_park samsung_smartthings samsung_galaxy_store google_home google_gemini google_messages samsung_internet".split())
    choices, mappings, labels = {}, {}, defaultdict(Counter)
    for project in ("lawnicons", "frost"):
        for component, slug, label in read_filter(base / project / XML[project]):
            if not re.fullmatch(r"[a-z0-9_]+", slug):
                continue
            if project == "lawnicons":
                key = slug
                group, rel = project, "svgs/" + slug + ".svg"
                if slug in SELECTION["fills"]:
                    group, rel = "phosphor", "assets/fill/" + SELECTION["fills"][slug] + "-fill.svg"
                elif slug + ".svg" in excluded and slug not in curated:
                    continue
            else:
                if component in mappings:
                    continue
                key = "frost_" + slug
                group, rel = project, "icons/" + slug + ".svg"
            if not (base / group / rel).is_file() or component in mappings:
                continue
            choices[key] = (group, rel)
            mappings[component] = (key, project)
            labels[key][label] += 1
    # Prefer individually reviewed solid Frost marks over outlined renditions.
    for slug, solid in {"google_chrome":"chrome","github":"github","firefox":"firefox","f_droid":"fdroid","clash_royale":"clashroyale"}.items():
        if slug in choices:
            choices[slug] = ("frost", "icons/" + solid + ".svg")
    catalog = {}
    for key, (project, rel) in sorted(choices.items()):
        source = base / project / rel
        target = Path("art/glyphs") / project / source.name
        destination = ROOT / target
        destination.parent.mkdir(exist_ok=True, parents=True)
        shutil.copyfile(source, destination)
        label = labels[key].most_common(1)[0][0]
        if key.startswith("generic_"):
            label = key.removeprefix("generic_").replace("_", " ").title()
        label = {"google_chrome":"Chrome","samsung_internet":"Samsung Internet","themed_icon_calendar_31":"Calendar","generic_calculator_minus_multi_plus_equal":"Calculator","generic_dialer":"Phone","generic_files":"Files","google_play_store":"Play Store"}.get(key,label)
        catalog[key] = dict(label=label, path=target.as_posix(), upstream=project, original=rel,
                            sha256=hashlib.sha256(source.read_bytes()).hexdigest())
    # Optional reviewed project additions and precomposed clear PNG/SVGs.
    for key, entry in json.loads((ROOT / "art/additions.json").read_text()).items():
        path = ROOT / entry["path"]
        if not entry.get("license") or not entry.get("evidence"):
            raise ValueError("Missing permission or component evidence for " + key)
        catalog[key] = {k:v for k,v in entry.items() if k != "components"}
        catalog[key]["sha256"] = hashlib.sha256(path.read_bytes()).hexdigest()
        for component in entry["components"]:
            if not COMPONENT.fullmatch("ComponentInfo{" + component + "}"):
                raise ValueError(component)
            mappings[component] = (key, entry["evidence"])
    # Some launchers select the first mapped activity for a package.
    # Preserve the verified ChatGPT activity keys but use a consistent glyph.
    for component in list(mappings):
        if component.startswith("com.openai.chatgpt/"):
            mappings[component] = ("chatgpt", "lawnicons pinned activity; LiquidIcons 1.1 package-consistent artwork")
    mappings["app.valenced/com.discord.main.Main"] = ("discord", "Previously verified Valenced client activity; Discord client artwork")
    # Exact launcher components verified by Android's MAIN/LAUNCHER query.
    # This file contains only public app identifiers and artwork slugs, not a device inventory.
    for component, key in json.loads((ROOT / "art/verified_components.json").read_text()).items():
        if not COMPONENT.fullmatch("ComponentInfo{" + component + "}"):
            raise ValueError("Invalid verified component: " + component)
        if key not in catalog:
            raise ValueError("Missing verified glyph: " + key)
        mappings[component] = (key, "Verified MAIN/LAUNCHER component from compatibility report")
    for component, (key, _) in mappings.items():
        if key not in catalog:
            raise ValueError(f"Unresolved mapping: {component} -> {key}")
    export_json(ROOT / "data/glyphs.json", catalog)
    export_json(ROOT / "data/components.json", dict(sorted(mappings.items())))
    export_json(ROOT / "data/upstream.json", UPSTREAM)

if __name__ == "__main__":
    cli = argparse.ArgumentParser()
    cli.add_argument("--upstream", type=Path, default=ROOT / ".cache/upstream")
    import_assets(cli.parse_args().upstream.resolve())
