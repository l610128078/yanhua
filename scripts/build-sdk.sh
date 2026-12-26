#!/usr/bin/env bash
# Offline alternative for the v1.2 project, which has no AAR or Java dependencies.
set -euo pipefail
cd "$(dirname "$0")/.."
sdk=${ANDROID_HOME:?Set ANDROID_HOME}
bt="$sdk/build-tools/35.0.0"
api="$sdk/platforms/android-35/android.jar"
src=app/src/main
mkdir -p out
dir=$(mktemp -d "$PWD/out/sdk.XXXXXX")
trap 'rm -rf "$dir"' EXIT
mkdir "$dir/classes"
version=$(awk -F'"' '/versionName / {print $2}' app/build.gradle)
code=$(awk '/versionCode / {print $2}' app/build.gradle)
[[ "$code" =~ ^[0-9]+$ && -n "$version" ]]
sed "s/<manifest /<manifest package=\"cn.sky.bloom\" android:versionName=\"$version\" android:versionCode=\"$code\" /" "$src/AndroidManifest.xml" > "$dir/AndroidManifest.xml"
"$bt/aapt2" compile --dir "$src/res" -o "$dir/res.zip"
"$bt/aapt2" link -I "$api" --manifest "$dir/AndroidManifest.xml" --min-sdk-version 29 --target-sdk-version 35 -A "$src/assets" -o "$dir/raw.apk" "$dir/res.zip"
compiler=(javac -source 8 -target 8 -encoding UTF-8)
if [[ -n "${ECJ_JAR:-}" ]]; then compiler=(java -jar "$ECJ_JAR" -8 -encoding UTF-8 -nowarn); fi
"${compiler[@]}" -proc:none -bootclasspath "$api:$bt/core-lambda-stubs.jar" -d "$dir/classes" "$src"/java/cn/sky/bloom/*.java
"$bt/d8" --lib "$api" --min-api 29 --output "$dir" "$dir"/classes/cn/sky/bloom/*.class
zip -qj "$dir/raw.apk" "$dir/classes.dex"
"$bt/zipalign" -f 4 "$dir/raw.apk" out/unsigned.apk
echo "out/unsigned.apk"
