#!/bin/bash
python3 - <<'PY'
import re

# 1) ApplicationLoader: служба соединения включена по умолчанию
p = "TMessagesProj/src/main/java/org/telegram/messenger/ApplicationLoader.java"
s = open(p, encoding="utf-8").read()
s2, n = re.subn(r'(enabled\s*=\s*)[^;]*getBoolean\("keepAliveService",\s*false\)', r'\1false', s, count=1)
if n:
    open(p, "w", encoding="utf-8").write(s2)
    print("zz-zzzzpush: сохранён штатный off-default службы соединения (ApplicationLoader)")
elif 'enabled = true;' in s and 'keepAliveService' not in s:
    print("zz-zzzzpush: ApplicationLoader уже исправлен")
else:
    print("WARNING zz-zzzzpush: место в ApplicationLoader не найдено")

# 2) MessagesController: значение по умолчанию для переключателя в настройках
p = "TMessagesProj/src/main/java/org/telegram/messenger/MessagesController.java"
s = open(p, encoding="utf-8").read()
old = 'keepAliveService = mainPreferences.getBoolean("keepAliveService", false);'
new = 'keepAliveService = mainPreferences.getBoolean("keepAliveService", false);'
if new in s:
    print("zz-zzzzpush: MessagesController уже исправлен")
elif old in s:
    open(p, "w", encoding="utf-8").write(s.replace(old, new, 1))
    print("zz-zzzzpush: штатное значение keepAliveService по умолчанию — false")
else:
    # Telegram 13.3+: настройка переехала в AppGlobalConfig
    p = p.replace("MessagesController.java", "AppGlobalConfig.java")
    try:
        s = open(p, encoding="utf-8").read()
    except OSError:
        s = ""
    a = '.storageKey("keepAliveService").build(registry)'
    b = '.storageKey("keepAliveService").defaultValue(false).build(registry)'
    if b in s:
        print("zz-zzzzpush: AppGlobalConfig уже исправлен")
    elif a in s:
        open(p, "w", encoding="utf-8").write(s.replace(a, b, 1))
        print("zz-zzzzpush: AppGlobalConfig keepAliveService default=false")
    else:
        print("WARNING zz-zzzzpush: место в MessagesController/AppGlobalConfig не найдено")
PY
