#!/bin/sh
# Pure decision core. Invoked by ONE supervisor only; state lives in /var/run, not flash.
# Output keep|switch SLOT. Caller owns process lifecycle, real probes and manual override.
set -eu
umask 077
[ "$#" -eq 7 ] || exit 2
file=$1 now=$2 active=$3 available=$4 sample=$5 rate=$6 target=$7
uint() { case "$1" in ''|*[!0-9]*) return 1;; esac; [ "${#1}" -le 9 ]; }
uint "$now" && uint "$rate" && uint "$target" || exit 2
case "$active" in 0|1|2|3|4|5) ;; *) exit 2;; esac
case "$sample" in healthy|down|unknown|speed) ;; *) exit 2;; esac
for slot in $available; do case "$slot" in 1|2|3|4|5) ;; *) exit 2;; esac; done
[ "$target" -gt 0 ] || exit 2
# A missing or zero throughput sample is not evidence of a slow server.
if [ "$sample" = speed ] && [ "$rate" -eq 0 ]; then sample=unknown; fi
is_available() { case " $available " in *" $1 "*) return 0;; *) return 1;; esac; }
reset() {
    current=$active last=$now down=0 slow=0 hold=0 trial=0 baseline=0
    c1=0 c2=0 c3=0 c4=0 c5=0
}
reset
if [ -s "$file" ]; then
    if IFS=' ' read -r current last down slow hold trial baseline c1 c2 c3 c4 c5 extra < "$file"; then
        valid=1
        for n in "$current" "$last" "$down" "$slow" "$hold" "$trial" "$baseline" "$c1" "$c2" "$c3" "$c4" "$c5"; do
            uint "$n" || valid=0
        done
        [ -z "$extra" ] || valid=0
        if [ "$valid" -eq 0 ] || [ "$current" != "$active" ] || [ "$last" -gt "$now" ]; then reset; fi
    else reset
    fi
fi
last=$now
action=keep
next=$active
cooldown() {
    case "$1" in 1) printf '%s' "$c1";; 2) printf '%s' "$c2";; 3) printf '%s' "$c3";; 4) printf '%s' "$c4";; 5) printf '%s' "$c5";; esac
}
ban() {
    until=$((now + ${2:-180}))
    case "$1" in 1) c1=$until;; 2) c2=$until;; 3) c3=$until;; 4) c4=$until;; 5) c5=$until;; esac
}
pick() {
    i=1
    while [ "$i" -lt 5 ]; do
        s=$(( (active + i - 1) % 5 + 1 ))
        if is_available "$s" && [ "$(cooldown "$s")" -le "$now" ]; then printf '%s' "$s"; return; fi
        i=$((i + 1))
    done
    printf '0'
}
switch_to() {
    action=switch next=$1 current=$1 down=0 slow=0 hold=$((now + 300))
}
if [ "$active" -eq 0 ] || ! is_available "$active"; then
    reset
else
    # The existing five-minute hold is also the deadline for a speed trial.
    # Expire inconclusive comparisons without switching on unknown data.
    if [ "$trial" -ne 0 ] && [ "$now" -ge "$hold" ]; then
        trial=0 baseline=0 slow=0
    fi
    case "$sample" in
      unknown) down=0; slow=0;;
      down)
        down=$((down + 1)); [ "$down" -le 2 ] || down=2
        slow=0
        if [ "$down" -ge 2 ]; then
            ban "$active"
            # During an elective speed trial, prefer the recent working
            # profile over another untested server when the trial fails.
            if [ "$trial" -ne 0 ] && is_available "$trial" && [ "$(cooldown "$trial")" -le "$now" ]; then
                candidate=$trial
            else
                candidate=$(pick)
            fi
            if [ "$candidate" -ne 0 ]; then
                trial=0 baseline=0
                switch_to "$candidate"
            fi
        fi;;
      healthy) down=0;;
      speed)
        down=0
        if [ "$trial" -ne 0 ]; then
            # A speed trial must improve by 25% or meet the configured floor.
            if [ "$rate" -lt "$target" ] && [ "$((rate * 4))" -lt "$((baseline * 5))" ] && is_available "$trial"; then
                ban "$active" 900
                switch_to "$trial"
            fi
            trial=0 baseline=0 slow=0
        elif [ "$rate" -ge "$target" ]; then
            slow=0
        elif [ "$now" -ge "$hold" ]; then
            slow=$((slow + 1)); [ "$slow" -le 3 ] || slow=3
            if [ "$slow" -ge 3 ]; then
                candidate=$(pick)
                if [ "$candidate" -ne 0 ]; then
                    trial=$active baseline=$rate
                    switch_to "$candidate"
                fi
            fi
        fi;;
    esac
fi
printf '%s %s %s %s %s %s %s %s %s %s %s %s\n' "$current" "$last" "$down" "$slow" "$hold" "$trial" "$baseline" "$c1" "$c2" "$c3" "$c4" "$c5" > "$file.tmp"
mv -f "$file.tmp" "$file"
printf '%s %s\n' "$action" "$next"
