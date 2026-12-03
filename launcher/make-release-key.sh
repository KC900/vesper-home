#!/bin/bash
# Maintainers only, once: makes your private release key and the proof that it takes over from the old, public
# upstream key (kit.keystore). Everything goes to $VESPER_SIGNING (default ~/.config/vesper-kit/signing), never git.
#   release.jks   your private key (random password)
#   signing.env   that password (RELEASE_PASS), readable only by you
#   lineage.bin   the signed handover from kit.keystore to release.jks (Android key rotation)
# Back these three files up (a password manager or an encrypted drive): without them you can no longer ship
# updates that install over your releases. For GitHub releases, add them as repository secrets (see README).
set -e
cd "$(dirname "$0")"
D="${VESPER_SIGNING:-$HOME/.config/vesper-kit/signing}"
if [ -f "$D/release.jks" ]; then echo "A release key already exists in $D; nothing changed."; exit 0; fi
if [ -z "$JAVA_HOME" ] && [ -d /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home ]; then
  export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
fi
JBIN="${JAVA_HOME:+$JAVA_HOME/bin/}"
if [ -z "$ANDROID_HOME" ] && [ -z "$ANDROID_SDK_ROOT" ]; then
  if [ -d "$HOME/Library/Android/sdk" ]; then SDK="$HOME/Library/Android/sdk"; else SDK="$HOME/Android/Sdk"; fi
else
  SDK="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"
fi
BT="$SDK/build-tools/${BUILD_TOOLS:-$(ls "$SDK/build-tools" | sort -V | tail -1)}"
LEGACY_PASS="$(sed -n 's/^LEGACY=kit.keystore; LEGACY_PASS="\([^"]*\)".*/\1/p' sign.sh)"
umask 077
mkdir -p "$D"
RELEASE_PASS="$(openssl rand -base64 30 | tr -d '/+=\n' | cut -c1-32)"
export RELEASE_PASS
printf 'RELEASE_PASS=%s\n' "$RELEASE_PASS" > "$D/signing.env"
"${JBIN}keytool" -genkeypair -keystore "$D/release.jks" -storetype PKCS12 -storepass:env RELEASE_PASS -keypass:env RELEASE_PASS \
    -alias release -keyalg RSA -keysize 4096 -validity 20000 -dname "CN=Vesper Home release" >/dev/null 2>&1
"${JBIN}java" -jar "$BT/lib/apksigner.jar" rotate --out "$D/lineage.bin" \
    --old-signer --ks kit.keystore --ks-pass "pass:$LEGACY_PASS" --key-pass "pass:$LEGACY_PASS" \
    --new-signer --ks "$D/release.jks" --ks-pass env:RELEASE_PASS --key-pass env:RELEASE_PASS
echo "Release key made in $D (release.jks, signing.env, lineage.bin). Back these up."
