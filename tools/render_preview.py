import json, sys, math
from PIL import Image, ImageDraw
ROOT, OUT = sys.argv[1], sys.argv[2]
A = f"{ROOT}/src/main/resources/assets/train_couplings"
names = sys.argv[3:]
texcache = {}
def tex(ref):
    n = ref.split("block/")[-1]
    if n not in texcache: texcache[n] = Image.open(f"{A}/textures/block/{n}.png").convert("RGBA")
    return texcache[n]
SH = {"up":1.0,"north":0.8,"south":0.8,"east":0.6,"west":0.6,"down":0.5}
def project(p, yaw):
    x,y,z = p[0]-8,p[1]-8,p[2]-8
    c,s = math.cos(yaw), math.sin(yaw)
    x,z = x*c - z*s, x*s + z*c
    pitch = math.radians(28)
    y2 = y*math.cos(pitch) - z*math.sin(pitch)
    z2 = y*math.sin(pitch) + z*math.cos(pitch)
    return (x, y2, z2)
def faces_of(el, texs):
    (x1,y1,z1),(x2,y2,z2) = el["from"], el["to"]
    out=[]
    for f,info in el["faces"].items():
        t = tex(texs[info["texture"][1:]])
        # grid along two axes
        if f in ("north","south"):
            z = z1 if f=="north" else z2
            ax=[(x1,x2),(y1,y2)]; mk=lambda a,b:(a,b,z); uv=lambda a,b:((16-a) if f=="north" else a, 16-b)
        elif f in ("east","west"):
            x = x2 if f=="east" else x1
            ax=[(z1,z2),(y1,y2)]; mk=lambda a,b:(x,b,a); uv=lambda a,b:((16-a) if f=="east" else a, 16-b)
        else:
            y = y2 if f=="up" else y1
            ax=[(x1,x2),(z1,z2)]; mk=lambda a,b:(a,y,b); uv=lambda a,b:(a,b)
        (a1,a2),(b1,b2)=ax
        na=max(1,int(math.ceil((a2-a1)*2))); nb=max(1,int(math.ceil((b2-b1)*2)))
        for i in range(na):
            for j in range(nb):
                aa=a1+(a2-a1)*i/na; ab=a1+(a2-a1)*(i+1)/na
                ba=b1+(b2-b1)*j/nb; bb=b1+(b2-b1)*(j+1)/nb
                u,v=uv((aa+ab)/2,(ba+bb)/2)
                px=t.getpixel((min(15,max(0,int(u))),min(15,max(0,int(v)))))
                if px[3]<128: continue
                out.append(([mk(aa,ba),mk(ab,ba),mk(ab,bb),mk(aa,bb)], px, f))
    return out
def render(model_files, yaw):
    polys=[]
    for mf in model_files:
        m=json.load(open(f"{A}/models/block/{mf}.json"))
        texs={k:v for k,v in m["textures"].items()}
        for el in m["elements"]:
            polys+=faces_of(el,texs)
    S=14; W=320
    img=Image.new("RGB",(W,W),(205,215,225)); d=ImageDraw.Draw(img)
    pr=[]
    for pts,col,f in polys:
        pp=[project(p,yaw) for p in pts]
        # face normal check via 2D winding not needed: painter's
        depth=sum(p[2] for p in pp)/4
        pr.append((depth,pp,col,f))
    pr.sort(key=lambda r:-r[0])
    for depth,pp,col,f in pr:
        # shade by world face
        k=SH[f]
        c=tuple(int(col[i]*k) for i in range(3))
        d.polygon([(W/2+p[0]*S, W/2-p[1]*S) for p in pp], fill=c)
    return img
sheet=Image.new("RGB",(320*2,320*len(names)),(255,255,255))
for r,grp in enumerate(names):
    files=grp.split("+")
    for ci,yaw in enumerate([math.radians(-35), math.radians(-145)]):
        sheet.paste(render(files,yaw),(ci*320,r*320))
sheet.save(OUT)
