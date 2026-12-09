#!/bin/bash
# Поле ввода: кнопка отправки и круг записи (микрофон/кружок) в акцентном цвете Telegyou.
# Жесты и анимации не трогаем, меняются только цвета.
python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/ui/Components/ChatActivityEnterView.java"
try:
    s = open(p, encoding="utf-8").read()
except OSError:
    print("WARNING zz-input: ChatActivityEnterView.java not found")
    raise SystemExit(0)
if "TELEGYOU_INPUT" in s:
    print("zz-input: already patched")
    raise SystemExit(0)

A = "org.telegram.messenger.TelegyouTheme"
n = 0

# 1) кнопка отправки: фон = акцент, значок = контрастный к акценту
old = "int color = isNewDesignSendButton ? Color.WHITE : Theme.getColor(Theme.key_chat_messagePanelSend, resourcesProvider);"
new = "int color = isNewDesignSendButton ? " + A + ".onAccent() : Theme.getColor(Theme.key_chat_messagePanelSend, resourcesProvider); // TELEGYOU_INPUT"
if old in s:
    s = s.replace(old, new, 1); n += 1
else:
    print("WARNING zz-input: send icon color anchor not found")

old = "backgroundPaint.setColor(Theme.getColor(Theme.key_chat_messagePanelSend, resourcesProvider));"
if s.count(old) == 1:
    s = s.replace(old, "backgroundPaint.setColor(" + A + ".accent());", 1); n += 1
else:
    print("WARNING zz-input: send background anchor not found")

# 2) круг записи голосового/кружка и волны вокруг него
old = "getThemedColor(Theme.key_chat_messagePanelVoiceBackground)"
k = s.count(old)
if k:
    s = s.replace(old, A + ".accent()"); n += k
else:
    print("WARNING zz-input: record circle color not found")

if "TELEGYOU_INPUT" not in s:
    print("WARNING zz-input: nothing patched")
    raise SystemExit(0)
open(p, "w", encoding="utf-8").write(s)
print("zz-input: patched", n, "places")
PY
