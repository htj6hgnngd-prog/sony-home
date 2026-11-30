"""Build the two launcher wallpapers from one licensed, full-bloom photograph."""
import argparse
import hashlib
import io
import json
from pathlib import Path
import urllib.request

import cairosvg
import numpy as np
from PIL import Image, ImageFilter, ImageOps

WIDTH, HEIGHT = 3840, 2160
URL = "https://images.pexels.com/photos/133180/pexels-photo-133180.jpeg"
SOURCE_HASH = "e98d487d22bb94ce5fab8ca0c76527bb0e403f1ba3c40a6c0dcf13e850ab9280"
SOURCE_SIZE = 5046, 3456
PLACEMENT = 280, -450
GRADE = "isolated-anemone-v1"
ASSETS = Path("app/src/main/res/drawable-nodpi")
PREVIEWS = Path("docs/previews")
MANIFEST = Path("assets/flower-source.json")
# Manually traced alpha contour in photo coordinates. All petal pixels come from the photograph.
OUTLINE = """M 67 192 C 68 167 88 145 111 136 C 124 129 132 125 142 123
 C 151 96 162 77 183 71 C 206 63 241 68 265 82 C 278 63 298 39 322 33
 C 343 26 364 56 383 77 C 395 90 402 106 406 123 C 426 133 447 148 454 174
 C 466 196 468 212 461 233 C 456 258 447 281 428 307 C 430 331 420 354 406 372
 C 392 392 371 408 347 420 C 321 432 302 433 279 424 C 256 435 236 441 208 437
 C 182 433 160 419 146 400 C 135 387 131 377 128 361 C 111 351 110 337 114 323
 C 115 315 119 309 119 301 C 102 300 92 284 84 267 C 72 247 64 231 67 192 Z"""


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def verify():
    manifest = json.loads(MANIFEST.read_text())
    assert manifest["source_sha256"] == SOURCE_HASH and manifest["grade"] == GRADE
    for theme in ("day", "night"):
        for prefix, resolution in (("flower", (WIDTH, HEIGHT)), ("glass", (960, 540))):
            path = ASSETS / f"{prefix}_{theme}.webp"
            assert digest(path) == manifest["assets"][path.name], path
            with Image.open(path) as image:
                assert image.size == resolution, path
    print("Photographic wallpaper and frosted textures verified")


def build(source):
    if source is None:
        request = urllib.request.Request(URL, headers={"User-Agent": "Mozilla/5.0"})
        with urllib.request.urlopen(request, timeout=45) as response:
            data = response.read(12_000_001)
    else:
        data = source.read_bytes()
    assert hashlib.sha256(data).hexdigest() == SOURCE_HASH, "Photo source changed"
    photo = ImageOps.exif_transpose(Image.open(io.BytesIO(data))).convert("RGB")
    assert photo.size == SOURCE_SIZE, "Refusing to upscale wallpaper"
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 756 518" preserveAspectRatio="none"><path fill="white" d="{OUTLINE}"/></svg>'
    alpha = Image.open(io.BytesIO(cairosvg.svg2png(bytestring=svg.encode(), output_width=photo.width, output_height=photo.height))).getchannel("A")
    alpha = alpha.filter(ImageFilter.MinFilter(11)).filter(ImageFilter.GaussianBlur(3.5))
    canvas = Image.new("RGB",(WIDTH, HEIGHT))
    canvas.paste(photo,PLACEMENT)
    matte = Image.new("L",(WIDTH, HEIGHT))
    matte.paste(alpha,PLACEMENT)
    source_pixels = np.asarray(canvas,dtype=np.float32)/255
    coverage = np.asarray(matte,dtype=np.float32)[:,:,None]/255
    luminance = source_pixels @ np.array([.24,.57,.19],dtype=np.float32)
    tone = np.clip((luminance-.08)/.79,0,1)
    x = np.linspace(0,1,WIDTH,dtype=np.float32)[None,:]
    y = np.linspace(0,1,HEIGHT,dtype=np.float32)[:,None]
    edge = np.exp(-4.3*(x-.68)**2-1.5*(y-.19)**2)
    soft = np.exp(-5.0*(x-.68)**2-2.7*(y-.19)**2)
    warm_light = np.exp(-27*(x-.65)**2-15*(y-.32)**2)
    PREVIEWS.mkdir(exist_ok=True)
    hashes = {}
    for dark in (False,True):
        name = "night" if dark else "day"
        if dark:
            low, high = [.053,.030,.043],[.50,.186,.288]
            left, right = [.060,.045,.053],[.165,.108,.130]
            value = tone**1.4*(.55+.45*edge)
            halo = warm_light[:,:,None]*np.array([.15,.067,.038],dtype=np.float32)*tone[:,:,None]
        else:
            low, high = [.120,.052,.180],[.69,.33,.83]
            left, right = [.455,.420,.493],[.715,.655,.766]
            value = tone**1.06*(.56+.44*edge)
            halo = warm_light[:,:,None]*np.array([.16,.105,.13],dtype=np.float32)*tone[:,:,None]
        low, high, left, right = [np.array(color,dtype=np.float32) for color in (low,high,left,right)]
        flower = low+(high-low)*value[:,:,None]+halo
        background = left+(right-left)*soft[:,:,None]
        pixels = flower*coverage+background*(1-coverage)
        image = Image.fromarray(np.uint8(np.clip(pixels*255,0,255)),"RGB")
        wallpaper = ASSETS / f"flower_{name}.webp"
        glass = ASSETS / f"glass_{name}.webp"
        image.save(wallpaper,"WEBP",quality=95,method=5)
        preview = image.resize((960,540),Image.Resampling.LANCZOS)
        preview.save(PREVIEWS / f"preview-{name}.jpg",quality=92)
        preview.filter(ImageFilter.GaussianBlur(13)).save(glass,"WEBP",quality=93,method=5)
        hashes.update({path.name:digest(path) for path in (wallpaper,glass)})
    MANIFEST.write_text(json.dumps(dict(source_url=URL,source_sha256=SOURCE_HASH,
        source_dimensions=SOURCE_SIZE,placement=PLACEMENT,grade=GRADE,output_dimensions=(WIDTH,HEIGHT),assets=hashes),indent=2)+"\n")
    verify()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--rebuild", action="store_true")
    parser.add_argument("--source", type=Path)
    args = parser.parse_args()
    if args.rebuild:
        build(args.source)
    else:
        verify()
