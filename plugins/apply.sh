#!/bin/bash
# Запускается ПОСЛЕ telegyou-mod.sh и telegyou-ui.sh только в сборке «Telegyou + плагины».
set -euo pipefail
for f in plugins/[0-9]*.sh; do
  echo ">>> plugins: $f"
  bash "$f"
done
