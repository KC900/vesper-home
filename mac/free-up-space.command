#!/bin/bash
# Frees storage on the Shield by clearing every app's cache. App data stays: logins, settings,
# downloads and watch history are untouched. Apps rebuild their cache as you use them, so the next
# start of a big app (Stremio, Tidal) may take a moment longer.
. "$(dirname "$0")/_common.sh"
free() { A shell df -k /data </dev/null | tr -d '\r' | awk 'NR==2 {printf "%.1f", $4/1024/1024}'; }
before=$(free)
echo "Free before: $before GB"
echo "Clearing app caches…"
A shell pm trim-caches 999G </dev/null
sleep 2
after=$(free)
echo "Free now:    $after GB  (+$(echo "$after - $before" | bc) GB)"
