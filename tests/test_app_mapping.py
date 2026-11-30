from pathlib import Path
src = Path("app/src/main/java/local/sony/home/MainActivity.java").read_text()
for package in ["com.google.android.youtube.tv", "com.vk.tv", "ru.rt.video.app.tv", "com.phlox.tvwebbrowser"]:
    assert '"' + package + '"' in src, package
assert 'if(background!=null)c.drawBitmap' in src
print("App package mapping and missing-background guard verified")
