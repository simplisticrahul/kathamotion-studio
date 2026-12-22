#!/usr/bin/env bash
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cp "$SCRIPT_DIR/../index.html" "$SCRIPT_DIR/app/src/main/assets/index.html"
echo "Synced index.html -> android/app/src/main/assets/index.html"
