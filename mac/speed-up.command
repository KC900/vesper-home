#!/bin/bash
# Faster menus: animations at half speed, and Google TV's recommendation service off
# (only Google's own home screen uses it). Saves the current values first. Undo: undo-speed-up.command
. "$(dirname "$0")/_common.sh"
save() { [ -f "backup/$1" ] || A shell settings get global "$2" | tr -d '\r' | sed 's/$/\r/' > "backup/$1"; }
save anim-window.txt window_animation_scale
save anim-transition.txt transition_animation_scale
save anim-animator.txt animator_duration_scale
A shell settings put global window_animation_scale 0.5
A shell settings put global transition_animation_scale 0.5
A shell settings put global animator_duration_scale 0.5
A shell pm disable-user --user 0 com.google.android.tvrecommendations >/dev/null 2>&1
echo "Faster. Undo: undo-speed-up.command"
