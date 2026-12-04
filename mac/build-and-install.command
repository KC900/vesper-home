#!/bin/bash
# Builds VesperHome.apk from launcher/, copies it to windows/VesperHome.apk,
# and installs it on the Shield via mac/install-vesper.command (with backups and safe a11y merging).
set -e
M="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$M/.." && pwd)"

echo "Building VesperHome.apk…"
"$ROOT/launcher/build.sh"
cp "$ROOT/launcher/build/VesperHome.apk" "$ROOT/windows/VesperHome.apk"

exec "$M/install-vesper.command" "$ROOT/windows/VesperHome.apk"
