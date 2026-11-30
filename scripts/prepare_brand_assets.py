from pathlib import Path
import urllib.request,urllib.parse,hashlib,io,re
from PIL import Image
import cairosvg
out=Path("app/src/main/res/drawable-nodpi")
out.mkdir(parents=True,exist_ok=True)
def get(url):
    req=urllib.request.Request(url,headers={"User-Agent":"FlowerGlass/0.4 (Android launcher build; contact via GitHub htj6hgnngd-prog/sony-home)"})
    with urllib.request.urlopen(req,timeout=45) as r:return r.read(8_000_000)
def commons(name):
    name=name.replace(" ","_");h=hashlib.md5(name.encode()).hexdigest()
    return get("https://upload.wikimedia.org/wikipedia/commons/"+h[0]+"/"+h[:2]+"/"+urllib.parse.quote(name))
def render(name,file,white=False):
    svg=commons(file)
    png=cairosvg.svg2png(bytestring=svg,output_width=1200)
    im=Image.open(io.BytesIO(png)).convert("RGBA")
    if white:
        a=im.getchannel("A");im=Image.new("RGBA",im.size,(243,237,240,255));im.putalpha(a)
    box=im.getbbox();assert box is not None
    im.crop(box).save(out/("brand_"+name+".png"))
# The YouTube white-text version has a red play button.
render("youtube","YouTube 2024 (white text).svg")
render("ps5","PlayStation 5 logo and wordmark.svg",True)
render("googleplay","Google Play 2016 logo.svg")
# RUTUBE wordmark: preserve typography by using a logo asset if available.
# Local fallback explicitly uses lettering instead of a falsely claimed official mark.
try:
    render("rutube","Rutube logo.svg",True)
except Exception as e:
    print("RUTUBE vector unavailable:",e)
    Image.new("RGBA",(1,1),(0,0,0,0)).save(out/"brand_rutube.png")
assets=Path("app/src/main/assets");assets.mkdir(parents=True,exist_ok=True)
try:
    (assets/"Manrope.ttf").write_bytes(get("https://raw.githubusercontent.com/google/fonts/main/ofl/manrope/Manrope%5Bwght%5D.ttf"))
    (assets/"Manrope-OFL.txt").write_bytes(get("https://raw.githubusercontent.com/google/fonts/main/ofl/manrope/OFL.txt"))
except Exception as e: print("Font download unavailable, system fallback:",e)
