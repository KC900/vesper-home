#!/bin/bash
# Maintainers only, once: makes your private release key for Vesper Home.
# Everything goes to $VESPER_SIGNING (default ~/.config/vesper-kit/signing), never git.
#   release.jks   your private key (random password)
#   signing.env   that password (RELEASE_PASS), readable only by you
# Back these two files up (a password manager or an encrypted drive): without them you can no longer ship
# updates that install over your releases. For GitHub releases, add them as repository secrets (see README).
set -e
cd "$(dirname "$0")"
D="${VESPER_SIGNING:-$HOME/.config/vesper-kit/signing}"
if [ -f "$D/release.jks" ]; then echo "A release key already exists in $D; nothing changed."; exit 0; fi
if [ -z "$JAVA_HOME" ] && [ -d /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home ]; then
  export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
fi
JBIN="${JAVA_HOME:+$JAVA_HOME/bin/}"
umask 077
mkdir -p "$D"
RELEASE_PASS="$(openssl rand -base64 30 | tr -d '/+=\n' | cut -c1-32)"
export RELEASE_PASS
printf 'RELEASE_PASS=%s\n' "$RELEASE_PASS" > "$D/signing.env"
"${JBIN}keytool" -genkeypair -keystore "$D/release.jks" -storetype PKCS12 -storepass:env RELEASE_PASS -keypass:env RELEASE_PASS \
    -alias release -keyalg RSA -keysize 4096 -validity 20000 -dname "CN=Vesper Home release" >/dev/null 2>&1
echo "Release key made in $D (release.jks, signing.env). Back these up."
