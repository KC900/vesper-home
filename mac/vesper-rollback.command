#!/bin/bash
# Puts an earlier Vesper Home back on the Shield without losing your settings, watchlist or dock order.
# Android refuses to install a lower build number over a higher one, so this rebuilds the launcher
# source of an earlier commit with a build number one above what is installed, then installs that.
#   mac/vesper-rollback.command            last commit on this branch
#   mac/vesper-rollback.command <ref>      any commit, tag or branch from the rename to Vesper onward
# Commits from before the rename build the old com.horizon.home app, a different app, so they are refused.
set -e
M="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$M/.." && pwd)"
REF=${1:-HEAD}
cd "$ROOT"
git rev-parse --verify "$REF^{commit}" >/dev/null 2>&1 || { echo "No commit called '$REF'."; exit 1; }
pkg=$(git show "$REF:launcher/AndroidManifest.xml" 2>/dev/null | sed -n 's/.*package="\([^"]*\)".*/\1/p' | head -1)
[ "$pkg" = "com.vesper.home" ] || { echo "'$REF' is from before the rename to Vesper (it builds ${pkg:-something else}), so it can't go back on as Vesper. Pick a commit from the rename onward."; exit 1; }
. "$M/_common.sh"
P=com.vesper.home
have=$(A shell dumpsys package $P | tr -d '\r' | sed -n 's/.*versionCode=\([0-9]*\).*/\1/p' | head -1)
name=$(git show "$REF:launcher/AndroidManifest.xml" | sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p')
next=$(( ${have:-0} + 1 ))
echo "Installed: build ${have:-?}. Rebuilding $name from $(git rev-parse --short "$REF") as build $next…"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
# -C: _common.sh has moved into windows/, and git archive paths are relative to the current folder
git -C "$ROOT" archive "$REF" launcher | tar -x -C "$tmp"
VERSION_CODE=$next VERSION_NAME="$name" "$tmp/launcher/build.sh" >/dev/null
# Sign it the way this checkout signs (your release key), so Android takes it as an update of the installed Vesper
# even when that older source still signed with the old upstream key.
"$ROOT/launcher/sign.sh" "$tmp/launcher/build/VesperHome.apk" "$tmp/VesperHome.apk" >/dev/null
A install -r -g "$tmp/VesperHome.apk"
A shell pm grant $P android.permission.DUMP >/dev/null 2>&1 || true
A shell input keyevent KEYCODE_HOME </dev/null
echo "Done: Vesper Home $name is back (build $next)."
