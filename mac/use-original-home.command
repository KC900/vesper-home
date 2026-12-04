#!/bin/bash
# Undo install-vesper: original home screen and Home button (keeps any other accessibility services intact).
set -e
. "$(dirname "$0")/_common.sh"
A shell pm enable com.google.android.tvlauncher >/dev/null 2>&1 || true
A shell pm enable com.google.android.apps.tv.launcherx >/dev/null 2>&1 || true
H=$(back home.txt)
if [ -n "$H" ]; then
  A shell cmd package set-home-activity "$H" >/dev/null
else
  echo "Note: no saved home.txt backup found; falling back to stock Android TV launcher."
  A shell cmd package set-home-activity com.google.android.tvlauncher/.MainActivity >/dev/null 2>&1 \
    || A shell cmd package set-home-activity com.google.android.apps.tv.launcherx/.home.HomeActivity >/dev/null 2>&1 \
    || { echo "Error: couldn't restore a stock Home activity."; exit 1; }
fi
a11y_disable_vesper
A shell input keyevent KEYCODE_HOME
echo "Back on the original home screen. Vesper is still installed; use-vesper-home.command switches back."
