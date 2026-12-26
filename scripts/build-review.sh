#!/usr/bin/env bash
# Disposable side-by-side review APK. Never uses or publishes the release key.
set -euo pipefail
cd "$(dirname "$0")/.."
REVIEW_BUILD=1 bash scripts/build-sdk.sh
keydir=$(mktemp -d "${TMPDIR:-/tmp}/sky-review.XXXXXX")
trap 'rm -rf "$keydir"' EXIT
chmod 700 "$keydir"
# One-off testing certificate only; changing this certificate requires uninstalling
# the previous side-by-side review build, never the official application.
openssl rand -hex 24 > "$keydir/pass"; chmod 600 "$keydir/pass"
keytool -genkeypair -keystore "$keydir/review.p12" -storetype PKCS12 -storepass:file "$keydir/pass" \
  -alias review -dname "CN=SkyBloom Review" -keyalg RSA -keysize 2048 -validity 365 >/dev/null 2>&1
bt="$ANDROID_HOME/build-tools/35.0.0"
version=$(awk -F'"' '/versionName / {print $2}' app/build.gradle)
[[ -n "$version" ]]
apk="out/SkyBloom-${version}-review.apk"
"$bt/apksigner" sign --ks "$keydir/review.p12" --ks-key-alias review --ks-pass file:"$keydir/pass" \
  --out "$apk" out/review-unsigned.apk
"$bt/apksigner" verify --verbose --print-certs "$apk"
"$bt/aapt2" dump badging "$apk" | grep -E '^package:|^application-label:'
