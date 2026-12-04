"""Render the production bitmaps, launcher indexes and previews from the same artwork."""
import argparse
from collections import defaultdict
from concurrent.futures import ProcessPoolExecutor
from functools import lru_cache
import hashlib
from io import BytesIO
import json
from pathlib import Path
import xml.etree.ElementTree as ET

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont, ImageOps
import resvg_py
from encoding import indexed

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / "app/src/main"
OUT = MAIN / "res/drawable-nodpi"
SELECTION = json.loads((ROOT / "art/selection.json").read_text())
SIZE = 144
MASTER = 512
RESAMPLE = Image.Resampling.LANCZOS

def sha(data):
    return hashlib.sha256(data).hexdigest()

def read_svg(path, size):
    png = resvg_py.svg_to_bytes(svg_path=str(path), width=size, height=size, skip_system_fonts=True)
    return Image.open(BytesIO(png)).convert("RGBA")

@lru_cache(maxsize=3)
def glass(size):
    return read_svg(ROOT / "art/liquid-clear.svg", MASTER).resize((size, size), RESAMPLE)

def glyph_placement(entry, size):
    path = ROOT / entry["path"]
    mask_type = "alpha"
    mark = read_svg(path, 512)
    alpha = mark.getchannel("A")
    if entry.get("upstream") == "frost":
        # White forms with black cutouts in some original Frost files.
        white = ImageChops.multiply(alpha, ImageOps.grayscale(mark))
        if white.getextrema()[1] > 170:
            alpha = white
            mask_type = "luminance"
    bounds = alpha.point(lambda a: 255 if a >= 12 else 0).getbbox()
    if not bounds:
        raise ValueError("empty mark")
    alpha = alpha.crop(bounds)
    density = np.asarray(alpha).mean() / 255
    if density > .974:
        raise ValueError("solid rectangular mark")
    # Estimate stroke width by the area-to-perimeter ratio at a fixed
    # analysis resolution. Bounded scaling preserves original cutouts.
    binary = np.pad(np.asarray(alpha) >= 128, 1)
    perimeter = (np.count_nonzero(binary[1:] != binary[:-1]) +
                 np.count_nonzero(binary[:,1:] != binary[:,:-1]))
    relative_stroke = 2 * np.count_nonzero(binary) / max(1, perimeter) / max(alpha.size)
    aspect = min(alpha.size) / max(alpha.size)
    extent = .582 * (max(density, .12) / .42) ** (-.16)
    if relative_stroke < .035 and density < .48:
        extent *= 1.035
    if aspect < .55:
        extent *= 1.045
    extent = float(np.clip(extent, .535, .64))
    scale = size * extent / max(alpha.size)
    alpha = alpha.resize((max(1, round(alpha.width * scale)), max(1, round(alpha.height * scale))), RESAMPLE)
    peak = alpha.getextrema()[1]
    if peak < 64: raise ValueError("undersized low-contrast mark")
    if peak < 255: alpha = alpha.point(lambda a: min(255,round(a*255/peak)))
    weights = np.asarray(alpha, dtype=float)
    cx = float(np.average(np.arange(alpha.width), weights=weights.sum(axis=0)))
    cy = float(np.average(np.arange(alpha.height), weights=weights.sum(axis=1)))
    dx = np.clip((alpha.width / 2 - .5 - cx) * .33, -size*.018, size*.018)
    dy = np.clip((alpha.height / 2 - .5 - cy) * .33, -size*.018, size*.018)
    pos = (round((size-alpha.width)/2 + dx), round((size-alpha.height)/2 + dy))
    return alpha, pos, bounds, mask_type

def compose(entry, size):
    path = ROOT / entry["path"]
    if entry.get("kind") == "glass":
        image = read_svg(path, size) if path.suffix == ".svg" else Image.open(path).convert("RGBA")
        return image.resize((size, size), RESAMPLE)
    alpha, pos, _, _ = glyph_placement(entry, size)
    plate = glass(size).copy()
    mask = Image.new("L", plate.size)
    mask.paste(alpha, pos)
    shadow = Image.new("RGBA", plate.size)
    shifted = ImageChops.offset(mask, 0, max(1, round(size*.006))).filter(ImageFilter.GaussianBlur(size*.008))
    shadow.putalpha(shifted.point(lambda a: round(a*.36)))
    plate.alpha_composite(shadow)
    ink = Image.new("RGBA", plate.size, (255,255,255,255))
    ink.putalpha(mask)
    plate.alpha_composite(ink)
    return plate

