#!/bin/bash
# Builds VesperHome.apk from launcher/, copies it to windows/VesperHome.apk,
# installs it on the Shield, grants permissions, and pushes config securely via ConfigReceiver.
set -e
M="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$M/.." && pwd)"

echo "Building VesperHome.apk…"
"$ROOT/launcher/build.sh"
cp "$ROOT/launcher/build/VesperHome.apk" "$ROOT/windows/VesperHome.apk"

. "$M/_common.sh"

P=com.vesper.home
echo "Installing on $IP…"
A install -r -g "$ROOT/windows/VesperHome.apk"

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
A shell settings put secure enabled_accessibility_services "$P/$P.HomeButtonService"
A shell settings put secure accessibility_enabled 1
# The HOME intent, not "am start -n": an explicit start makes a second, ordinary copy of Home.
A shell am start -a android.intent.action.MAIN -c android.intent.category.HOME -p "$P" >/dev/null
echo "Done. Vesper Home is built, installed, and running."
