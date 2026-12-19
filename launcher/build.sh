#!/bin/bash
# Builds VesperHome.apk without Gradle.
# Needs: JDK 17+, Python 3.8+, and the Android SDK (build-tools 30+ and platform android-30).
#   ANDROID_HOME   path to the Android SDK            (default: ~/Android/Sdk)
#   BUILD_TOOLS    build-tools version to use         (default: newest installed)
#   VERSION_NAME   e.g. 1.2.3 (default: versionName in AndroidManifest.xml); the build number follows (102030)
#   Signing: see sign.sh (your release key, or your own local key)
set -e
cd "$(dirname "$0")"
if [ -z "$JAVA_HOME" ] && [ -d /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home ]; then
  export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
  export PATH="$JAVA_HOME/bin:$PATH"
fi
if [ -z "$ANDROID_HOME" ] && [ -z "$ANDROID_SDK_ROOT" ]; then
  if [ -d "$HOME/Library/Android/sdk" ]; then SDK="$HOME/Library/Android/sdk"
  else SDK="$HOME/Android/Sdk"; fi
else
  SDK="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"
fi
BTV="${BUILD_TOOLS:-$(ls "$SDK/build-tools" | sort -V | tail -1)}"
BT="$SDK/build-tools/$BTV"
JAR="$SDK/platforms/android-30/android.jar"
[ -f "$JAR" ] || JAR="$(ls -d "$SDK"/platforms/android-3*/android.jar | sort -V | tail -1)"
VN="${VERSION_NAME:-$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml)}"
# Build number from the version, so every machine and CI build of a version gets the same number:
#   1.2.3 -> 102030, and a test build 1.4.0-beta.N -> 103990 + N (N = 1-9), just below its release (104000).
# Test builds past beta.9 keep 103999: adb install -r takes the same number, and the release stays above them.
# Until 1.3.3 it was 1.2.3 -> 10203, and the first 1.4.0 test build went out as 10400: x10 keeps every new
# number above those, so Android (and the 1-click updater) takes the next build as an update.
IFS=. read -r V_MA V_MI V_PA <<<"$VN"; V_PA="${V_PA%%[!0-9]*}"
V_CORE=$(( (10#${V_MA:-0} * 10000 + 10#${V_MI:-0} * 100 + 10#${V_PA:-0}) * 10 ))
case "$VN" in
  *-*) V_PRE="${VN##*[!0-9]}"; V_PRE=$(( 10#${V_PRE:-1} )); [ "$V_PRE" -ge 1 ] || V_PRE=1; [ "$V_PRE" -le 9 ] || V_PRE=9
       V_CORE=$(( V_CORE - 10 + V_PRE )) ;;
esac
VC="${VERSION_CODE:-$V_CORE}"
echo "SDK: $SDK  build-tools: $BTV  platform: $JAR"
# On-screen text first: a broken placeholder in any language can crash a screen, so it stops the build here.
python3 strings_check.py
rm -rf build && mkdir -p build/res build/classes build/dex
# The licences travel with the app (GPL-3.0 and the font's OFL): the files of the source, copied at each build,
# so there's one copy of each to keep up to date. The font's licence is in assets/licenses already.
mkdir -p build/assets && cp -R assets/. build/assets/ && mkdir -p build/assets/licenses
cp ../LICENSE ../NOTICE build/assets/licenses/
"$BT/aapt2" compile --dir res -o build/res/res.zip
# A language goes into the app only once it's listed in translations/OFFERED (two reviews reconciled, seen on a TV).
LANG_FLATS=()
OFFERED_LANGS=$(python3 strings_check.py --offered)
for L in $OFFERED_LANGS; do
  "$BT/aapt2" compile "translations/values-$L/strings.xml" -o build/res/
  LANG_FLATS+=("build/res/values-${L}_strings.arsc.flat")
done
"$BT/aapt2" link -I "$JAR" -A build/assets --manifest AndroidManifest.xml -o build/base.apk build/res/res.zip ${LANG_FLATS[@]+"${LANG_FLATS[@]}"} \
    --java build/gen --min-sdk-version 26 --target-sdk-version 35 --version-code "$VC" --version-name "$VN" --replace-version --auto-add-overlay
# The built app must hold exactly the offered languages, whatever kind of resource brought one in, each with every text.
"$BT/aapt2" dump badging build/base.apk > build/res/badging.txt
"$BT/aapt2" dump resources build/base.apk > build/res/resources.txt
python3 strings_check.py --apk build/res/badging.txt build/res/resources.txt
LAMBDA="$BT/core-lambda-stubs.jar"
javac -nowarn -Xlint:-options -source 8 -target 8 -encoding UTF-8 -bootclasspath "$JAR" -classpath "$JAR:$LAMBDA" \
    -d build/classes $(find src build/gen -name '*.java')
python3 strip_mp.py build/classes
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 26 --lib "$JAR" --output build/dex $(find build/classes -name '*.class')
cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q -j ../unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk
"$(pwd)/sign.sh" build/aligned.apk build/VesperHome.apk
# The finished app holds the licences, word for word (Codex's GPL review, 19 Dec)
python3 - build/VesperHome.apk <<'PY'
import sys, zipfile
apk = zipfile.ZipFile(sys.argv[1])
for entry, source in (("assets/licenses/LICENSE", "../LICENSE"), ("assets/licenses/NOTICE", "../NOTICE"),
                      ("assets/licenses/OFL-Manrope.txt", "assets/licenses/OFL-Manrope.txt")):
    if entry not in apk.namelist() or apk.read(entry) != open(source, "rb").read():
        sys.exit("The app's " + entry + " is missing or differs from " + source)
print("Licences in the app: LICENSE, NOTICE, OFL-Manrope.txt")
PY
ls -la build/VesperHome.apk
