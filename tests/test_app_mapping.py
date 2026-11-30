from pathlib import Path
from PIL import Image
src=Path("app/src/main/java/local/sony/home/MainActivity.java").read_text()
manifest=Path("app/src/main/AndroidManifest.xml").read_text()
for pkg in ["com.google.android.youtube.tv","com.vk.tv","ru.rt.video.app.tv","com.phlox.tvwebbrowser","com.android.vending"]:
    assert '"'+pkg+'"' in src,pkg
assert "killBackgroundProcesses(name)" in src and "KILL_BACKGROUND_PROCESSES" in manifest
assert "pm clear" not in src and "force-stop" not in src
assert "setFixedSize(3840,2160)" in src and "o.inSampleSize=1" in src and "BitmapShader" in src
assert "drawBitmapMesh" in src and "postDelayed(this,Math.max(1,42-" in src and "stopFrames()" in src
assert "WatchNextReader.read(this)" in src and "ContinueRow.visible(history,historyOffset)" in src
assert "ThemeSchedule.isNight" in src and "0xffffe6ce" not in src and "text(c,rail[" not in src
for theme in ["day","night"]:
    assert Image.open(f"app/src/main/res/drawable-nodpi/flower_{theme}.webp").size==(3840,2160)
    assert Image.open(f"app/src/main/res/drawable-nodpi/glass_{theme}.webp").size==(960,540)
print("Full-resolution resources, rendering, actual history and safe cleanup checks passed")

assert "MotionSpec.refractionX" in src and "ridge.setLocalMatrix" in src
assert "postedFrames++" in src and "FlowerGlassMotion" in src
assert "phase*13" not in src

assert 'weather_code' in src and 'status(c)' in src and 'BluetoothAdapter' in src
assert '0x58ffffff' not in src and '0x38efd4c9' not in src
assert 'brand_youtube' in src and 'brand_ps5' in src and 'brand_googleplay' in src
assert 'Refusing to upscale wallpaper' in Path("scripts/generate_flower.py").read_text()
assert Path("assets/flower-source.json").exists()

import numpy as np
for name in ["youtube","vk","rutube","ps5","googleplay"]:
    with Image.open(f"app/src/main/res/drawable-nodpi/brand_{name}.png") as logo:
        assert logo.width>=32 and logo.height>=8 and logo.getbbox() is not None,name
with Image.open("app/src/main/res/drawable-nodpi/flower_day.webp") as day, Image.open("app/src/main/res/drawable-nodpi/flower_night.webp") as night:
    assert np.asarray(night.resize((128,72))).mean()<np.asarray(day.resize((128,72))).mean()*.65
assert Path("app/src/main/assets/Manrope.ttf").stat().st_size>10000
print("No placeholder assets; nighttime luminance and offline assets verified")
