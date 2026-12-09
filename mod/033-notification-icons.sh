#!/bin/bash
python3 - <<'PY'
import os, shutil

SRC = "badges/telegyou_notify.png"
DST_DIR = "TMessagesProj/src/main/res/drawable-xxhdpi"
BASE = "TMessagesProj/src/main/java/org/telegram/messenger/"

if not os.path.exists(SRC):
    print("WARNING zz-zzzzzicon: нет файла", SRC, "- иконка не заменена")
else:
    os.makedirs(DST_DIR, exist_ok=True)
    shutil.copyfile(SRC, DST_DIR + "/telegyou_notify.png")
    print("zz-zzzzzicon: иконка скопирована в", DST_DIR)

    # обычные уведомления и питомец
    for name, old, new in [
        ("NotificationsController.java", ".setSmallIcon(R.drawable.notification)", ".setSmallIcon(R.drawable.telegyou_notify)"),
        ("FilesMigrationService.java", ".setSmallIcon(R.drawable.notification)", ".setSmallIcon(R.drawable.telegyou_notify)"),
        ("NotificationsService.java", "b.setSmallIcon(android.R.drawable.stat_notify_chat);", "b.setSmallIcon(R.drawable.telegyou_notify);"),
    ]:
        p = BASE + name
        if not os.path.exists(p):
            print("WARNING zz-zzzzzicon: нет файла", p)
            continue
        s = open(p, encoding="utf-8").read()
        if new in s:
            print("zz-zzzzzicon:", name, "уже заменён")
        elif old in s:
            open(p, "w", encoding="utf-8").write(s.replace(old, new))
            print("zz-zzzzzicon:", name, "иконка заменена (все места)")
        else:
            print("WARNING zz-zzzzzicon: в", name, "место не найдено")
PY
