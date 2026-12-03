#!/bin/bash
# Weekly automatic health check, run by macOS every Sunday at 10:00. weekly-check-on.command copies
# this file and health-check.command to ~/Library/Application Support/VesperKit (macOS doesn't let
# background jobs read iCloud Drive) together with only the Shield's address, no keys.
# It checks the Shield itself and only shows a notification when something needs attention.
# Log: ~/Library/Logs/VesperKit/health-check.log
export PATH="/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin"
D="$(cd "$(dirname "$0")" && pwd)"
LOG="$HOME/Library/Logs/VesperKit"; mkdir -p "$LOG"
notify() { osascript -e "display notification \"${2//\"/}\" with title \"Vesper Home Kit\" subtitle \"${1//\"/}\" sound name \"default\"" >/dev/null 2>&1; }

if [ "$1" = "--test" ]; then notify "Weekly check is on" "Every Sunday at 10:00. You'll only hear from it when something needs attention."; exit 0; fi

out=$(HK_IP="$(cat "$D/ip" 2>/dev/null)" "$D/health-check.command" </dev/null 2>&1); code=$?
out=$(printf '%s\n' "$out" | sed 's/\x1b\[[0-9;]*m//g')
{ echo "=== $(date '+%Y-%m-%d %H:%M')  (exit $code)"; echo "$out"; echo; } >> "$LOG/health-check.log"

miss="$LOG/.unreachable"
if printf '%s' "$out" | grep -q "Can't reach the Shield"; then
  # Off or unplugged once is normal; tell you only the second week in a row.
  [ -f "$miss" ] && notify "Shield not reachable" "Two weeks in a row. Is it on, with Network debugging on? Run mac/health-check.command."
  touch "$miss"; exit 0
fi
rm -f "$miss"
if [ "$code" != 0 ]; then
  first=$(printf '%s\n' "$out" | grep -m1 '✘' | sed 's/^ *✘ *//')
  fix=$(printf '%s\n' "$out" | grep -m1 '→' | sed 's/^ *→ *//')
  notify "$code problem(s) found" "$first. $fix"
fi
