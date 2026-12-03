#!/bin/bash
# Switches off the apps listed in unused-apps.txt: they leave the app list and stop running in the
# background. Nothing is uninstalled and their data is kept. Edit unused-apps.txt to change the list.
# Undo: apps-on.command (all of them, or only the ones you pick)
M="$(cd "$(dirname "$0")" && pwd)"
. "$M/_common.sh"
installed=$(A shell pm list packages | tr -d '\r')
off=$(A shell pm list packages -d | tr -d '\r')
front=$(A shell dumpsys activity activities | tr -d '\r' | grep -m1 mResumedActivity)
n=0
while read -r pkg name; do
  case "$pkg" in ''|'#'*) continue;; esac
  grep -qx "package:$pkg" <<<"$installed" || continue
  if grep -qx "package:$pkg" <<<"$off"; then echo "  · $name: already off"; continue; fi
  case "$front" in *" $pkg/"*) A shell input keyevent KEYCODE_HOME </dev/null;; esac
  if A shell pm disable-user --user 0 "$pkg" </dev/null >/dev/null 2>&1; then echo "  ✔ $name: off"; n=$((n + 1))
  else echo "  ✘ $name: couldn't switch it off"; fi
done < "$M/unused-apps.txt"
echo "Switched off $n app(s); their data is kept. Undo: apps-on.command"
