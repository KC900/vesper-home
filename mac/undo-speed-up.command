#!/bin/bash
# Undo speed-up.command: animations back to the saved values (or Android's normal speed if
# nothing was saved) and Google TV's recommendation service back on.
. "$(dirname "$0")/_common.sh"
restore global window_animation_scale "$(back anim-window.txt)"
restore global transition_animation_scale "$(back anim-transition.txt)"
restore global animator_duration_scale "$(back anim-animator.txt)"
A shell pm enable com.google.android.tvrecommendations >/dev/null 2>&1
echo "Back to how it was."
