#!/bin/bash
# Telegyou: создание историй полностью бесплатно — лимит снят для всех, без ограничений.
set -e
python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/ui/Stories/StoriesController.java"
s = open(p, encoding="utf-8").read()

marker = "telegyou:freestories"
if marker in s:
    print("freestories: уже применено")
    raise SystemExit(0)

old = '''        final int countLimit = UserConfig.getInstance(currentAccount).isPremium() ?
            MessagesController.getInstance(currentAccount).config.storyExpiringLimitPremium.get() :
            MessagesController.getInstance(currentAccount).config.storyExpiringLimitDefault.get();'''
if s.count(old) != 1:
    raise SystemExit("WARNING freestories: место не найдено")
new = '''        final int countLimit = Integer.MAX_VALUE; // ''' + marker

s = s.replace(old, new, 1)
open(p, "w", encoding="utf-8").write(s)
print("freestories: лимит историй снят для всех полностью")
PY
echo "freestories: готово"
