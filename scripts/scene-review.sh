#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
bash scripts/check.sh
java -cp out/check cn.sky.bloom.SceneReviewDemo
python3 scripts/scene-review.py
