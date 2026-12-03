#!/bin/bash
# Types text into whatever field is selected on the TV (search boxes, addon links, sign-in forms).
# Select the field on the TV first. Plain letters, digits and symbols only: Android can't type é, ë, emoji.
. "$(dirname "$0")/_common.sh"
read -r -p "Hide what you type (for passwords)? [y/N] " h
while :; do
  if [ "$h" = y ] || [ "$h" = Y ]; then read -r -s -p "Text for the TV (empty to stop): " T; echo
  else read -r -p "Text for the TV (empty to stop): " T; fi
  [ -z "$T" ] && break
  if printf '%s' "$T" | LC_ALL=C grep -q '[^ -~]'; then echo "  Can't type accents or emoji over ADB; use plain letters."; continue; fi
  # The TV's shell sees this text: protect every symbol, and spaces become %s for 'input text'.
  E=$(printf '%s' "$T" | sed -e 's/[^A-Za-z0-9 ]/\\&/g' -e 's/ /%s/g')
  A shell input text "$E" </dev/null
  read -r -p "  Typed. Press Enter on the TV too? [y/N] " e
  { [ "$e" = y ] || [ "$e" = Y ]; } && A shell input keyevent KEYCODE_ENTER </dev/null
done
