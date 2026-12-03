#!/bin/bash
# Turns on the weekly automatic health check: every Sunday at 10:00 (or when the Mac next wakes),
# with a notification only when something needs attention. Undo: weekly-check-off.command
# macOS doesn't let background jobs read iCloud Drive, so this copies the check to
# ~/Library/Application Support/VesperKit with only the Shield's address (no keys).
# Run it again after the kit's scripts change or the Shield gets a new address.
cd "$(dirname "$0")" || exit 1
L=com.vesperkit.weekly-check
H="$HOME/Library/Application Support/VesperKit"
P="$HOME/Library/LaunchAgents/$L.plist"
mkdir -p "$H" "$HOME/Library/LaunchAgents" "$HOME/Library/Logs/VesperKit"
cp health-check.command weekly-check.sh "$H/" && chmod +x "$H/health-check.command" "$H/weekly-check.sh"
LOCAL_ENV="$HOME/.config/vesper-kit/config.env"
IP=""
if [ -f "$LOCAL_ENV" ]; then
  IP=$(awk -F= '$1 == "IP" { sub(/^[^=]*=/, ""); gsub(/\r$/, ""); gsub(/^"|"$/, ""); print; exit }' "$LOCAL_ENV")
fi
[ -n "$IP" ] || IP=$(sed -n 's/^set "IP=\(.*\)"\r*$/\1/p' ../windows/config.bat 2>/dev/null | head -1)
printf '%s\n' "$IP" > "$H/ip"
cat > "$P" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>Label</key><string>$L</string>
  <key>ProgramArguments</key>
  <array><string>/bin/bash</string><string>$H/weekly-check.sh</string></array>
  <key>StartCalendarInterval</key>
  <dict><key>Weekday</key><integer>0</integer><key>Hour</key><integer>10</integer><key>Minute</key><integer>0</integer></dict>
  <key>StandardOutPath</key><string>$HOME/Library/Logs/VesperKit/launchd.log</string>
  <key>StandardErrorPath</key><string>$HOME/Library/Logs/VesperKit/launchd.log</string>
</dict>
</plist>
EOF
launchctl bootout "gui/$(id -u)/$L" 2>/dev/null
launchctl bootstrap "gui/$(id -u)" "$P" && /bin/bash "$H/weekly-check.sh" --test && echo "Weekly check is on: Sundays at 10:00. Log: ~/Library/Logs/VesperKit/health-check.log"
