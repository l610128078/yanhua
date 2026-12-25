#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
bash scripts/check.sh
java -cp out/check cn.sky.bloom.Preview >out/particles 2>out/hits
python3 scripts/preview.py
