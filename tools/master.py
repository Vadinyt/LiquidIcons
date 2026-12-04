"""Assemble an editable, self-contained 512 px SVG with the same placement as the PNG."""
import base64
from pathlib import Path
import xml.etree.ElementTree as ET

SVG="http://www.w3.org/2000/svg"
ROOT=Path(__file__).resolve().parents[1]
def node(tag):
    return "{"+SVG+"}"+tag

def editable_svg(entry, destination, place):
    ET.register_namespace("",SVG)
    path=ROOT/entry["path"]
    if entry.get("kind")=="glass":
        if path.suffix==".svg":
            root=ET.parse(path).getroot()
            root.set("width","512"); root.set("height","512")
        else:
            root=ET.Element(node("svg"),width="512",height="512",viewBox="0 0 512 512")
            ET.SubElement(root,node("image"),width="512",height="512",href="data:image/png;base64,"+base64.b64encode(path.read_bytes()).decode())
    else:
        mask,pos,bounds,mask_type=place(entry,512)
        root=ET.parse(ROOT/"art/liquid-clear.svg").getroot()
        defs=root.find(node("defs"))
        original=ET.parse(path).getroot()
        if "viewBox" not in original.attrib:
            original.set("viewBox","0 0 "+original.get("width","512").removesuffix("px")+" "+original.get("height","512").removesuffix("px"))
        sx,sy=mask.width/(bounds[2]-bounds[0]),mask.height/(bounds[3]-bounds[1])
        original.set("width",str(512*sx));original.set("height",str(512*sy))
        original.set("x",str(pos[0]-bounds[0]*sx));original.set("y",str(pos[1]-bounds[1]*sy))
        clip=ET.SubElement(defs,node("mask"),id="white-mark",maskUnits="userSpaceOnUse",x="0",y="0",width="512",height="512",style="mask-type:"+mask_type)
        clip.append(original)
        if mask_type=="alpha":
            # Make alpha masks portable to SVG 1.1 tools that implement only luminance.
            whiten=ET.SubElement(defs,node("filter"),id="whiten-mark",x="-10%",y="-10%",width="120%",height="120%")
            ET.SubElement(whiten,node("feColorMatrix"),type="matrix",values="0 0 0 0 1  0 0 0 0 1  0 0 0 0 1  0 0 0 1 0")
            original.set("filter","url(#whiten-mark)")
        blur=ET.SubElement(defs,node("filter"),id="soft-depth",x="-10%",y="-10%",width="120%",height="120%")
        ET.SubElement(blur,node("feGaussianBlur"),stdDeviation="4.096")
        shade=ET.SubElement(root,node("g"),filter="url(#soft-depth)",opacity=".36",transform="translate(0 3)")
        ET.SubElement(shade,node("rect"),width="512",height="512",fill="black",mask="url(#white-mark)")
        ET.SubElement(root,node("rect"),width="512",height="512",fill="white",mask="url(#white-mark)")
    ET.ElementTree(root).write(destination,encoding="utf-8",xml_declaration=True)
