#!/bin/bash
# Undo apps-off: switches the apps in unused-apps.txt back on, with their data as it was.
# Double-clicked, it lists the ones that are off and asks which to bring back (Enter = all).
M="$(cd "$(dirname "$0")" && pwd)"
. "$M/_common.sh"
off=$(A shell pm list packages -d | tr -d '\r')
pkgs=(); names=()
while read -r pkg name; do
  case "$pkg" in ''|'#'*) continue;; esac
  grep -qx "package:$pkg" <<<"$off" && { pkgs+=("$pkg"); names+=("$name"); }
done < "$M/unused-apps.txt"
[ ${#pkgs[@]} = 0 ] && { echo "None of the apps in unused-apps.txt is switched off."; exit 0; }
pick=""
if [ -t 0 ]; then
  for i in "${!pkgs[@]}"; do echo "  $((i + 1)). ${names[$i]}"; done
  read -r -p "Which should come back? Numbers with spaces between them, or Enter for all: " pick
fi
[ -z "$pick" ] && pick=$(seq 1 ${#pkgs[@]})
for i in $pick; do
  case "$i" in ''|*[!0-9]*) continue;; esac
  p=${pkgs[$((i - 1))]}; [ -n "$p" ] || continue
  A shell pm enable "$p" </dev/null >/dev/null && echo "  ✔ ${names[$((i - 1))]} is back"
done
