#!/usr/bin/env bash
# Run solely on a disposable Android TV 9 emulator. Changes its clock.
set -euo pipefail
apk=$1
output=$2
mkdir -p "$output"
adb_cmd=$(command -v "${ADB_LOCAL:-adb}")
serial=$("$adb_cmd" get-serialno)
[[ "$serial" == emulator-* ]]
adb() { "$adb_cmd" -s "$serial" "$@"; }
pkg=local.sony.home.flower.glass.fix
activity="$pkg/local.sony.home.MainActivity"
adb shell 'getprop ro.build.version.sdk' | tr -d '\r' | grep -qx 28
adb shell settings put global auto_time 0
adb shell settings put system screen_off_timeout 2147483647
adb shell wm size reset
adb shell wm size
adb install -r -g "$apk"
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb logcat -c
previous=$(adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tr -d '\r' | tail -n 1)
suspended=false
restore() {
  if [[ "$previous" != */* || "$previous" == android/* ]]; then return; fi
  if "$suspended"; then adb shell pm enable --user 0 "${previous%%/*}"; fi
  adb shell cmd package set-home-activity --user 0 "$previous"
}
trap restore EXIT

set_clock() {
  local target=$1
  adb shell "su 0 date -u '$target'"
}
launch() { adb shell am start -W -n "$activity" | tee -a "$output/launch.txt"; }
capture() { adb exec-out screencap -p > "$output/$1.png"; }

set_clock 113007102026.00
launch
sleep 5
capture day
capture day-start
sleep 3
capture day-motion
adb shell input keyevent KEYCODE_DPAD_RIGHT
sleep 0.4
capture focus
adb shell input keyevent KEYCODE_DPAD_DOWN KEYCODE_DPAD_UP
sleep 0.5
capture up-return
adb shell input keyevent KEYCODE_DPAD_LEFT KEYCODE_DPAD_LEFT KEYCODE_DPAD_DOWN KEYCODE_DPAD_CENTER
sleep 0.6
capture apps
adb shell input keyevent KEYCODE_BACK
set_clock 113017102026.00
sleep 9
capture night
sleep 4
capture night-motion
adb shell dumpsys window windows > "$output/before-home.txt"
grep 'mCurrentFocus' "$output/before-home.txt" | grep -F "$pkg"
adb shell cmd package set-home-activity --user 0 "$activity" | tee "$output/set-home.txt"
grep -iq success "$output/set-home.txt"
resolve_home() {
  adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
}
resolve_home | tee "$output/resolved-home.txt"
if ! grep -Fq "$pkg" "$output/resolved-home.txt"; then
  [[ "$previous" == */* && "$previous" != android/* ]]
  grep -Fxq "$previous" <(tr -d '\r' < "$output/resolved-home.txt")
  suspended=true
  adb shell pm disable-user --user 0 "${previous%%/*}"
  adb shell cmd package set-home-activity --user 0 "$activity"
  resolve_home | tee "$output/resolved-home.txt"
  grep -Fq "$pkg" "$output/resolved-home.txt"
fi
adb shell input keyevent KEYCODE_HOME
for attempt in $(seq 1 12); do
  adb shell dumpsys window windows > "$output/current-window.txt"
  if grep 'mCurrentFocus' "$output/current-window.txt" | grep -F "$pkg"; then break; fi
  if [ "$attempt" = 12 ]; then echo 'HOME did not focus Flower Glass'; exit 1; fi
  sleep 0.6
done
adb shell dumpsys meminfo "$pkg" > "$output/meminfo.txt"
adb shell dumpsys gfxinfo "$pkg" > "$output/gfxinfo.txt"
adb logcat -d -s FlowerGlassMotion:I > "$output/frames.txt"
grep -q 'hardware=true' "$output/frames.txt"
adb shell am start -W -a android.settings.SETTINGS
sleep 2
adb logcat -c
sleep 6
if adb logcat -d -s FlowerGlassMotion:I | grep -q 'draws='; then
  echo 'The launcher kept drawing behind system settings' >&2
  exit 1
fi
adb shell input keyevent KEYCODE_HOME
for attempt in $(seq 1 12); do
  adb shell dumpsys window windows > "$output/from-settings.txt"
  if grep 'mCurrentFocus' "$output/from-settings.txt" | grep -F "$pkg"; then break; fi
  if [ "$attempt" = 12 ]; then echo 'HOME from settings did not focus Flower Glass'; exit 1; fi
  sleep 0.6
done
capture after-home
adb shell input keyevent KEYCODE_SLEEP
sleep 2
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
sleep 3
capture wake
adb logcat -d -b crash > "$output/crashes.txt"
! grep -q "Process: $pkg" "$output/crashes.txt"
restore
trap - EXIT
resolve_home | tr -d '\r' | grep -Fx "$previous"
python - "$output" <<'PY'
from pathlib import Path
from PIL import Image, ImageChops, ImageStat
import sys

root = Path(sys.argv[1])
images = {p.stem: Image.open(p).convert('RGB') for p in root.glob('*.png')}
assert all(i.size == (1920,1080) for i in images.values())
def luminance(name):
    return ImageStat.Stat(images[name].convert('L')).mean[0]
assert luminance('night') < .7*luminance('day')
for a,b in (('day-start','day-motion'),('night','night-motion'),('day','focus'),('day','apps')):
    # Sample the visible background between the status bar and the first tile row.
    box = (570,125,1490,285) if 'motion' in b else (200,285,1870,680)
    before, after = (images[key].crop(box) for key in (a,b))
    error = sum(ImageStat.Stat(ImageChops.difference(before,after)).mean)/3
    print(a,b,round(error,3))
    assert error > .15,(a,b,error)
print('Android TV 9 compositor: both themes, moving glass, DPAD focus and apps page')
PY
