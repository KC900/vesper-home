#!/bin/bash
# Reboots the Shield (takes about a minute). Network debugging stays on, so the Mac scripts keep working.
. "$(dirname "$0")/_common.sh"
read -r -p "Reboot the Shield now? Anything playing stops. [y/N] " a
[ "$a" = y ] || [ "$a" = Y ] || { echo "Cancelled."; exit 0; }
A reboot
echo "Rebooting. Give it about a minute."