def render(job):
    slug, entry, folder, version = job
    target = folder / ("li_" + slug + ".png")
    stamp = ROOT / ".cache/render" / slug
    fingerprint = version + entry["sha256"] + str(entry.get("kind"))
    if stamp.is_file() and target.is_file() and stamp.read_text() == fingerprint:
        return slug, sha(target.read_bytes()), ""
    try:
        # Use the shared neutral palette with per-entry alpha.
        image = indexed(compose(entry, SIZE))
    except ValueError as exception:
        return slug, "", str(exception)
    image.save(target, compress_level=9)
    if folder == OUT:
        stamp.write_text(fingerprint)
    return slug, sha(target.read_bytes()), ""

def category(slug):
    for label, slugs in SELECTION["categories"].items():
        if slug in slugs:
            return label
    if slug.startswith("samsung_"): return "Samsung"
    if slug.startswith("google_") or slug in ("google","gmail","youtube","gboard"): return "Google"
    if slug.startswith("generic_"): return "System"
    return "Apps"

def xml_bytes(root):
    ET.indent(root, space="  ")
    return ET.tostring(root, encoding="utf-8", xml_declaration=True) + b"\n"

def output_indexes(rows, aliases, components, skipped):
    assets = MAIN / "assets"
    xml_dir = MAIN / "res/xml"
    for folder in (assets, xml_dir, MAIN / "res/values"):
        folder.mkdir(parents=True, exist_ok=True)
    appfilter = ET.Element("resources")
    apps, count = set(), 0
    for component, (slug, _) in sorted(components.items()):
        if slug not in aliases: continue
        ET.SubElement(appfilter,"item",component="ComponentInfo{"+component+"}",drawable="li_"+aliases[slug])
        apps.add(component.split("/")[0])
        count += 1
    picker = ET.Element("resources")
    values = ET.Element("resources")
    array = ET.SubElement(values, "string-array", name="icon_pack", translatable="false")
    catalog = []
    for slug in sorted(set(aliases.values()), key=lambda s:(category(s),rows[s]["label"].casefold(),s)):
        group = category(slug)
        if not catalog or catalog[-1][2] != group:
            ET.SubElement(picker,"category",title=group)
        name = "li_" + slug
        ET.SubElement(picker, "item", drawable=name)
        ET.SubElement(array,"item").text = name
        catalog.append([name, rows[slug]["label"], group])
    for filename, root in (("appfilter.xml",appfilter),("drawable.xml",picker)):
        content = xml_bytes(root)
        for folder in (assets,xml_dir):
            (folder/filename).write_bytes(content)
    (MAIN/"res/values/icon_pack.xml").write_bytes(xml_bytes(values))
    (assets/"catalog.json").write_text(json.dumps(catalog,ensure_ascii=False,separators=(",",":"))+"\n")
    stats = dict(unique_icons=len(catalog), packages=len(apps), components=count)
    (assets/"counts.json").write_text(json.dumps(stats,indent=2)+"\n")
    (ROOT/"data/render-report.json").write_text(json.dumps(dict(skipped=skipped,aliases={k:v for k,v in aliases.items() if k != v}),indent=1)+"\n")
    return stats

