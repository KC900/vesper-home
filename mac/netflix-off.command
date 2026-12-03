#!/bin/bash
# Makes the remote's Netflix button do nothing, by switching off the Netflix app (its data is kept).
# NVIDIA's system starts Netflix straight from the button, before any app (Vesper included) sees the
# key, so it can't be caught; with Netflix switched off there's nothing to start. Vesper's Netflix page
# runs on Nuvio and keeps working. Undo: netflix-on.command
. "$(dirname "$0")/_common.sh"
N=com.netflix.ninja
A shell pm list packages "$N" | tr -d '\r' | grep -qx "package:$N" || { echo "Netflix isn't installed, so the button already does nothing."; exit 0; }
front=$(A shell dumpsys activity activities | tr -d '\r' | grep -m1 -E 'mResumedActivity')
A shell pm disable-user --user 0 "$N" >/dev/null || { echo "Couldn't switch off Netflix."; exit 1; }
case "$front" in *"$N"*) A shell input keyevent KEYCODE_HOME;; esac
echo "Netflix is switched off: the Netflix button now does nothing. Undo: netflix-on.command"
