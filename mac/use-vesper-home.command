#!/bin/bash
# Make Vesper Home the home screen again (preserves any other accessibility services).
set -e
. "$(dirname "$0")/_common.sh"
backup_home_and_a11y
A shell cmd package set-home-activity "$VESPER_PKG/.HomeActivity" >/dev/null
a11y_enable_vesper
A shell input keyevent KEYCODE_HOME
echo "Vesper Home is the home screen again."
