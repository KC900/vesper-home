#!/bin/bash
# Turns off the weekly automatic health check (undo of weekly-check-on.command) and removes its
# copy in ~/Library/Application Support/VesperKit. The log stays in ~/Library/Logs/VesperKit.
L=com.vesperkit.weekly-check
launchctl bootout "gui/$(id -u)/$L" 2>/dev/null
rm -f "$HOME/Library/LaunchAgents/$L.plist"
rm -rf "$HOME/Library/Application Support/VesperKit"
echo "Weekly check is off."
