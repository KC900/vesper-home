#!/bin/bash
# Moves your keys from windows/config.bat (inside iCloud Drive) to a local-only file
# at ~/.config/vesper-kit/config.env (chmod 600), keeping them out of cloud sync.
set -e
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="$ROOT/windows/config.bat"
DEST_DIR="$HOME/.config/vesper-kit"
DEST="$DEST_DIR/config.env"

[ -f "$SRC" ] || { echo "No windows/config.bat found to migrate."; exit 1; }
mkdir -p "$DEST_DIR"
chmod 700 "$DEST_DIR"

{
  echo "# Vesper Home Kit local config (kept outside iCloud Drive)"
  sed -n 's/^set "\([^=]*\)=\(.*\)"\r*$/\1="\2"/p' "$SRC"
} > "$DEST"
chmod 600 "$DEST"

echo "Saved local config to $DEST (permissions 600)."
if [ -t 0 ]; then
  read -r -p "Remove windows/config.bat from iCloud Drive now? [y/N] " a
  if [ "$a" = y ] || [ "$a" = Y ]; then
    rm -f "$SRC"
    echo "Removed windows/config.bat. All mac/*.command scripts now read $DEST."
  else
    echo "Kept windows/config.bat. Mac scripts will prefer $DEST automatically."
  fi
fi
