"""Check source integrity, picker order, manifest visibility and installed-pack resources."""
import hashlib
import json
from pathlib import Path
import re
import xml.etree.ElementTree as ET
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT/"app/src/main"
ASSETS = MAIN/"assets"
RES = MAIN/"res"
def require(condition, message):
    if not condition: raise ValueError(message)

def validate():
    catalog=json.loads((ASSETS/"catalog.json").read_text())
    icons={row[0] for row in catalog}
    pngs={p.stem:p for p in (RES/"drawable-nodpi").glob("li_*.png")}
    require(icons==set(pngs) and len(icons)==len(catalog),"Catalog differs from bitmap set")
    digests=set()
    for name,p in pngs.items():
        with Image.open(p) as raw:
            require(raw.size==(144,144),name)
            tile=raw.convert("RGBA")
            require(all(tile.getpixel(pt)[3]==0 for pt in ((0,0),(0,143),(143,0),(143,143))),name+" corner alpha")
            require(all(tile.getpixel(pt)[3]<25 for pt in ((18,72),(125,72),(72,18),(72,125))),name+" clear face outside glyph bounds")
            require(tile.getchannel("A").getextrema()[1]>=245,name+" glyph")
            digest=hashlib.sha256(tile.tobytes()).digest()
            require(digest not in digests,name+" duplicate pixels")
            digests.add(digest)
    components={}
    source=json.loads((ROOT/"data/components.json").read_text())
    for item in ET.parse(ASSETS/"appfilter.xml").findall("item"):
        key=item.attrib["component"][14:-1]
        name=item.attrib["drawable"]
        require(key in source and key not in components and name in icons,key)
        components[key]=name
    verified=json.loads((ROOT/"art/verified_components.json").read_text())
    aliases=json.loads((ROOT/"data/render-report.json").read_text())["aliases"]
    for key, name in components.items():
        slug=source[key][0]
        require(name=="li_"+aliases.get(slug,slug),"Incorrect generated mapping: "+key)
    for key, slug in verified.items():
        require(components.get(key)=="li_"+aliases.get(slug,slug), "Verified component missing or incorrect: "+key)
    baseline=ROOT/"data/visual-baseline.json"
    if baseline.exists():
        previous=json.loads(baseline.read_text())
        additions=set(previous.get("approved_additions", []))
        require(additions <= set(components) and additions <= set(verified),"Missing approved additions")
        keys=sorted("ComponentInfo{"+key+"}" for key in components if key not in additions)
        require(hashlib.sha256("\n".join(keys).encode()).hexdigest()==previous["component_keys_sha256"],"v1.2.0 component key regression")
        require(len(verified)-len(additions)==previous["verified_count"],"Verified component count changed")
    counts=json.loads((ASSETS/"counts.json").read_text())
    require(counts==dict(unique_icons=len(icons),packages=len({c.split("/")[0] for c in components}),components=len(components)),"Counts")
    for f in ("appfilter.xml","drawable.xml"):
        require((ASSETS/f).read_bytes()==(RES/"xml"/f).read_bytes(),f)
    ordered=[row[0] for row in catalog]
    require([i.get("drawable") for i in ET.parse(ASSETS/"drawable.xml").findall("item")]==ordered,"Picker")
    require([i.text for i in ET.parse(RES/"values/icon_pack.xml").findall(".//item")]==ordered,"Array")
    for row in json.loads((ROOT/"data/glyphs.json").read_text()).values():
        require(hashlib.sha256((ROOT/row["path"]).read_bytes()).hexdigest()==row["sha256"],row["path"])
    for name in ("dark","bright","color","photo","blurred","device-feedback"):
        with Image.open(ROOT/"docs/previews"/(name+".png")) as sheet:
            require(sheet.size==(1008,448),name)
    if (MAIN/"AndroidManifest.xml").exists():
        root=ET.parse(MAIN/"AndroidManifest.xml")
        require(not root.findall("uses-permission") and not root.findall(".//service"),"Unexpected background service or permission")
    print(json.dumps(counts))

if __name__=="__main__":
    validate()
