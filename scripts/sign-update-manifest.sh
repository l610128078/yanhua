#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ $# -ne 5 && $# -ne 6 ]]; then
  echo "usage: $0 /absolute/private/key.p12 alias /absolute/private/password.txt /absolute/update.properties /absolute/release.apk [publicCertPem]" >&2
  exit 2
fi
mkdir -p out/sign-manifest
compiler=(javac)
if [[ -n "${ECJ_JAR:-}" ]]; then compiler=(java -jar "$ECJ_JAR" -17 -proc:none); fi
"${compiler[@]}" -encoding UTF-8 -d out/sign-manifest app/src/main/java/cn/sky/bloom/Release.java scripts/SignUpdate.java
java -cp out/sign-manifest cn.sky.bloom.SignUpdate "$@"
