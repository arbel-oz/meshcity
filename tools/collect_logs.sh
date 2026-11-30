#!/usr/bin/env bash
# Pulls every phone's run logs over adb and groups them by run (docs/SPEC.md §8, §9).
#
# Usage: tools/collect_logs.sh [output-folder]   (default: logs)
# Result: <output-folder>/run_XXXX/run_XXXX_phone_YY.csv for every run found on any phone.
set -euo pipefail

out="${1:-logs}"
remote="/sdcard/Android/data/com.citymesh.poc/files/runs"
staging="$(mktemp -d)"
trap 'rm -rf "$staging"' EXIT

# No mapfile: macOS ships bash 3.2.
serials=()
while IFS= read -r serial; do
    serials+=("$serial")
done < <(adb devices | awk 'NR > 1 && $2 == "device" { print $1 }')
if [[ ${#serials[@]} -eq 0 ]]; then
    echo "No phones connected (check 'adb devices')." >&2
    exit 1
fi

for serial in "${serials[@]}"; do
    mkdir -p "$staging/$serial"
    if adb -s "$serial" pull "$remote/." "$staging/$serial" >/dev/null; then
        echo "pulled $serial"
    else
        echo "no logs on $serial" >&2
    fi
done

count=0
while IFS= read -r -d '' file; do
    name="$(basename "$file")"
    run="${name%%_phone_*}"
    mkdir -p "$out/$run"
    cp "$file" "$out/$run/$name"
    count=$((count + 1))
done < <(find "$staging" -name 'run_*_phone_*.csv' -print0)

echo "$count files from ${#serials[@]} phones -> $out/"
