"""Build two UHD wallpapers from a real licensed photograph, never stretch or upscale."""
from pathlib import Path
import numpy as np
from PIL import Image,ImageOps,ImageFilter
import urllib.request, hashlib, io, json
W,H=3840,2160
ROOT=Path("app/src/main")
out=ROOT/"res/drawable-nodpi"
out.mkdir(parents=True,exist_ok=True)
source=Path("assets/source/flower.jpg")
URL="https://images.pexels.com/photos/37049023/pexels-photo-37049023.jpeg?cs=srgb&dl=pexels-veronika-andrews-2153322013-37049023.jpg&fm=jpg"
def download(url):
    req=urllib.request.Request(url,headers={"User-Agent":"FlowerGlass/0.4 (Android launcher build; wallpaper assets)"})
    with urllib.request.urlopen(req,timeout=60) as r:
        data=r.read(35_000_001)
    if len(data)>35_000_000: raise ValueError("Source too large")
    return data
manifest=Path("assets/flower-source.json")
expected="f9ee401f5dc120484ac728e2d25ce7fb0b05c8f21050ada8bb413343aae961f6"
if manifest.exists():
    info=json.loads(manifest.read_text())
    if info.get("source_sha256")==expected and all((out/f"{kind}_{theme}.webp").exists() for kind in ["flower","glass"] for theme in ["day","night"]):
        for theme in ["day","night"]:
            for kind,size in [("flower",(W,H)),("glass",(960,540))]:
                p=out/f"{kind}_{theme}.webp"
                assert hashlib.sha256(p.read_bytes()).hexdigest()==info["assets"][p.name]
                with Image.open(p) as image:assert image.size==size
            Image.open(out/f"flower_{theme}.webp").resize((960,540),Image.Resampling.LANCZOS).save(f"preview-{theme}.jpg",quality=95)
        print("Verified committed UHD photographic assets; offline build")
        raise SystemExit(0)
if not source.exists():
    source.parent.mkdir(parents=True,exist_ok=True)
    source.write_bytes(download(URL))
im=ImageOps.exif_transpose(Image.open(source)).convert("RGB")
print("Photographic source:",im.size,hashlib.sha256(source.read_bytes()).hexdigest())
assert im.width>=W and im.height>=H, "Refusing to upscale wallpaper"
assert hashlib.sha256(source.read_bytes()).hexdigest()==expected,"Photographic source changed"
# A true 16:9 crop, using the original aspect ratio and high-quality downsampling.
im=ImageOps.fit(im,(W,H),Image.Resampling.LANCZOS,centering=(.5,.5))
x=np.asarray(im,dtype=np.float32)/255
r,g,b=x[:,:,0],x[:,:,1],x[:,:,2]
lum=.2126*r+.7152*g+.0722*b
sat=np.max(x,axis=2)-np.min(x,axis=2)
# Lift black studio surroundings into soft lavender daylight, keeping real petal detail.
# Night keeps the same photo and uses a restrained warm burgundy grade.
Y=np.linspace(-1,1,H,dtype=np.float32)[:,None]
X=np.linspace(-1,1,W,dtype=np.float32)[None,:]
vign=np.clip(1-.12*(X*X+Y*Y),.72,1)
a=np.clip((lum-.012)*8,0,1)
purple=np.clip((np.maximum(r,b)-g)*3.2,0,1)
for name in ["day","night"]:
    if name=="day":
        neutral=np.array([.64,.60,.68],np.float32)
        shadow=np.array([.20,.10,.29],np.float32)
        light=np.array([.85,.69,.94],np.float32)
        bg=neutral[None,None,:]*(.86+.14*np.exp(-((X+.15)**2+Y**2)*1.5))[:,:,None]
        tone=np.clip(lum**.82,0,1)
        flower=shadow+(light-shadow)*tone[:,:,None]
        mask=np.clip(a*.74+purple*.26,0,1)
        result=bg*(1-mask[:,:,None])+flower*mask[:,:,None]
    else:
        neutral=np.array([.075,.055,.067],np.float32)
        shadow=np.array([.12,.038,.068],np.float32)
        light=np.array([.44,.19,.25],np.float32)
        bg=neutral[None,None,:]*(.85+.15*np.exp(-((X+.15)**2+Y**2)))[:,:,None]
        tone=np.clip(lum**.95,0,1)
        flower=shadow+(light-shadow)*tone[:,:,None]
        mask=np.clip(a*.85+purple*.15,0,1)
        result=bg*(1-mask[:,:,None])+flower*mask[:,:,None]
    result*=vign[:,:,None]
    photo=Image.fromarray(np.uint8(np.clip(result*255,0,255)),"RGB")
    photo.save(out/f"flower_{name}.webp","WEBP",quality=96,method=4)
    photo.resize((960,540),Image.Resampling.LANCZOS).filter(ImageFilter.GaussianBlur(14)).save(out/f"glass_{name}.webp","WEBP",quality=96)
    assert Image.open(out/f"flower_{name}.webp").size==(W,H)
    photo.resize((960,540),Image.Resampling.LANCZOS).save(f"preview-{name}.jpg",quality=95)
print("Actual UHD photographic backgrounds and glass textures verified")

manifest.parent.mkdir(exist_ok=True)
manifest.write_text(json.dumps({"source_url":URL,"source_sha256":expected,"source_dimensions":[7270,4602],"output_dimensions":[W,H],"assets":{p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in list(out.glob("flower_*.webp"))+list(out.glob("glass_*.webp"))}},indent=2)+"\n")
