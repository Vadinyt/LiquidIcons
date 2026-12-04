"""Audit distributed pixels; optionally compare against a checkout of the baseline.
Metrics use high-alpha white central pixels as a glyph proxy, not source masks.
"""
import argparse, json, hashlib
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageOps, ImageFilter
import generate as g
R=g.ROOT
def image(p): return Image.open(p).convert("RGBA")
def measure(p):
    a=np.asarray(image(p)); yy,xx=np.mgrid[:144,:144]
    m=(a[:,:,3]>=128)&(a[:,:,0]>=230)&(xx>=20)&(xx<124)&(yy>=20)&(yy<124)
    y,x=np.where(m); flags=[]
    if not len(x): return {"flags":["empty_glyph_proxy"]}
    h,w=int(y.max()-y.min()+1),int(x.max()-x.min()+1)
    perimeter=np.count_nonzero(m[1:]!=m[:-1])+np.count_nonzero(m[:,1:]!=m[:,:-1])
    density=len(x)/(w*h); offset=float(np.hypot(x.mean()-71.5,y.mean()-71.5))
    stroke=2*len(x)/max(1,perimeter)
    if max(h,w)<55: flags.append("small")
    if min(h,w)<12: flags.append("narrow")
    if stroke<1.6: flags.append("thin")
    if density>.9: flags.append("dense")
    if offset>10: flags.append("off_center")
    if x.min()==20 or x.max()==123 or y.min()==20 or y.max()==123: flags.append("possible_clipping")
    if any(a[j,i,3] for j,i in [(0,0),(0,143),(143,0),(143,143)]): flags.append("corner_alpha")
    return dict(bbox=[int(x.min()),int(y.min()),w,h],ink_pixels=len(x),density=round(density,4),centroid=[round(float(x.mean()),3),round(float(y.mean()),3)],offset=round(offset,3),stroke_proxy_px=round(stroke,3),flags=flags)
def plate(p):
    a=np.asarray(image(p)); c=a[35:109,35:109,3]
    return dict(center_mean=float(c.mean()),center_median=float(np.median(c)),center_max=int(c.max()),left_alpha=a[72,:16,3].tolist(),left_luminance=a[72,:16,0].tolist(),right_alpha=a[72,-16:,3].tolist())
