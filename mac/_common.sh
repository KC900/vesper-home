#!/bin/bash
# Shared helpers for the Mac versions of the Vesper Home Kit scripts.
# Reads config from ~/.config/vesper-kit/config.env (local, outside iCloud) if present,
# otherwise falls back to windows/config.bat. Backups live in windows/backup.
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT/windows" || exit 1

LOCAL_ENV="$HOME/.config/vesper-kit/config.env"
get() {
  local val=""
  if [ -f "$LOCAL_ENV" ]; then
    val=$(awk -F= -v k="$1" '$1 == k { sub(/^[^=]*=/, ""); gsub(/\r$/, ""); gsub(/^"|"$/, ""); print; exit }' "$LOCAL_ENV")
  fi
  if [ -z "$val" ] && [ -f "$ROOT/windows/config.bat" ]; then
    val=$(sed -n "s/^set \"$1=\(.*\)\"\r*$/\1/p" "$ROOT/windows/config.bat" | head -1)
  fi
  printf '%s' "$val"
}
back() { tr -d '\r' < "$ROOT/windows/backup/$1" 2>/dev/null; }
command -v adb >/dev/null || { echo "ADB is missing: brew install --cask android-platform-tools"; exit 1; }

IP=$(get IP)
[ -n "$IP" ] || { echo "No device address set (check ~/.config/vesper-kit/config.env or windows/config.bat)."; exit 1; }
adb connect "$IP" >/dev/null 2>&1
if ! adb -s "$IP" get-state >/dev/null 2>&1; then
  # Try mDNS auto-discovery in case the router reassigned the Shield's IP.
  found=$(adb mdns services 2>/dev/null | grep -oE '[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+:[0-9]+' | grep -v "^$IP$" | sort -u)
  count=$(printf '%s\n' "$found" | awk 'NF' | wc -l | tr -d ' ')
  if [ "$count" = "1" ]; then
    cand=$(printf '%s\n' "$found" | head -1)
    adb connect "$cand" >/dev/null 2>&1
    if adb -s "$cand" get-state >/dev/null 2>&1; then
      echo "Note: Shield moved from $IP to $cand (auto-discovered via mDNS). Update IP in your config."
      IP="$cand"
    fi
  fi
fi
adb -s "$IP" get-state >/dev/null 2>&1 || {
  echo "Can't reach the Shield at $IP. Is it on, with Network debugging on?"
  [ -n "$found" ] && echo "Found on network: $(printf '%s ' $found)"
  exit 1
}
A() { adb -s "$IP" "$@"; }
# put a setting back to a backed-up value, or delete it if it was unset ("null")
restore() { if [ -z "$3" ] || [ "$3" = null ]; then A shell settings delete "$1" "$2"; else A shell settings put "$1" "$2" "$3"; fi; }
