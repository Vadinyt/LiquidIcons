"""Encode neutral glass in an indexed PNG. Distances are measured over black and white."""
from functools import lru_cache
import json
from pathlib import Path
import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
def train(files, destination):
    samples = []
    for path in files:
        la = np.asarray(Image.open(path).convert("LA"), dtype=np.int32)
        a = la[:,:,1]
        black = (la[:,:,0]*a+127)//255
        samples.append(np.stack((black,black+255-a,black),axis=-1).astype("uint8"))
    grid = Image.fromarray(np.concatenate(samples,axis=0))
    p = grid.quantize(colors=92, method=Image.Quantize.MEDIANCUT).getpalette()
    colors={(0,0),(255,255),(0,255)}
    colors.update((level, alpha) for alpha in range(10,256,12) for level in (0,64,128,192,255))
    for b,w,_ in zip(p[::3],p[1::3],p[2::3]):
        alpha=255-max(0,w-b)
        if alpha: colors.add((min(255,round(b*255/alpha)),alpha))
    destination.write_text(json.dumps(sorted(colors,key=lambda t:(t[1],t[0])))+"\n")

@lru_cache(maxsize=1)
def params():
    colors=json.loads((ROOT/"art/palette.json").read_text())
    levels,alpha=np.mgrid[0:256,0:256].astype(np.int32)
    b=(levels*alpha+127)//255
    w=b+255-alpha
    best=np.full((256,256),2*256**2,dtype=np.int32)
    indices=np.zeros((256,256),dtype=np.uint8)
    for i,(l,a) in enumerate(colors):
        cb=(l*a+127)//255
        cost=(b-cb)**2+(w-(cb+255-a))**2
        update=cost<best
        indices[update]=i
        best[update]=cost[update]
    return indices,[v for l,a in colors for v in (l,l,l)],bytes(a for l,a in colors)

def indexed(image):
    table,palette,alpha=params()
    la=np.asarray(image.convert("LA"))
    values=table[la[:,:,0],la[:,:,1]]
    out=Image.frombytes("P",image.size,values.tobytes())
    out.putpalette(palette)
    out.info["transparency"]=alpha
    return out
