#!/bin/sh
set -eu
target=192.168.1.252:5555
launcher=local.sony.home.flower.glass.fix/local.sony.home.MainActivity
storage="${XDG_STATE_HOME:-$HOME/.local/state}/flower-glass-fix"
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
    tv shell cmd package set-home-activity --user 0 "$1" 2>&1
    test "$(current_home)" = "$1"
}
restore_home() {
    previous=$(cat "$storage/previous-home") || return 1
    case "$previous" in */*) ;; *) return 1 ;; esac
    if [ -s "$storage/suspended-home" ]; then
        suspended=$(cat "$storage/suspended-home")
        tv shell pm enable --user 0 "$suspended" || return 1
        rm -f "$storage/suspended-home"
    fi
    set_home "$previous" || return 1
    tv shell input keyevent KEYCODE_HOME
}
show_restore() {
    printf 'Команда возврата прежней оболочки\nsh "%s/install.sh" --restore\n' "$storage"
}
confirm() {
    read -r answer || answer=
    case "$answer" in y|Y|yes|YES|д|Д|да|Да) return 0 ;; *) return 1 ;; esac
}
if [ "${1:-}" = --restore ]; then
    restore_home || { echo 'Телевизор не подтвердил восстановление оболочки.' >&2; exit 1; }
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
printf 'После проверки назначить Flower Glass на HOME? [y/N] '
if ! confirm; then exit; fi
if set_home "$launcher"; then
    tv shell input keyevent KEYCODE_HOME
    if [ -s "$storage/previous-home" ]; then show_restore; fi
    exit
fi
case "$previous" in
    "$launcher"|android/*|*ResolverActivity|*ChooserActivity)
        echo 'Телевизор сохранил выбор приложений. Нажмите HOME и выберите Flower Glass, затем «Всегда».' >&2
        exit 1 ;;
    */*) ;;
    *)
        echo 'Телевизор не подтвердил назначение Flower Glass на HOME.' >&2
        exit 1 ;;
esac
if [ "$(current_home)" != "$previous" ]; then
    echo 'Назначение HOME отменено: изменился текущий обработчик.' >&2
    exit 1
fi
printf 'Android TV сохраняет системный HOME. Временно отключить прежний лаунчер для этого пользователя? [y/N] '
if ! confirm; then exit; fi
if ! tv shell dumpsys window windows | grep 'mCurrentFocus' | grep -Fq "local.sony.home.flower.glass.fix"; then
    echo 'Откройте Flower Glass и убедитесь, что он на экране перед сменой HOME.' >&2
    exit 1
fi
show_restore
previous_package=${previous%%/*}
printf '%s\n' "$previous_package" > "$storage/suspended-home"
trap 'restore_home || true' EXIT
trap 'exit 1' INT TERM
tv shell pm disable-user --user 0 "$previous_package"
if ! set_home "$launcher"; then
    echo 'Android TV не подтвердил новый HOME. Возвращаю прежнюю оболочку.' >&2
    exit 1
fi
tv shell input keyevent KEYCODE_HOME
trap - EXIT INT TERM
