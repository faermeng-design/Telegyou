#!/bin/bash
ROOT="TMessagesProj/src/main/java/org/telegram/messenger"

# IconGuard.java создаёт mod/009-core-compatibility-fixes.sh, здесь только подключение
G="$ROOT/GhostMode.java"
if [ -f "$G" ]; then
  python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/messenger/GhostMode.java"
s = open(p, encoding="ascii").read()
if "IconGuard" in s:
    print("IconGuard: уже подключён")
elif "appContext = context;" in s:
    s = s.replace("appContext = context;", "appContext = context;\n        IconGuard.ensureDefault(context);", 1)
    open(p, "w", encoding="ascii").write(s)
    print("IconGuard: подключён")
else:
    print("WARNING: не нашёл место в GhostMode.java")
PY
else
  echo "WARNING: GhostMode.java ещё нет, IconGuard не подключён (скрипт 006-icon-guard.sh запускается слишком рано)"
fi
