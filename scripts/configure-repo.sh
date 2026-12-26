#!/usr/bin/env bash
# Optional, requires the owner to be logged into GitHub CLI.
set -euo pipefail
repo=l610128078/yanhua
[[ "$(gh api user --jq .login)" == "l610128078" ]] || { echo '请使用仓库所有者账号'; exit 1; }
gh repo edit "$repo" --description '天幕烟花 SkyBloom · Android 实景烟花相机，支持姿态跟踪、双指缩放与带声录像' --add-topic android --add-topic camera2 --add-topic opengl-es --add-topic fireworks --add-topic augmented-reality --add-topic java --enable-issues
gh repo view "$repo" --json nameWithOwner,description,repositoryTopics,hasIssuesEnabled