def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("--baseline",type=Path,help="Directory containing baseline PNGs")
    parser.add_argument("--baseline-aliases",type=Path)
    parser.add_argument("--contact-sheets",type=Path,help="Optional full-catalog paginated static previews")
    args=parser.parse_args()
    files=sorted(g.OUT.glob("li_*.png"))
    metrics={p.stem:measure(p) for p in files}
    counts={}
    for m in metrics.values():
        for flag in m["flags"]: counts[flag]=counts.get(flag,0)+1
    stats={}
    for key in ["density","offset","stroke_proxy_px","ink_pixels"]:
        v=[m[key] for m in metrics.values() if key in m]
        stats[key]=dict(zip(["p05","median","p95"],[round(float(x),4) for x in np.percentile(v,[5,50,95])]))
    report={"method":"144px distributed PNGs; central white >=230 and alpha >=128 proxy; flags are review candidates, not confirmed defects","automatically_inspected":len(files),"flags":counts,"distributions":stats,"plate":plate(g.OUT/"glass_plate.png"),"icons":metrics}
    if args.baseline:
        report["baseline_plate"]=plate(args.baseline/"glass_plate.png")
        before=[measure(p) for p in sorted(args.baseline.glob("li_*.png"))]
        report["baseline_distributions"]={key:dict(zip(["p05","median","p95"],[round(float(x),4) for x in np.percentile([m[key] for m in before if key in m],[5,50,95])])) for key in stats}
        old_alias=json.loads(args.baseline_aliases.read_text())["aliases"] if args.baseline_aliases else {}
        aliases=json.loads((R/"data/render-report.json").read_text())["aliases"]
        rows=json.loads((R/"data/glyphs.json").read_text())
        groups={"sample":g.SELECTION["sample"],"verified":list(dict.fromkeys(json.loads((R/"art/verified_components.json").read_text()).values())),"custom":[k for k,v in rows.items() if v["path"].startswith("art/curated/original/")],
                "samsung":[k for k in g.SELECTION["sample"] if g.category(k)=="Samsung"],
                "google":[k for k in g.SELECTION["sample"] if g.category(k)=="Google"],
                "third-party":[k for k in g.SELECTION["sample"] if g.category(k)=="Apps"],
                "outliers":[k[3:] for k,v in sorted(metrics.items(),key=lambda kv:kv[1].get("offset",0),reverse=True)[:24]],
                "thin":[k[3:] for k,v in sorted(metrics.items(),key=lambda kv:kv[1].get("stroke_proxy_px",0))[:24]],
                "dense":[k[3:] for k,v in sorted(metrics.items(),key=lambda kv:kv[1].get("density",0),reverse=True)[:24]]}
        backgrounds={"dark":Image.new("RGB",(640,96),"#17191f"),"bright":Image.new("RGB",(640,96),"#eeeae1")}
        yy,xx=np.mgrid[:96,:640]
        backgrounds["gradient"]=Image.fromarray(np.stack([80+70*np.sin(xx/100),100+80*np.cos(xx/140+yy/22),130+90*np.sin(xx/90+yy/40)],axis=-1).clip(0,255).astype("uint8"))
        backgrounds["photo"]=ImageOps.fit(Image.open(R/"art/rocket.jpg").convert("RGB"),(640,96))
        backgrounds["blurred"]=backgrounds["photo"].filter(ImageFilter.GaussianBlur(12))
        backgrounds["contrast"]=Image.fromarray(np.repeat(np.where((xx//18+yy//18)%2==0,25,220).astype("uint8")[:,:,None],3,axis=2))
        dest=R/"docs/previews/comparison";dest.mkdir(parents=True,exist_ok=True)
        for group,slugs in groups.items():
            for bgname,bg in backgrounds.items():
                if group not in ("sample","verified","custom") and bgname not in ("dark","bright"): continue
                c=Image.new("RGBA",(640,32+114*len(slugs)),"#24262b"); d=ImageDraw.Draw(c)
                d.text((8,7),"Static PNG comparison | v1.2.0 left / candidate right | 32 48 64 72 96",fill="white")
                for i,s in enumerate(slugs):
                    old=args.baseline/("li_"+old_alias.get(s,s)+".png"); new=g.OUT/("li_"+aliases.get(s,s)+".png")
                    if not old.exists() or not new.exists(): continue
                    y=32+114*i;c.paste(bg,(0,y+18));d.text((4,y+2),s,fill="white",stroke_width=1,stroke_fill="black")
                    # Pair 32, 48, 64, 72, 96; each pair shares the same scene.
                    x=6
                    for sz in (32,48,64,72,96):
                        for p in (old,new):
                            c.alpha_composite(image(p).resize((sz,sz),g.RESAMPLE),(x,y+18+max(0,(96-sz)//2)))
                            x+=sz
                c.convert("RGB").save(dest/(group+"-"+bgname+".png"),optimize=True)
        c=Image.new("RGBA",(720,360),"#55585e")
        for i,p in enumerate([args.baseline/"glass_plate.png",g.OUT/"glass_plate.png"]):
            c.alpha_composite(image(p).resize((360,360),Image.Resampling.NEAREST),(360*i,0))
        c.convert("RGB").save(dest/"border-zoom.png")
    if args.contact_sheets:
        args.contact_sheets.mkdir(parents=True,exist_ok=True)
        for start in range(0,len(files),100):
            c=Image.new("RGBA",(1000,900),"#262934"); d=ImageDraw.Draw(c)
            for i,p in enumerate(files[start:start+100]):
                x=(i%10)*100;y=(i//10)*90;c.alpha_composite(image(p).resize((64,64),g.RESAMPLE),(x+18,y))
                d.text((x+3,y+66),p.stem[3:17],fill="white")
            c.convert("RGB").save(args.contact_sheets/f"{start//100+1:03}.png",optimize=True)
    (R/"data/visual-audit.json").write_text(json.dumps(report,separators=(",",":"))+"\n")
    print(json.dumps({k:v for k,v in report.items() if k!="icons"},indent=2))
if __name__=="__main__": main()
