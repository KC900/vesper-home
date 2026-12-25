#!/bin/bash
# Builds VesperHome.apk and runs every check on it, as GitHub Actions does: the text checks (build.sh runs them
# first) and then the regression checks (launcher/tests). One command, so neither half gets skipped.
# Same settings as build.sh (ANDROID_HOME, BUILD_TOOLS, signing).
set -euo pipefail
cd "$(dirname "$0")"
./build.sh
cd ..
if [ -z "${JAVA_HOME:-}" ] && [ -d /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home ]; then
  export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
  export PATH="$JAVA_HOME/bin:$PATH"
fi
if [ -z "${ANDROID_HOME:-}" ] && [ -z "${ANDROID_SDK_ROOT:-}" ]; then
  if [ -d "$HOME/Library/Android/sdk" ]; then SDK="$HOME/Library/Android/sdk"; else SDK="$HOME/Android/Sdk"; fi
else
  SDK="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"
fi
JAR="$SDK/platforms/android-30/android.jar"
[ -f "$JAR" ] || JAR="$(ls -d "$SDK"/platforms/android-3*/android.jar | sort -V | tail -1)"
rm -rf launcher/build/test-classes && mkdir -p launcher/build/test-classes
javac -nowarn -encoding UTF-8 -cp "launcher/build/classes:$JAR" -d launcher/build/test-classes launcher/tests/RefreshRegression.java
java -Dfile.encoding=UTF-8 -cp "launcher/build/test-classes:launcher/build/classes:$JAR" com.vesper.home.RefreshRegression
python3 launcher/tests/settings_navigation_probe.py
python3 launcher/tests/sleep_timer_probe.py
python3 launcher/tests/title_ids_probe.py
python3 launcher/tests/streaming_rows_probe.py
python3 launcher/tests/settings_pages_probe.py
python3 launcher/tests/shelf_stage_probe.py
python3 launcher/tests/now_playing_probe.py
python3 launcher/tests/vpn_probe.py
python3 launcher/tests/moved_on_probe.py
