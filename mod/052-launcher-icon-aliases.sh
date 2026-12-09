#!/bin/bash
# Иконки приложения Telegyou: варианты иконок, включая отдельную сезонную группу.
pip install --quiet pillow >/dev/null 2>&1 || true
python3 - <<'PY'
import os, re, sys
sys.path.insert(0, "mod")
from _ascii import to_ascii, install
try:
    from PIL import Image, ImageDraw, ImageFilter, ImageStat
except Exception:
    print("WARNING icons: Pillow не установился, иконки не добавлены")
    sys.exit(0)

RES = "TMessagesProj/src/main/res/"
B = "TMessagesProj/src/main/java/org/telegram/"
# ключ, файл, alias, название (рус)
ICONS = [
    ("classic", "icon.png", "DefaultIcon", "Классика"),
    ("snow", "icons/snow.jpg", "TelegyouSnowIcon", "Снежная"),
    ("tropic", "icons/tropic.jpg", "TelegyouTropicIcon", "Тропики"),
    ("fluffy", "icons/fluffy.jpg", "TelegyouFluffyIcon", "Пушистик"),
    ("bright", "icons/bright.jpg", "TelegyouBrightIcon", "Яркая"),
    ("neon", "icons/neon.jpg", "TelegyouNeonIcon", "Неон"),
    ("drop", "icons/drop.jpg", "TelegyouDropIcon", "Капля"),
    ("gloss", "icons/gloss.jpg", "TelegyouGlossIcon", "Глянец"),
    ("midnight", "icons/midnight.jpg", "TelegyouMidnightIcon", "Полночь"),
    ("summer", "icons/summer.jpg", "TelegyouSpringIcon", "Лето"),
    ("autumn", "icons/autumn.jpg", "TelegyouAutumnIcon", "Осень"),
    ("spring", "icons/spring.jpg", "TelegyouSpringSeasonIcon", "Весна"),
    ("winter", "icons/winter.jpg", "TelegyouWinterSeasonIcon", "Зима"),
    ("soft", "mod/soft.jpg", "TelegyouSoftIcon", "Объёмная"),
]
for d in ("mipmap-xxxhdpi", "mipmap-anydpi-v26", "drawable-nodpi"):
    os.makedirs(RES + d, exist_ok=True)

def rounded(im, r):
    s = im.size[0]
    m = Image.new("L", (s * 4, s * 4), 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, s * 4 - 1, s * 4 - 1), radius=int(s * 4 * r), fill=255)
    m = m.resize((s, s), Image.LANCZOS)
    out = im.convert("RGBA")
    out.putalpha(m)
    return out

def circle(im):
    s = im.size[0]
    m = Image.new("L", (s * 4, s * 4), 0)
    ImageDraw.Draw(m).ellipse((0, 0, s * 4 - 1, s * 4 - 1), fill=255)
    out = im.convert("RGBA")
    out.putalpha(m.resize((s, s), Image.LANCZOS))
    return out

def mean(im):
    st = ImageStat.Stat(im.convert("RGB"))
    return tuple(int(v) for v in st.mean[:3])

