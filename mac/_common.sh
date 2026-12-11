#!/bin/bash
# Shared helpers for the Mac versions of the Vesper Home Kit scripts.
# Reads config from ~/.config/vesper-kit/config.env (local, outside iCloud) if present,
# otherwise falls back to windows/config.bat. Backups live in windows/backup.
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BACKUP_DIR="$ROOT/windows/backup"
VESPER_PKG="com.vesper.home"
VESPER_A11Y="$VESPER_PKG/$VESPER_PKG.HomeButtonService"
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
back() { [ -f "$BACKUP_DIR/$1" ] && tr -d '\r\n' < "$BACKUP_DIR/$1" 2>/dev/null; }
command -v adb >/dev/null || { echo "ADB is missing: brew install --cask android-platform-tools"; exit 1; }

IP=$(get IP)
[ -n "$IP" ] || { echo "No device address set (check ~/.config/vesper-kit/config.env or windows/config.bat)."; exit 1; }
adb connect "$IP" >/dev/null 2>&1 || true
found=""
if ! adb -s "$IP" get-state >/dev/null 2>&1; then
  # Try mDNS auto-discovery in case the router reassigned the Shield's IP.
  found=$(adb mdns services 2>/dev/null | grep -oE '[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+:[0-9]+' | grep -v "^$IP$" | sort -u || true)
  count=$(printf '%s\n' "$found" | awk 'NF' | wc -l | tr -d ' ')
  if [ "$count" = "1" ]; then
    cand=$(printf '%s\n' "$found" | head -1)
    adb connect "$cand" >/dev/null 2>&1 || true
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

ensure_backup_dir() {
  mkdir -p "$BACKUP_DIR" || { echo "Error: couldn't create backup folder $BACKUP_DIR"; exit 1; }
  [ -w "$BACKUP_DIR" ] || { echo "Error: backup folder $BACKUP_DIR is not writable"; exit 1; }
}

# Save a single value into windows/backup/<file> once (never overwrites an existing valid backup).
write_backup_once() {
  local file="$1" val="$2" target tmp
  ensure_backup_dir
  target="$BACKUP_DIR/$file"
  [ -s "$target" ] && return 0
  [ -n "$val" ] || { echo "Error: empty backup value for $file; aborting before changing settings."; exit 1; }
  tmp="$target.tmp.$$"
  if ! printf '%s\n' "$val" > "$tmp" || [ ! -s "$tmp" ] || ! mv "$tmp" "$target"; then
    rm -f "$tmp"
    echo "Error: couldn't write backup $target; aborting before changing settings."
    exit 1
  fi
}

backup_setting() {
  local file="$1" ns="$2" key="$3" val
  ensure_backup_dir
  [ -s "$BACKUP_DIR/$file" ] && return 0
  val=$(A shell settings get "$ns" "$key" | tr -d '\r\n') || { echo "Error: couldn't read $ns/$key for backup."; exit 1; }
  write_backup_once "$file" "$val"
}

backup_home_and_a11y() {
  ensure_backup_dir
  if [ ! -s "$BACKUP_DIR/home.txt" ]; then
    local cur_home
    cur_home=$(A shell "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -n 1" | tr -d '\r\n') \
      || { echo "Error: couldn't read current Home activity for backup."; exit 1; }
    case "$cur_home" in
      "$VESPER_PKG"/*) ;; # already Vesper — don't record Vesper as the "original" home
      */*) write_backup_once "home.txt" "$cur_home" ;;
      *) echo "Error: unexpected Home activity '$cur_home'; aborting before changing settings."; exit 1 ;;
    esac
  fi
  backup_setting "a11y-services.txt" secure enabled_accessibility_services
  backup_setting "a11y-enabled.txt" secure accessibility_enabled
}

# Return colon-separated accessibility services with only <pkg>'s HomeButtonService removed.
a11y_without() {
  printf '%s' "$1" | tr -d '\r\n' | awk -F: -v full="$2/$2.HomeButtonService" -v short="$2/.HomeButtonService" '
    {
      out = ""
      for (i = 1; i <= NF; i++) {
        gsub(/^[[:space:]]+|[[:space:]]+$/, "", $i)
        if ($i == "" || $i == "null" || $i == full || $i == short) continue
        out = (out == "" ? $i : out ":" $i)
      }
      printf "%s", out
    }'
}

a11y_enable_vesper() {
  local cur rest next
  cur=$(A shell settings get secure enabled_accessibility_services | tr -d '\r\n') || { echo "Error: couldn't read accessibility services."; exit 1; }
  rest=$(a11y_without "$cur" "$VESPER_PKG")
  next="${rest:+$rest:}$VESPER_A11Y"
  # Android 13+: a sideloaded app's accessibility service is a "restricted setting" Android keeps off (Google TV
  # has no way to allow it in App info). Allow it first; older Android has no such op, so its error is ignored.
  A shell appops set "$VESPER_PKG" ACCESS_RESTRICTED_SETTINGS allow >/dev/null 2>&1 || true
  A shell settings put secure enabled_accessibility_services "$next"
  A shell settings put secure accessibility_enabled 1
}

a11y_disable_vesper() {
  local cur rest prev_en
  cur=$(A shell settings get secure enabled_accessibility_services | tr -d '\r\n') || { echo "Error: couldn't read accessibility services."; exit 1; }
  rest=$(a11y_without "$cur" "$VESPER_PKG")
  if [ -n "$rest" ]; then
    A shell settings put secure enabled_accessibility_services "$rest"
  else
    A shell settings delete secure enabled_accessibility_services
    prev_en=$(back a11y-enabled.txt)
    if [ -n "$prev_en" ]; then
      restore secure accessibility_enabled "$prev_en"
    else
      A shell settings put secure accessibility_enabled 0
    fi
  fi
}

# put a setting back to a backed-up value, or delete it if it was unset ("null")
restore() { if [ -z "$3" ] || [ "$3" = null ]; then A shell settings delete "$1" "$2"; else A shell settings put "$1" "$2" "$3"; fi; }
