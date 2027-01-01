#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
# Run normal host check once before this script, to populate out/check.
test -f out/check/cn/sky/bloom/GardenCheck.class
mkdir -p out/garden-qa-check
compiler=(javac)
if [[ -n "${ECJ_JAR:-}" ]]; then compiler=(java -jar "$ECJ_JAR" -17 -proc:none); fi
"${compiler[@]}" -encoding UTF-8 -cp out/check -d out/garden-qa-check tests/GardenLongCheck.java
java -Xmx700m -cp out/garden-qa-check:out/check cn.sky.bloom.GardenLongCheck
for direction in landscape portrait; do GARDEN_QA="$direction" python -u scripts/garden-preview.py; done
python scripts/garden-qa-verify.py