done = []
for key, src, alias, name in ICONS:
    if not os.path.exists(src):
        print("WARNING icons: нет файла", src)
        continue
    im = Image.open(src).convert("RGB")
    w, h = im.size
    s = min(w, h)
    im = im.crop(((w - s) // 2, (h - s) // 2, (w - s) // 2 + s, (h - s) // 2 + s))
    k = int(s * 0.08)
    crop = im.crop((k, k, s - k, s - k)).resize((640, 640), Image.LANCZOS)
    # цвета для фона страницы выбора
    c1 = mean(crop.crop((0, 0, 320, 320)))
    c2 = mean(crop.crop((320, 320, 640, 640)))
    if key == "classic":
        done.append((key, alias, name, c1, c2))
        crop_classic = crop
    else:
        # адаптивная иконка как у основной: чёрный фон + вся картинка 285/432 (не больше «Классики»)
        full = rounded(im.resize((1024, 1024), Image.LANCZOS), 0.225)
        corner = im.getpixel((3, 3))
        Image.new("RGB", (432, 432), corner).save(RES + "mipmap-xxxhdpi/tgy_ic_%s_bg.webp" % key, quality=92)
        fg = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
        fg.paste(full.resize((285, 285), Image.LANCZOS), ((432 - 285) // 2, (432 - 285) // 2))
        fg.save(RES + "mipmap-xxxhdpi/tgy_ic_%s_fg.png" % key, optimize=True)
        rounded(im.resize((192, 192), Image.LANCZOS), 0.225).save(RES + "mipmap-xxxhdpi/tgy_ic_%s.png" % key, optimize=True)
        circle(im.resize((192, 192), Image.LANCZOS)).save(RES + "mipmap-xxxhdpi/tgy_ic_%s_round.png" % key, optimize=True)
        xml = ('<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
               '    <background android:drawable="@mipmap/tgy_ic_%s_bg" />\n'
               '    <foreground android:drawable="@mipmap/tgy_ic_%s_fg" />\n</adaptive-icon>\n') % (key, key)
        open(RES + "mipmap-anydpi-v26/tgy_ic_%s.xml" % key, "w").write(xml)
        open(RES + "mipmap-anydpi-v26/tgy_ic_%s_round.xml" % key, "w").write(xml)
        done.append((key, alias, name, c1, c2))
    rounded(im.resize((384, 384), Image.LANCZOS), 0.225).save(RES + "drawable-nodpi/tgy_ic_%s_preview.webp" % key, quality=90)
print("icons: картинки готовы:", len(done))

# Манифест: alias для каждой новой иконки
mf = "TMessagesProj/src/main/AndroidManifest.xml"
s = open(mf, encoding="utf-8").read()
added = 0
anchor = '<activity-alias\n            android:enabled="true"\n            android:name="org.telegram.messenger.DefaultIcon"'
i = s.find(anchor)
if i < 0:
    print("WARNING icons: alias DefaultIcon не найден в манифесте")
else:
    j = s.find("</activity-alias>", i) + len("</activity-alias>")
    block = s[i:j]
    new = ""
    for key, alias, name, c1, c2 in done:
        if key == "classic" or ("org.telegram.messenger." + alias + '"') in s:
            continue
        b = block.replace('android:enabled="true"', 'android:enabled="false"', 1)
        # The default adaptive icon now declares icon/roundIcon itself. The new
        # alias gets its own pair below, so remove inherited attributes first.
        b = re.sub(r'(?m)^\s*android:icon="[^"]+"\s*\n', '', b)
        b = re.sub(r'(?m)^\s*android:roundIcon="[^"]+"\s*\n', '', b)
        b = b.replace("org.telegram.messenger.DefaultIcon",
                      'org.telegram.messenger.%s"\n            android:icon="@mipmap/tgy_ic_%s"\n            android:roundIcon="@mipmap/tgy_ic_%s_round' % (alias, key, key), 1)
        new += "\n\n        " + b
        added += 1
    s = s[:j] + new + s[j:]
    open(mf, "w", encoding="utf-8").write(s)
print("icons: alias добавлено =", added)

# Java: список иконок
rows = []
for key, alias, name, c1, c2 in done:
    rows.append('        {"%s", "%s", "%s", "#%02X%02X%02X", "#%02X%02X%02X"},' % ((key, alias, name) + c1 + c2))
java = '''package org.telegram.messenger;

/** Telegyou: список иконок приложения. Создаётся скриптом mod/052-launcher-icon-aliases.sh. */
public class TelegyouIcons {
    /** Начало группы сезонных иконок: Лето, Осень, Весна, Зима. */
    public static final int SEASON_START = 9;
    /** ключ, alias, название, цвет 1, цвет 2 */
    public static final String[][] LIST = {
%s
    };
}
''' % "\n".join(rows)
open(B + "messenger/TelegyouIcons.java", "w", encoding="ascii").write(to_ascii(java))
install("TelegyouIconFragment.java", B + "ui/")
install("TelegyouIconFx.java", B + "ui/")

# Telegram: иконка перенесена в наш интерфейс (TelegyouLookFragment) — нативное меню «Оформление» не трогаем.
print("icons: иконка доступна в меню мода «Внешний вид»")

# shrinkResources: картинки берутся по имени — просим их не выкидывать
os.makedirs(RES + "raw", exist_ok=True)
open(RES + "raw/telegyou_keep.xml", "w").write('<?xml version="1.0" encoding="utf-8"?>\n<resources xmlns:tools="http://schemas.android.com/tools"\n    tools:keep="@drawable/tgy_ic_*,@mipmap/tgy_ic_*,@drawable/telegyou_*,@mipmap/telegyou_*" />\n')
PY
