#!/bin/bash
# Signs a zip-aligned APK:  launcher/sign.sh <in.apk> <out.apk>
#
# Which key signs it:
#  - KEYSTORE=/path/to.keystore (with KEYSTORE_PASS): that one key. For special cases only.
#  - The maintainer's release key, if $VESPER_SIGNING (default ~/.config/vesper-kit/signing) holds release.jks,
#    lineage.bin and signing.env (made once by launcher/make-release-key.sh, never in git). The APK is signed with
#    that private key plus the proof that it took over from the old, public upstream key (kit.keystore), using
#    Android's key rotation: Android 9+ installs it as an update over Vesper signed with either key, and once
#    updated, only the private key can update it again.
#  - Anyone else (a fork, a contributor): your own key, launcher/local.keystore, made on first use (never in git).
#    A Vesper signed with another key must then be uninstalled once before yours installs.
set -e
cd "$(dirname "$0")"
IN="$1"; OUT="$2"
[ -f "$IN" ] && [ -n "$OUT" ] || { echo "usage: sign.sh <in.apk> <out.apk>"; exit 1; }
if [ -z "$JAVA_HOME" ] && [ -d /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home ]; then
  export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
fi
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
if [ -z "$ANDROID_HOME" ] && [ -z "$ANDROID_SDK_ROOT" ]; then
  if [ -d "$HOME/Library/Android/sdk" ]; then SDK="$HOME/Library/Android/sdk"; else SDK="$HOME/Android/Sdk"; fi
else
  SDK="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"
fi
BT="$SDK/build-tools/${BUILD_TOOLS:-$(ls "$SDK/build-tools" | sort -V | tail -1)}"
SIGNER=("$JAVA" -jar "$BT/lib/apksigner.jar")

LEGACY=kit.keystore; LEGACY_PASS="horizonkit"   # upstream's key: public, kept only as the start of the lineage
SIGN_DIR="${VESPER_SIGNING:-$HOME/.config/vesper-kit/signing}"

if [ -n "$KEYSTORE" ]; then
  "${SIGNER[@]}" sign --ks "$KEYSTORE" --ks-pass "pass:${KEYSTORE_PASS:-$LEGACY_PASS}" --key-pass "pass:${KEYSTORE_PASS:-$LEGACY_PASS}" \
      --out "$OUT" "$IN"
  echo "Signed with $KEYSTORE"
elif [ -f "$SIGN_DIR/release.jks" ] && [ -f "$SIGN_DIR/lineage.bin" ] && [ -f "$SIGN_DIR/signing.env" ]; then
  set -a; . "$SIGN_DIR/signing.env"; set +a          # RELEASE_PASS, read by apksigner from the environment
  "${SIGNER[@]}" sign --ks "$LEGACY" --ks-pass "pass:$LEGACY_PASS" --key-pass "pass:$LEGACY_PASS" \
      --next-signer --ks "$SIGN_DIR/release.jks" --ks-pass env:RELEASE_PASS --key-pass env:RELEASE_PASS \
      --lineage "$SIGN_DIR/lineage.bin" --rotation-min-sdk-version 28 --out "$OUT" "$IN"
  echo "Signed with the release key (rotated from the upstream key)"
else
  LOCAL=local.keystore; LOCAL_PASS=horizon-local
  if [ ! -f "$LOCAL" ]; then
    "${JAVA_HOME:+$JAVA_HOME/bin/}keytool" -genkeypair -keystore "$LOCAL" -storepass "$LOCAL_PASS" -keypass "$LOCAL_PASS" \
        -alias local -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Vesper Home (local build)" >/dev/null 2>&1
  fi
  "${SIGNER[@]}" sign --ks "$LOCAL" --ks-pass "pass:$LOCAL_PASS" --key-pass "pass:$LOCAL_PASS" --out "$OUT" "$IN"
  echo "Signed with your own local key (launcher/local.keystore)"
fi
"${SIGNER[@]}" verify "$OUT"
