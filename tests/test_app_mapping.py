import json
from pathlib import Path
from PIL import Image, ImageStat

res = Path("app/src/main/res/drawable-nodpi")
manifest = Path("app/src/main/AndroidManifest.xml").read_text()
activity = Path("app/src/main/java/local/sony/home/MainActivity.java").read_text()
for package in ("com.google.android.youtube.tv", "com.vk.tv", "ru.rt.video.app.tv",
                "com.phlox.tvwebbrowser", "com.android.vending"):
    assert f'"{package}"' in activity, package
assert "KILL_BACKGROUND_PROCESSES" in manifest
assert "killBackgroundProcesses(name)" in activity and "force-stop" not in activity and "pm clear" not in activity
assert "READ_TV_LISTINGS" in manifest and "WatchNextReader.read(this)" in activity
assert "android.intent.category.HOME" in manifest
assert "setFixedSize(" not in activity
assert "drawBitmapMesh" in activity and "BitmapShader" in activity
for theme in ("day", "night"):
    with Image.open(res / f"flower_{theme}.webp") as flower:
        assert flower.size == (3840, 2160)
    with Image.open(res / f"glass_{theme}.webp") as frost:
        assert frost.size == (960, 540)
for brand in ("youtube", "vk", "rutube", "ps5", "googleplay"):
    with Image.open(res / f"brand_{brand}.png") as logo:
        assert logo.width >= 32 and logo.height >= 8 and logo.getbbox() is not None, brand
with Image.open(res / "flower_day.webp") as day, Image.open(res / "flower_night.webp") as night:
    assert ImageStat.Stat(night.convert("L")).mean[0] < .65 * ImageStat.Stat(day.convert("L")).mean[0]
assert Path("app/src/main/assets/Manrope.ttf").stat().st_size > 10000
metadata = json.loads(Path("assets/flower-source.json").read_text())
assert metadata["source_dimensions"] == [5046, 3456]
print("UHD backgrounds, brand assets, install categories and Watch Next permission verified")

assert "registerContentObserver(WatchNextReader.CONTENT_URI" in activity
assert "unregisterContentObserver(historyObserver)" in activity
assert "home.postDelayed(this,8000)" in activity and "historyWorker.execute" in activity
assert "items!=null&&!ContinueRow.sameContents" in activity
assert "cleanupWorker.execute" in activity and "availableMemory(am)" in activity
assert "CleanupReport.message" in activity and "Thread.sleep(1200)" in activity
