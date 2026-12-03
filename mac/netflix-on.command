#!/bin/bash
# Undo netflix-off: switches the Netflix app back on, so the remote's Netflix button opens it again.
. "$(dirname "$0")/_common.sh"
A shell pm enable com.netflix.ninja >/dev/null && echo "Netflix is back, and the Netflix button opens it again."
