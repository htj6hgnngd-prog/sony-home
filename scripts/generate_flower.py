"""Build both UHD backgrounds from a licensed macro photograph without upscaling."""
from pathlib import Path
import numpy as np
from PIL import Image,ImageOps,ImageFilter
import urllib.request, hashlib, json
W,H=3840,2160
ROOT=Path("app/src/main")
out=ROOT/"res/drawable-nodpi"
out.mkdir(parents=True,exist_ok=True)
source=Path("assets/source/flower-macro.jpg")
URL="https://images.pexels.com/photos/35921328/pexels-photo-35921328.jpeg"
manifest=Path("assets/flower-source.json")
def digest(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def preview(theme):
    Image.open(out/f"flower_{theme}.webp").resize((960,540),Image.Resampling.LANCZOS).save(f"preview-{theme}.jpg",quality=95)
if manifest.exists():
    info=json.loads(manifest.read_text())
    if info.get("source_url")==URL and info.get("grade")=="macro-v2":
        for theme in ["day","night"]:
            for kind,size in [("flower",(W,H)),("glass",(960,540))]:
                p=out/f"{kind}_{theme}.webp"
                assert digest(p)==info["assets"][p.name]
                with Image.open(p) as image:assert image.size==size
            preview(theme)
        print("Verified committed UHD macro assets; offline build")
        raise SystemExit(0)
if not source.exists():
    source.parent.mkdir(parents=True,exist_ok=True)
    req=urllib.request.Request(URL,headers={"User-Agent":"Mozilla/5.0 FlowerGlass Android launcher asset builder"})
    with urllib.request.urlopen(req,timeout=60) as response:
        data=response.read(35_000_001)
    assert len(data)<=35_000_000
    source.write_bytes(data)
im=ImageOps.exif_transpose(Image.open(source)).convert("RGB")
original_size=list(im.size)
print("Photographic macro source:",im.size,digest(source))
assert im.width>=W and im.height>=H,"Refusing to upscale wallpaper"
# Crop to the center of the violet blossom, not to the full photograph.
# Maintain the original geometry; crop dimensions never fall below 3840x2160.
sample=np.asarray(im.resize((320,round(320*im.height/im.width)),Image.Resampling.LANCZOS),dtype=np.float32)/255
sr,sg,sb=sample[:,:,0],sample[:,:,1],sample[:,:,2]
weight=np.maximum(0,(sr+sb)/2-sg-.06)
ys,xs=np.indices(weight.shape)
if weight.sum()>.1:
    cx=float((xs*weight).sum()/weight.sum()/weight.shape[1])*im.width
    cy=float((ys*weight).sum()/weight.sum()/weight.shape[0])*im.height
else:cx,cy=im.width/2,im.height/2
cw=W;ch=H
left=int(np.clip(cx-cw/2,0,im.width-cw))
top=int(np.clip(cy-ch/2,0,im.height-ch))
crop=im.crop((left,top,left+cw,top+ch))
assert crop.size==(W,H)
x=np.asarray(crop,dtype=np.float32)/255
r,g,b=x[:,:,0],x[:,:,1],x[:,:,2]
lum=.2126*r+.7152*g+.0722*b
lo,hi=np.percentile(lum,[2,99])
tone=np.clip((lum-lo)/max(.18,hi-lo),0,1)
violet=np.clip(((r+b)/2-g)*4.0,0,1)
Y=np.linspace(-1,1,H,dtype=np.float32)[:,None]
X=np.linspace(-1,1,W,dtype=np.float32)[None,:]
vign=np.clip(1-.15*(X*X+Y*Y),.70,1)
for name in ["day","night"]:
    if name=="day":
        t=tone**.89
        shadow=np.array([.22,.13,.30],np.float32)
        highlight=np.array([.88,.75,.93],np.float32)
        colored=shadow+(highlight-shadow)*t[:,:,None]
        natural=np.clip(x*.78+colored*.22,0,1)
        neutral=(.40+.44*t)[:,:,None]*np.array([.97,.94,1.0],np.float32)
        mix=np.clip(.45+.55*violet,0,1)[:,:,None]
        result=natural*mix+neutral*(1-mix)
    else:
        t=tone**1.05
        shadow=np.array([.055,.025,.040],np.float32)
        highlight=np.array([.43,.17,.23],np.float32)
        colored=shadow+(highlight-shadow)*t[:,:,None]
        neutral=(.036+.12*t)[:,:,None]*np.array([1.0,.76,.81],np.float32)
        mix=np.clip(.55+.45*violet,0,1)[:,:,None]
        result=colored*mix+neutral*(1-mix)
    result*=vign[:,:,None]
    photo=Image.fromarray(np.uint8(np.clip(result*255,0,255)),"RGB")
    photo.save(out/f"flower_{name}.webp","WEBP",quality=98,method=4)
    photo.resize((960,540),Image.Resampling.LANCZOS).filter(ImageFilter.GaussianBlur(14)).save(out/f"glass_{name}.webp","WEBP",quality=96)
    assert Image.open(out/f"flower_{name}.webp").size==(W,H)
    preview(name)
manifest.parent.mkdir(exist_ok=True)
manifest.write_text(json.dumps({"source_url":URL,"source_sha256":digest(source),"source_dimensions":original_size,"crop":[left,top,cw,ch],"grade":"macro-v2","output_dimensions":[W,H],"assets":{p.name:digest(p) for p in list(out.glob("flower_*.webp"))+list(out.glob("glass_*.webp"))}},indent=2)+"\n")
print("Actual UHD macro photo, native-size crop and glass textures verified")