def previews(folder, rows, aliases):
    preview = ROOT/"docs/previews"
    preview.mkdir(parents=True, exist_ok=True)
    width, height = 1008, 448
    yy,xx=np.mgrid[0:height,0:width]
    wave = .5 + .5*np.sin(xx/245 + 1.8*np.sin(yy/142 + xx/350))
    colors=np.stack((28+58*wave,56+34*np.cos(xx/400+yy/160),115+61*wave),axis=-1).clip(0,255).astype("uint8")
    photo=ImageOps.fit(Image.open(ROOT/"art/rocket.jpg").convert("RGB"),(width,height))
    scenes={"color":Image.fromarray(colors),"dark":Image.new("RGB",(width,height),"#13161d"),"bright":Image.new("RGB",(width,height),"#e5e2d9"),"photo":photo,"blurred":photo.filter(ImageFilter.GaussianBlur(24))}
    font = ImageFont.load_default(size=13)
    for mood, background in scenes.items():
        canvas=background.convert("RGBA")
        draw=ImageDraw.Draw(canvas)
        for i,slug in enumerate(SELECTION["sample"]):
            x=(i%8)*126+63
            y=(i//8)*110+7
            icon=Image.open(folder/("li_"+aliases[slug]+".png")).convert("RGBA").resize((74,74),RESAMPLE)
            canvas.alpha_composite(icon,(x-37,y))
            name={"generic_dialer":"Phone","generic_calculator_minus_multi_plus_equal":"Calculator","generic_files":"My Files","generic_gallery":"Gallery"}.get(slug, rows[slug]["label"])
            if len(name)>19: name=name[:18]+"…"
            draw.text((x,y+81),name,anchor="mt",font=font,fill="#27272a" if mood=="bright" else "white",stroke_width=0 if mood=="bright" else 1,stroke_fill="#45434c")
        canvas.convert("RGB").save(preview/(mood+".png"),optimize=True)
    feedback=SELECTION.get("feedback",[])
    if feedback:
        canvas=scenes["color"].convert("RGBA")
        draw=ImageDraw.Draw(canvas)
        for i,slug in enumerate(feedback):
            x=(i%8)*126+63
            y=(i//8)*110+7
            icon=Image.open(folder/("li_"+aliases[slug]+".png")).convert("RGBA").resize((74,74),RESAMPLE)
            canvas.alpha_composite(icon,(x-37,y))
            name=rows[slug]["label"]
            draw.text((x,y+81),name if len(name)<=19 else name[:18]+"…",anchor="mt",font=font,fill="white",stroke_width=1,stroke_fill="#45434c")
        canvas.convert("RGB").save(preview/"device-feedback.png",optimize=True)

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("--sample", action="store_true")
    parser.add_argument("--workers", type=int, default=4)
    parser.add_argument("--master",help="Render a named source to a 512px editable master composition")
    args=parser.parse_args()
    rows=json.loads((ROOT/"data/glyphs.json").read_text())
    if args.master:
        export=ROOT/".cache/masters"
        export.mkdir(exist_ok=True,parents=True)
        from master import editable_svg
        editable_svg(rows[args.master], export/(args.master+".svg"), glyph_placement)
        compose(rows[args.master],MASTER).save(export/(args.master+".png"))
        return
    folder=ROOT/".cache/sample" if args.sample else OUT
    folder.mkdir(exist_ok=True,parents=True)
    (ROOT/".cache/render").mkdir(exist_ok=True,parents=True)
    version=sha(Path(__file__).read_bytes()+(ROOT/"art/liquid-clear.svg").read_bytes()+(ROOT/"art/palette.json").read_bytes()+(ROOT/"tools/encoding.py").read_bytes())
    preferred=set(SELECTION["sample"]) | set(SELECTION["fills"])
    selection=list(dict.fromkeys(SELECTION["sample"]+SELECTION.get("feedback",[]))) if args.sample else sorted(rows,key=lambda s:(s not in preferred,s.startswith("frost_"),s))
    jobs=[(s,rows[s],folder,version) for s in selection]
    aliases, hashes, skipped = {}, {}, {}
    with ProcessPoolExecutor(args.workers) as pool:
        for slug,digest,reason in pool.map(render,jobs,chunksize=20):
            if reason:
                skipped[slug]=reason
                continue
            aliases[slug]=hashes.setdefault(digest,slug)
    previews(folder,rows,aliases)
    if args.sample:
        print(f"Rendered {len(hashes)} distinct sample icons")
        return
    keep={"li_"+s+".png" for s in hashes.values()}
    for path in OUT.glob("li_*.png"):
        if path.name not in keep: path.unlink()
    glass(SIZE).save(OUT/"glass_plate.png")
    print(output_indexes(rows,aliases,json.loads((ROOT/"data/components.json").read_text()),skipped))

if __name__ == "__main__":
    main()
