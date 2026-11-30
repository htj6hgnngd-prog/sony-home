from pathlib import Path
import urllib.request,urllib.parse,hashlib,io,time,zipfile
import numpy as np
from PIL import Image
import cairosvg
out=Path("app/src/main/res/drawable-nodpi")
out.mkdir(parents=True,exist_ok=True)
assets=Path("app/src/main/assets");assets.mkdir(parents=True,exist_ok=True)
def get(url):
    error=None
    for attempt in range(3):
        try:
            req=urllib.request.Request(url,headers={"User-Agent":"FlowerGlass/0.4 (Android launcher; GitHub htj6hgnngd-prog/sony-home)"})
            with urllib.request.urlopen(req,timeout=30) as r:
                data=r.read(30_000_001)
            if len(data)>30_000_000:raise ValueError("Asset too large")
            return data
        except Exception as e:
            error=e;time.sleep(2**attempt)
    raise error
def commons(name):
    name=name.replace(" ","_");h=hashlib.md5(name.encode()).hexdigest()
    return get("https://upload.wikimedia.org/wikipedia/commons/"+h[0]+"/"+h[:2]+"/"+urllib.parse.quote(name))
def svg_image(data):
    return Image.open(io.BytesIO(cairosvg.svg2png(bytestring=data,output_width=1200))).convert("RGBA")
def save(name,im,mode=None):
    if mode=="white":
        a=im.getchannel("A");im=Image.new("RGBA",im.size,(243,237,240,255));im.putalpha(a)
    elif mode=="neutral":
        a=np.array(im)
        rgb=a[:,:,:3].astype(np.int16)
        mask=(rgb.max(axis=2)-rgb.min(axis=2)<28)&(a[:,:,3]>0)
        a[mask,:3]=[243,237,240]
        im=Image.fromarray(a,"RGBA")
    elif mode=="rutube":
        a=np.array(im);rgb=a[:,:,:3].astype(np.int16)
        red=(rgb[:,:,0]-rgb[:,:,1]>45)&(rgb[:,:,0]-rgb[:,:,2]>20)
        mask=(~red)&(a[:,:,3]>0)
        a[mask,:3]=[243,237,240]
        im=Image.fromarray(a,"RGBA")
    box=im.getbbox();assert box is not None
    im=im.crop(box);assert im.width>=32 and im.height>=8
    im.save(out/("brand_"+name+".png"))
def ready(name):
    p=out/("brand_"+name+".png")
    if not p.exists():return False
    with Image.open(p) as im:return im.width>=32 and im.height>=8 and im.getbbox() is not None
def render(name,file,mode=None):
    if not ready(name):save(name,svg_image(commons(file)),mode)
render("youtube","YouTube 2024 (white text).svg")
render("ps5","PlayStation 5 logo and wordmark.svg","white")
render("googleplay","Google Play 2016 logo.svg","neutral")
if not ready("vk"):
    save("vk",svg_image(Path("assets/brand/vk.svg").read_bytes()))
if not ready("rutube"):
    errors=[]
    for loader in [
       lambda:svg_image(commons("Rutube logo.svg")),
       lambda:svg_image(get("https://cdn.worldvectorlogo.com/logos/rutube-1.svg")),
       lambda:Image.open(io.BytesIO(commons("RuTube 2022.png"))).convert("RGBA")
    ]:
        try:
            im=loader()
            assert im.width/im.height>3.5,"Expected RUTUBE wordmark"
            save("rutube",im,"rutube");break
        except Exception as e:errors.append(str(e))
    else:
        z=zipfile.ZipFile(io.BytesIO(get("https://static.rutube.ru/static/zip/rutube_logo.zip")))
        choices=[]
        for name in z.namelist():
            if not name.lower().endswith(".svg") or "__macosx" in name.lower():continue
            try:
                im=svg_image(z.read(name))
                if im.width/im.height>3.5:choices.append((im.width/im.height,im))
            except Exception:continue
        if not choices:raise RuntimeError("No RUTUBE wordmark: "+str(errors))
        save("rutube",max(choices,key=lambda x:x[0])[1],"rutube")
for name in ["youtube","vk","rutube","ps5","googleplay"]:
    assert ready(name),name
if not (assets/"Manrope.ttf").exists():
    (assets/"Manrope.ttf").write_bytes(get("https://raw.githubusercontent.com/google/fonts/main/ofl/manrope/Manrope%5Bwght%5D.ttf"))
if not (assets/"Manrope-OFL.txt").exists():
    (assets/"Manrope-OFL.txt").write_bytes(get("https://raw.githubusercontent.com/google/fonts/main/ofl/manrope/OFL.txt"))
assert (assets/"Manrope.ttf").stat().st_size>10000
print("All five brand resources and Manrope verified; no placeholder logos")
