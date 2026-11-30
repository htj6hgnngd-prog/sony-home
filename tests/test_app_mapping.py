from pathlib import Path
from PIL import Image
src=Path("app/src/main/java/local/sony/home/MainActivity.java").read_text()
manifest=Path("app/src/main/AndroidManifest.xml").read_text()
for pkg in ["com.google.android.youtube.tv","com.vk.tv","ru.rt.video.app.tv","com.phlox.tvwebbrowser"]:
    assert '"'+pkg+'"' in src,pkg
assert "killBackgroundProcesses(name)" in src and "KILL_BACKGROUND_PROCESSES" in manifest
assert "pm clear" not in src and "force-stop" not in src
assert "scene4k" in src and "postDelayed(tick,67)" in src
assert "AlertDialog" not in src
assert "VPN" not in src.split("final String[] rail=")[1].split(";")[0]
assert Image.open("app/src/main/res/drawable-nodpi/scene4k.webp").size==(3840,2160)
print("4K asset, safe media-only cleanup, navigation screens and app mapping checked")
