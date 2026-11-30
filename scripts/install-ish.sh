#!/bin/sh
set -eu
target=192.168.1.252:5555
launcher=local.sony.home.flower.glass/local.sony.home.MainActivity
storage="${XDG_STATE_HOME:-$HOME/.local/state}/flower-glass"
mkdir -p "$storage"
if ! command -v adb >/dev/null 2>&1; then apk add android-tools; fi
adb connect "$target"
adb -s "$target" get-state | grep -qx device
tv() { adb -s "$target" "$@"; }
current_home() {
    tv shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME |
        tr -d '\r' | tail -n 1
}
set_home() {
    tv shell cmd package set-home-activity --user 0 "$1" | grep -iq success
    test "$(current_home)" = "$1"
}
if [ "${1:-}" = --restore ]; then
    previous=$(cat "$storage/previous-home")
    case "$previous" in */*) ;; *) echo 'Предыдущая оболочка не записана.'; exit 1 ;; esac
    if set_home "$previous"; then
        tv shell input keyevent KEYCODE_HOME
    else
        echo 'Телевизор не подтвердил восстановление оболочки.' >&2
        exit 1
    fi
    exit
fi
previous=$(current_home)
case "$previous" in
    "$launcher"|android/*|*ResolverActivity|*ChooserActivity) ;;
    */*) printf '%s\n' "$previous" > "$storage/previous-home" ;;
esac
cp "$0" "$storage/install.sh"
tv install -r -g "${1:?Укажите APK из проверенного архива}"
tv shell am start -W -n "$launcher"
echo 'Flower Glass запущен. Проверьте стрелки пульта и открытие приложения.'
if [ ! -s "$storage/previous-home" ]; then
    echo 'Смена HOME пропущена. Телевизор не указал прежнюю оболочку.'
    exit
fi
printf 'После проверки назначить Flower Glass на HOME? [y/N] '
read -r answer || answer=
case "$answer" in y|Y|yes|YES|д|Д|да|Да)
    if set_home "$launcher"; then
        tv shell input keyevent KEYCODE_HOME
        printf 'Команда возврата прежней оболочки\nsh "%s/install.sh" --restore\n' "$storage"
    else
        restore=$(cat "$storage/previous-home")
        set_home "$restore" || true
        echo 'Телевизор не подтвердил назначение Flower Glass.' >&2
        exit 1
    fi ;;
esac
