#!/bin/bash
set -e
# Запускается ПОСЛЕ telegyou-mod.sh и telegyou-ui.sh только в сборке «Telegyou + плагины».
for f in plugins/[0-9]*.sh; do
  [ -e "$f" ] || continue
  echo ">>> plugins: $f"
  bash "$f"
done
