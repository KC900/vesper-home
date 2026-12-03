#!/bin/bash
# Restarts Vesper Home (frees its memory, reloads rows) and shows the home screen on the TV.
# Android switches off a force-stopped app's accessibility service, and won't start it again until
# the app has been opened, so: stop, open Vesper, then switch the Home button service back on and check it runs.
. "$(dirname "$0")/_common.sh"
P=com.vesper.home
S=$P/$P.HomeButtonService
A shell am force-stop $P
sleep 2
A shell input keyevent KEYCODE_HOME
sleep 3
for try in 1 2 3; do
  A shell settings put secure enabled_accessibility_services "''"
  A shell settings put secure enabled_accessibility_services $S
  A shell settings put secure accessibility_enabled 1
  sleep 2
  A shell dumpsys accessibility </dev/null | grep -q "Bound services:{Service" && break
done
if A shell dumpsys accessibility </dev/null | grep -q "Bound services:{Service"; then echo "Vesper restarted."
else echo "Vesper restarted, but the Home button service isn't running: double-click use-vesper-home.command"; fi
