#!/bin/bash
# Undo install-vesper: original home screen, Home button and accessibility settings.
. "$(dirname "$0")/_common.sh"
A shell pm enable com.google.android.tvlauncher >/dev/null 2>&1
H=$(back home.txt); [ -n "$H" ] && A shell cmd package set-home-activity "$H"
restore secure enabled_accessibility_services "$(back a11y-services.txt)"
restore secure accessibility_enabled "$(back a11y-enabled.txt)"
A shell input keyevent KEYCODE_HOME
echo "Back on the original home screen. Vesper is still installed; use-vesper-home.command switches back."
