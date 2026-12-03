#!/bin/bash
# Put the original home screen back, then remove Vesper Home.
"$(dirname "$0")/use-original-home.command" || exit 1
. "$(dirname "$0")/_common.sh"
A uninstall com.vesper.home && echo "Vesper Home removed."
