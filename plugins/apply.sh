#!/bin/bash
# Запускается ПОСЛЕ telegyou-mod.sh и telegyou-ui.sh только в сборке «Telegyou + плагины».
failed_modules=()
for f in plugins/[0-9]*.sh; do
  [ -f "$f" ] || continue
  echo ">>> plugins: $f"
  if ! bash "$f"; then
    echo "ERROR: plugins: $f завершился с ошибкой"
    failed_modules+=("$f")
  fi
done
if ((${#failed_modules[@]} > 0)); then
  echo "ERROR: установка плагинов завершилась с ошибками:"
  printf '  - %s\n' "${failed_modules[@]}"
  exit 1
fi
