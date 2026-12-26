#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
bash scripts/check.sh
java -cp out/check cn.sky.bloom.CityComparison > out/city-particles
python3 scripts/city-preview.py
