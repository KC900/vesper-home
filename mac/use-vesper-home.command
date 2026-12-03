#!/bin/bash
# Make Vesper Home the home screen again.
. "$(dirname "$0")/_common.sh"
P=com.vesper.home
A shell cmd package set-home-activity $P/.HomeActivity
A shell settings put secure enabled_accessibility_services $P/$P.HomeButtonService
A shell settings put secure accessibility_enabled 1
A shell input keyevent KEYCODE_HOME
echo "Vesper Home is the home screen again."
