#!/bin/bash
# Faster menus: animations at half speed, and Google TV's recommendation service off
# (only Google's own home screen uses it). Saves the current values first. Undo: undo-speed-up.command
set -e
. "$(dirname "$0")/_common.sh"
backup_setting "anim-window.txt" global window_animation_scale
backup_setting "anim-transition.txt" global transition_animation_scale
backup_setting "anim-animator.txt" global animator_duration_scale
A shell settings put global window_animation_scale 0.5
A shell settings put global transition_animation_scale 0.5
A shell settings put global animator_duration_scale 0.5
A shell pm disable-user --user 0 com.google.android.tvrecommendations >/dev/null 2>&1 || true
echo "Faster. Undo: undo-speed-up.command"
