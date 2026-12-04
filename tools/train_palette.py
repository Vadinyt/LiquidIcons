"""Extend the pinned v1.2.0 palette by greedily reducing sample compositing error."""
import argparse,json
from pathlib import Path
import numpy as np
import generate as g
import encoding as e
def main():
    p=argparse.ArgumentParser();p.add_argument("baseline_palette",type=Path);args=p.parse_args()
    colors=list(map(tuple,json.loads(args.baseline_palette.read_text())))
    rows=json.loads((g.ROOT/"data/glyphs.json").read_text())
    freq=np.zeros((256,256),dtype=np.int64)
    for slug in g.SELECTION["sample"]+g.SELECTION.get("feedback",[]):
        a=np.asarray(g.compose(rows[slug],144).convert("LA"));np.add.at(freq,(a[:,:,0],a[:,:,1]),1)
    l,a=np.mgrid[0:256,0:256];b=(l*a+127)//255;w=b+255-a
    cost=np.full((256,256),2*256**2,dtype=np.int64)
    for level,alpha in colors:
        cb=(level*alpha+127)//255;cw=cb+255-alpha
        cost=np.minimum(cost,(b-cb)**2+(w-cw)**2)
    for _ in range(256-len(colors)):
        i,j=np.unravel_index(np.argmax(freq*cost),cost.shape)
        if freq[i,j]*cost[i,j]==0: break
        colors.append((int(i),int(j)));cost=np.minimum(cost,(b-b[i,j])**2+(w-w[i,j])**2)
    (g.ROOT/"art/palette.json").write_text(json.dumps(sorted(colors,key=lambda t:(t[1],t[0])))+"\n")
if __name__=="__main__":main()
