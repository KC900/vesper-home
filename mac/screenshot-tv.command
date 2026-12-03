#!/bin/bash
# Saves a screenshot of what's on the TV to your Desktop and opens it.
# (Protected video in apps like Netflix shows up black; that's the app's choice.)
. "$(dirname "$0")/_common.sh"
f="$HOME/Desktop/TV screenshot $(date '+%Y-%m-%d at %H.%M.%S').png"
A exec-out screencap -p > "$f" && [ -s "$f" ] && open "$f" && echo "Saved: $f"
