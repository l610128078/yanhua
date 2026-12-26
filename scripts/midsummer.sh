#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
bash scripts/check.sh
java -cp out/check cn.sky.bloom.Midsummer >out/midsummer
MIDSUMMER=1 python3 scripts/city-preview.py
