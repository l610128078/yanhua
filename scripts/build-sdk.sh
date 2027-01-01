#!/usr/bin/env bash
# Offline alternative for the project, which has no AAR or Java dependencies.
set -euo pipefail
cd "$(dirname "$0")/.."
sdk=${ANDROID_HOME:?Set ANDROID_HOME}
bt="$sdk/build-tools/35.0.0"
api="$sdk/platforms/android-35/android.jar"
src=app/src/main
mkdir -p out
dir=$(mktemp -d "$PWD/out/sdk.XXXXXX")
trap 'rm -rf "$dir"' EXIT
mkdir "$dir/classes" "$dir/assets"
cp -a "$src/assets/." "$dir/assets/"
cp CHANGELOG.md "$dir/assets/changelog.md"
version=$(awk -F'"' '/versionName / {print $2}' app/build.gradle)
code=$(awk '/versionCode / {print $2}' app/build.gradle)
[[ "$code" =~ ^[0-9]+$ && -n "$version" ]]
package=cn.sky.bloom
if [[ "${REVIEW_BUILD:-0}" == 1 ]]; then package=cn.sky.bloom.review;version="$version-review"; fi
if [[ "${GARDEN_REVIEW_BUILD:-0}" == 1 ]]; then package=cn.sky.bloom.review.garden.next;version="1.14.22-garden.9-arc";code=9;fi
sed "s/<manifest /<manifest package=\"$package\" android:versionName=\"$version\" android:versionCode=\"$code\" /" "$src/AndroidManifest.xml" > "$dir/AndroidManifest.xml"
if [[ "${REVIEW_BUILD:-0}" == 1 ]]; then
  sed -i 's/android:label="天幕烟花"/android:label="天幕烟花验收版"/;s/cn.sky.bloom.update"/cn.sky.bloom.review.update"/;/android.app.shortcuts/d' "$dir/AndroidManifest.xml"
fi
if [[ "${GARDEN_REVIEW_BUILD:-0}" == 1 ]]; then
  sed -i 's/android:label="天幕烟花"/android:label="天幕烟花园博园测试版"/;s/cn.sky.bloom.update"/cn.sky.bloom.review.garden.next.update"/;/android.app.shortcuts/d' "$dir/AndroidManifest.xml"
fi
"$bt/aapt2" compile --dir "$src/res" -o "$dir/res.zip"
"$bt/aapt2" link -I "$api" --manifest "$dir/AndroidManifest.xml" --min-sdk-version 29 --target-sdk-version 35 -A "$dir/assets" -o "$dir/raw.apk" "$dir/res.zip"
compiler=(javac -source 8 -target 8 -encoding UTF-8)
if [[ -n "${ECJ_JAR:-}" ]]; then compiler=(java -jar "$ECJ_JAR" -8 -encoding UTF-8 -nowarn); fi
"${compiler[@]}" -proc:none -bootclasspath "$api:$bt/core-lambda-stubs.jar" -d "$dir/classes" "$src"/java/cn/sky/bloom/*.java
"$bt/d8" --lib "$api" --min-api 29 --output "$dir" "$dir"/classes/cn/sky/bloom/*.class
zip -qj "$dir/raw.apk" "$dir/classes.dex"
output=out/unsigned.apk
if [[ "${REVIEW_BUILD:-0}" == 1 ]]; then output=out/review-unsigned.apk; fi
if [[ "${GARDEN_REVIEW_BUILD:-0}" == 1 ]]; then output=out/garden-unsigned.apk; fi
"$bt/zipalign" -f 4 "$dir/raw.apk" "$output"
echo "$output"
