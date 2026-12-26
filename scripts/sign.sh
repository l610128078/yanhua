#!/usr/bin/env bash
set -euo pipefail
# Keep the key outside this repository. apksigner prompts for its password.
bt="${ANDROID_HOME:?Set ANDROID_HOME}/build-tools/35.0.0"
input=${1:?Provide an aligned unsigned APK}
key=${2:?Provide private keystore path}
output=${3:?Provide a new output path}
[[ ! -e "$output" ]] || { echo "Output already exists" >&2; exit 1; }
"$bt/apksigner" sign --ks "$key" --ks-key-alias sky --out "$output" "$input"
"$bt/apksigner" verify --verbose --print-certs "$output"
