#!/bin/bash
python3 - <<'PY'
# 1) Push service stays enabled by default; an explicit user setting can still disable it.
p = "TMessagesProj/src/main/java/org/telegram/messenger/ApplicationLoader.java"
s = open(p, encoding="utf-8").read()
old = 'getBoolean("keepAliveService", false)'
new = 'getBoolean("keepAliveService", true)'
if new in s:
    print("zz-zzzzpush: ApplicationLoader default already enabled")
elif old in s:
    open(p, "w", encoding="utf-8").write(s.replace(old, new, 1))
    print("zz-zzzzpush: push service enabled by default")
elif 'enabled = true;' in s and 'preferences.contains("pushService")' in s:
    print("zz-zzzzpush: push service enabled by default (030 settings path)")
else:
    print("WARNING zz-zzzzpush: push-service default path not found")

# Also keep the persistent background connection enabled by default on fresh installs.
p = "TMessagesProj/src/main/java/org/telegram/tgnet/ConnectionsManager.java"
s = open(p, encoding="utf-8").read()
old = 'getBoolean("backgroundConnection", false)'
new = 'getBoolean("backgroundConnection", true)'
if new in s:
    print("zz-zzzzpush: background connection default already enabled")
elif old in s:
    open(p, "w", encoding="utf-8").write(s.replace(old, new, 1))
    print("zz-zzzzpush: background connection enabled by default")
else:
    print("WARNING zz-zzzzpush: backgroundConnection fallback not found")

# 2) MessagesController: значение по умолчанию для переключателя в настройках
p = "TMessagesProj/src/main/java/org/telegram/messenger/MessagesController.java"
s = open(p, encoding="utf-8").read()
old = 'keepAliveService = mainPreferences.getBoolean("keepAliveService", false);'
new = 'keepAliveService = mainPreferences.getBoolean("keepAliveService", true);'
if new in s:
    print("zz-zzzzpush: MessagesController уже исправлен")
elif old in s:
    open(p, "w", encoding="utf-8").write(s.replace(old, new, 1))
    print("zz-zzzzpush: переключатель в настройках по умолчанию включён")
else:
    # Telegram 13.3+: настройка переехала в AppGlobalConfig
    p = p.replace("MessagesController.java", "AppGlobalConfig.java")
    try:
        s = open(p, encoding="utf-8").read()
    except OSError:
        s = ""
    a = '.storageKey("keepAliveService").build(registry)'
    b = '.storageKey("keepAliveService").defaultValue(true).build(registry)'
    if b in s:
        print("zz-zzzzpush: AppGlobalConfig уже исправлен")
    elif a in s:
        open(p, "w", encoding="utf-8").write(s.replace(a, b, 1))
        print("zz-zzzzpush: переключатель в настройках по умолчанию включён (AppGlobalConfig)")
    else:
        print("WARNING zz-zzzzpush: место в MessagesController/AppGlobalConfig не найдено")

# AppGlobalConfig defaults must match the legacy fallbacks above for clean installs.
p = "TMessagesProj/src/main/java/org/telegram/messenger/AppGlobalConfig.java"
s = open(p, encoding="utf-8").read()
for key in ("keepAliveService", "backgroundConnection"):
    old = '.storageKey("%s").build(registry)' % key
    new = '.storageKey("%s").defaultValue(true).build(registry)' % key
    if new in s:
        print("zz-zzzzpush: %s config default already enabled" % key)
    elif old in s:
        s = s.replace(old, new, 1)
        open(p, "w", encoding="utf-8").write(s)
        print("zz-zzzzpush: %s config default enabled" % key)
    else:
        print("WARNING zz-zzzzpush: config key not found: %s" % key)
PY
