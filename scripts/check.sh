#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
src=app/src/main/java/cn/sky/bloom
mkdir -p out/check
javac -encoding UTF-8 -d out/check "$src"/{Framing,Show,Flowers,Release,Mix}.java tests/*.java
java -cp out/check cn.sky.bloom.FramingCheck
java -cp out/check cn.sky.bloom.Check
java -cp out/check cn.sky.bloom.DomeCheck
java -cp out/check cn.sky.bloom.FieldCheck
java -cp out/check cn.sky.bloom.FlowersCheck
java -cp out/check cn.sky.bloom.ReleaseCheck
