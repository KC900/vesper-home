#!/bin/bash
# Installs a prebuilt VesperHome.apk (no JDK or Android SDK needed), backs up your current Home and
# accessibility settings, grants permissions, pushes your config via ConfigReceiver, and sets Vesper as Home.
# Usage: mac/install-vesper.command [/path/to/VesperHome.apk]
set -e
M="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$M/.." && pwd)"

APK=""
if [ -n "$1" ]; then
  APK="$1"
else
  for cand in \
    "$ROOT/windows/VesperHome.apk" \
    "$ROOT/VesperHome.apk" \
    "$ROOT/launcher/build/VesperHome.apk" \
    "$HOME/Downloads/VesperHome.apk"; do
    if [ -f "$cand" ]; then APK="$cand"; break; fi
  done
fi

if [ -z "$APK" ] || [ ! -f "$APK" ]; then
  echo "VesperHome.apk not found."
  echo "Download VesperHome.apk from Releases -> latest and put it in:"
  echo "  $ROOT/windows/VesperHome.apk   (or $ROOT/VesperHome.apk)"
  echo "Or pass its path: mac/install-vesper.command /path/to/VesperHome.apk"
  echo "(To compile from source instead, run mac/build-and-install.command.)"
  exit 1
fi

. "$M/_common.sh"

# Back up original Home and accessibility settings before making any device changes.
backup_home_and_a11y

P="$VESPER_PKG"
echo "Installing $(basename "$APK") on $IP…"
A install -r -g "$APK"

A shell pm grant "$P" android.permission.READ_EXTERNAL_STORAGE >/dev/null 2>&1 || true
A shell pm grant "$P" android.permission.RECORD_AUDIO >/dev/null 2>&1 || true
A shell pm grant "$P" com.android.providers.tv.permission.READ_EPG_DATA >/dev/null 2>&1 || true
A shell pm grant "$P" android.permission.READ_TV_LISTINGS >/dev/null 2>&1 || true
A shell pm grant "$P" android.permission.DUMP >/dev/null 2>&1 || true
A shell appops set "$P" GET_USAGE_STATS allow >/dev/null 2>&1 || true

# Push config through the DUMP-protected ConfigReceiver
args=()
NAME=$(get NAME);       [ -n "$NAME" ]       && args+=(--es name "$NAME")
TMDB=$(get TMDB_KEY);   [ -n "$TMDB" ]       && args+=(--es tmdb "$TMDB")
LIVETV=$(get LIVETV);   [ -n "$LIVETV" ]     && args+=(--es livetv "$LIVETV")
NID=$(get NEXTDNS_ID);  [ -n "$NID" ]        && args+=(--es nextdns_id "$NID")
NKEY=$(get NEXTDNS_KEY);[ -n "$NKEY" ]       && args+=(--es nextdns_key "$NKEY")
if [ ${#args[@]} -gt 0 ]; then
  A shell am broadcast -n "$P/.ConfigReceiver" "${args[@]}" >/dev/null
fi

A shell cmd package set-home-activity "$P/.HomeActivity" >/dev/null
a11y_enable_vesper
# The HOME intent, not "am start -n": an explicit start makes a second, ordinary copy of Home.
A shell am start -a android.intent.action.MAIN -c android.intent.category.HOME -p "$P" >/dev/null
echo "Done. Vesper Home is installed and running."
echo "To go back to your original home screen any time, run mac/use-original-home.command."
