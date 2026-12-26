#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
bash scripts/check.sh
java -cp out/check cn.sky.bloom.Atlas >out/particles
ATLAS=1 python3 scripts/preview.py
