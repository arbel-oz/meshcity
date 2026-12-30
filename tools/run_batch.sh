#!/usr/bin/env bash
# Runs a list of experiments on the coordinator phone connected by USB (docs/SPEC.md §7.6).
#
# Usage: tools/run_batch.sh <plan-file> <output-folder>
# Plan: one run per line, e.g. "k=3,burstMs=1000"; "default" = SPEC defaults; "#" = comment.
# Result: <output-folder>/run_XXXX.csv per run and one line per run in <output-folder>/summary.csv.
# Exit codes: 0 all runs done, 2 a run could not start, 3 a battery is low, 4 phone unreachable.
set -euo pipefail

export MSYS_NO_PATHCONV=1 # Git Bash must not rewrite /sdcard paths.
plan="$1"
out="$2"
package="com.citymesh.poc"
results="/sdcard/Android/data/$package/files/results"
poll_sec="${POLL_SEC:-5}"
skip_after_sec="${SKIP_AFTER_SEC:-120}"       # wait this long for a phone that does not answer
run_timeout_sec="${RUN_TIMEOUT_SEC:-3600}"
unreachable_sec="${UNREACHABLE_SEC:-300}"
min_battery="${MIN_BATTERY:-15}"

say() { echo "$(date '+%H:%M:%S') $*"; }

# Sends one command and prints the app's answer; retries while the USB connection is down.
ask() {
    local deadline=$((SECONDS + unreachable_sec)) reply data
    while ((SECONDS < deadline)); do
        reply="$(timeout 20 adb shell am broadcast -f 0x10000000 -n "$package/.service.AdbReceiver" "$@" 2>&1 || true)"
        data="$(sed -n 's/.*data="\(.*\)".*/\1/p' <<<"$reply")"
        if [[ -n "$data" && "$data" != "error=mesh_not_running" ]]; then
            echo "$data"
            return 0
        fi
        sleep "$poll_sec"
    done
    say "phone unreachable or mesh not running: $reply" >&2
    return 4
}

field() { tr ' ' '\n' <<<"$2" | sed -n "s/^$1=//p"; }

fetch_result() {
    local name file line
    name="$(printf 'run_%04d.csv' "$1")"
    file="$out/$name"
    for _ in 1 2 3 4 5 6; do
        if timeout 30 adb exec-out cat "$results/$name" >"$file.part" && grep -q '^originId,' "$file.part"; then
            mv "$file.part" "$file"
            line="$(sed -n '/^# phone\./d; s/^# //p' "$file")"
            [[ -s "$out/summary.csv" ]] || cut -d= -f1 <<<"$line" | paste -sd, - >"$out/summary.csv"
            cut -d= -f2- <<<"$line" | paste -sd, - >>"$out/summary.csv"
            say "run $1: $(grep -E '^(deliveryPct|worstP95Ms|txPerMessage|missingResults)=' <<<"$line" | paste -sd' ' -)"
            return 0
        fi
        sleep "$poll_sec"
    done
    rm -f "$file.part"
    say "run $1: result file not readable" >&2
    return 1
}

run_one() {
    local config="$1" status previous started joined=0 battery reply
    status="$(ask --es cmd status)" || return 4
    if [[ "$(field coordinator "$status")" != true || "$(field active "$status")" == true ||
        -z "$(field phones "$status")" || -n "$(field blocking "$status")" ]]; then
        say "cannot start: $status" >&2
        return 2
    fi
    battery="$(field minBattery "$status")"
    if [[ -n "$battery" ]] && ((battery < min_battery)); then
        say "battery at $battery %, stopping: $status" >&2
        return 3
    fi
    previous="$(field lastResult "$status")"
    say "start: $config (missing: $(field missing "$status"))"
    reply="$(ask --es cmd start --es run "$config")" || return 4
    [[ "$reply" == ok ]] || { say "rejected: $config" >&2; return 2; }
    started=$SECONDS
    sleep 2
    while true; do
        status="$(ask --es cmd status)" || return 4
        [[ "$(field active "$status")" == true ]] || break
        if [[ -n "$(field waiting "$status")" ]]; then
            ((joined != 0)) || joined=$SECONDS
            if ((SECONDS - joined >= skip_after_sec)); then
                say "continuing without phones $(field waiting "$status")"
                ask --es cmd skip >/dev/null || return 4
                joined=$SECONDS
            fi
        fi
        if ((SECONDS - started > run_timeout_sec)); then
            say "run timed out, stopping it" >&2
            ask --es cmd stop >/dev/null || return 4
            sleep 25 # STOP is repeated for 20 s
            return 0
        fi
        sleep "$poll_sec"
    done
    if [[ -z "$(field lastResult "$status")" || "$(field lastResult "$status")" == "$previous" ]]; then
        say "run ended without a result: $status" >&2
        return 2
    fi
    fetch_result "$(field lastResult "$status")" || return 0
}

mkdir -p "$out"
while IFS= read -r line <&3 || [[ -n "$line" ]]; do
    line="${line%%#*}"
    line="$(tr -d '[:space:]' <<<"$line")"
    [[ -n "$line" ]] || continue
    code=0
    run_one "$line" || code=$?
    if ((code != 0)); then exit "$code"; fi
done 3<"$plan"
say "batch done -> $out/summary.csv"
