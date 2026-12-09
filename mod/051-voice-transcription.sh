#!/bin/bash
# Расшифровка голосовых и кружков: меню «Telegram (Premium) / Telegyou (бесплатно, на телефоне)».
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install
B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouTranscribe.java", B + "messenger/")
T = "org.telegram.messenger.TelegyouTranscribe"

def patch(path, pairs, tag):
    s = open(B + path, encoding="utf-8").read()
    if tag in s:
        print("transcribe:", path, "уже готов")
        return
    for old, new in pairs:
        if s.count(old) != 1:
            print("WARNING transcribe: место не найдено в", path, ":", old.strip()[:70])
            return
    for old, new in pairs:
        s = s.replace(old, new, 1)
    open(B + path, "w", encoding="utf-8").write(s)
    print("transcribe:", path, "изменён")

patch("ui/Components/TranscribeButton.java", [
    ("        boolean processClick, toOpen = !shouldBeOpen;\n",
     "        boolean processClick, toOpen = !shouldBeOpen;\n"
     "        if (toOpen && " + T + ".intercept(this, parent.getMessageObject())) { // telegyou:asr\n"
     "            pressed = false;\n            parent.invalidate();\n            return;\n        }\n"),
    ("    public static boolean useLocal(MessageObject messageObject) {\n",
     "    public static boolean useLocal(MessageObject messageObject) {\n"
     "        Boolean telegyouForced = " + T + ".forced(messageObject);\n"
     "        if (telegyouForced != null && !isSecret(messageObject)) return telegyouForced;\n"),
], "telegyou:asr")

patch("ui/Dictation/DictationAsr.java", [
    ("            final float[] pcm = decodeSafely(path);",
     "            final float[] pcm = " + T + ".isMp4(path) ? " + T + ".decodeMp4(path) : decodeSafely(path); // telegyou:asr"),
], "telegyou:asr")

patch("ui/Cells/ChatMessageCell.java", [
    ("                UserConfig.getInstance(currentAccount).isPremium()\n                ||\n                TranscribeButton.isFreeTranscribeInChat(currentMessageObject)",
     "                UserConfig.getInstance(currentAccount).isPremium()\n                ||\n                " + T + ".showButton(currentMessageObject) // telegyou:asr\n                ||\n                TranscribeButton.isFreeTranscribeInChat(currentMessageObject)"),
], "telegyou:asr")
PY
