#!/bin/bash
# Builds a separate temporary instrumentation APK; does not install or contact a device.
set -euo pipefail
TASK_ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
TEST_ROOT="$TASK_ROOT/tests/runtime"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
BT="$SDK/build-tools/${BUILD_TOOLS:-34.0.0}"
JAR="$SDK/platforms/android-30/android.jar"
JDK="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
OUT="${RUNTIME_TEST_BUILD_DIR:-/tmp/vesper-runtime-tests}"
mkdir -p "$OUT/classes" "$OUT/dex"
OUT="$(cd "$OUT" && pwd)"   # sign.sh runs from launcher/, so paths must be absolute
"$BT/aapt2" link -I "$JAR" --manifest "$TEST_ROOT/AndroidManifest.xml" -o "$OUT/base.apk" --min-sdk-version 26 --target-sdk-version 35
"$JDK/bin/javac" -nowarn -Xlint:-options -source 8 -target 8 -encoding UTF-8 -bootclasspath "$JAR" -classpath "$JAR:$BT/core-lambda-stubs.jar" -d "$OUT/classes" "$TEST_ROOT/RefreshRuntimeInstrumentation.java"
"$JDK/bin/java" -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 26 --lib "$JAR" --output "$OUT/dex" "$OUT/classes/com/vesper/home/runtime/tests/"*.class
cp "$OUT/base.apk" "$OUT/unsigned.apk"
(cd "$OUT/dex" && zip -q -j "$OUT/unsigned.apk" classes.dex)
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
# Same key as the launcher builds on this machine (release key, or a fork's local.keystore): Android only
# runs instrumentation whose signature matches the app it tests.
JAVA_HOME="$JDK" "$TASK_ROOT/sign.sh" "$OUT/aligned.apk" "$OUT/VesperRuntimeTests.apk"
"$JDK/bin/java" -jar "$BT/lib/apksigner.jar" verify "$OUT/VesperRuntimeTests.apk"
echo "$OUT/VesperRuntimeTests.apk"
