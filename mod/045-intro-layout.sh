#!/bin/bash
# Приветственный экран: иконка Telegyou во весь круг логотипа (раньше была маленькой внутри синего круга, с чёрными углами).
pip install --quiet pillow >/dev/null 2>&1 || true
python3 - <<'PY'
import glob, os, re, sys
try:
    from PIL import Image, ImageDraw
except Exception:
    print("WARNING intro2: Pillow не установился"); sys.exit(0)
if not os.path.exists("icon.png"):
    print("WARNING intro2: icon.png не найден"); sys.exit(0)
S = 512
img = Image.open("icon.png").convert("RGBA").resize((S, S), Image.LANCZOS)
mask = Image.new("L", (S * 4, S * 4), 0)
ImageDraw.Draw(mask).rounded_rectangle((0, 0, S * 4 - 1, S * 4 - 1), radius=int(S * 4 * 0.225), fill=255)
img.putalpha(mask.resize((S, S), Image.LANCZOS))
os.makedirs("TMessagesProj/src/main/res/drawable-nodpi", exist_ok=True)
img.save("TMessagesProj/src/main/res/drawable-nodpi/telegyou_intro_icon.png", optimize=True)
n = 0
for f in glob.glob("TMessagesProj/src/main/res/drawable*/intro_tg_plane.webp"):
    w, h = Image.open(f).size
    Image.new("RGBA", (w, h), (0, 0, 0, 0)).save(f, "WEBP", lossless=True)
    n += 1
print("intro2: иконка готова, самолётик убран из файлов:", n)

p = "TMessagesProj/src/main/java/org/telegram/ui/IntroActivity.java"
s = open(p, encoding="utf-8").read()
if "telegyou_intro_icon" in s:
    print("intro2: IntroActivity уже исправлен")
    sys.exit(0)
old = "c.drawCircle(size / 2f, size / 2f, size / 2f, paint);\n                return bm;"
new = """Bitmap telegyouIcon = android.graphics.BitmapFactory.decodeResource(ApplicationLoader.applicationContext.getResources(), R.drawable.telegyou_intro_icon);
                if (telegyouIcon != null) {
                    c.drawBitmap(telegyouIcon, null, new android.graphics.Rect(0, 0, size, size), new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
                } else {
                    c.drawCircle(size / 2f, size / 2f, size / 2f, paint);
                }
                return bm;"""
old2 = "c.drawCircle(bm.getWidth() / 2f, bm.getHeight() / 2f, size / 2f, paint);"
new2 = "c.drawRoundRect(new android.graphics.RectF(bm.getWidth() / 2f - size / 2f, bm.getHeight() / 2f - size / 2f, bm.getWidth() / 2f + size / 2f, bm.getHeight() / 2f + size / 2f), size * 0.225f, size * 0.225f, paint);"
if s.count(old) != 1 or s.count(old2) != 1:
    print("WARNING intro2: места в IntroActivity не найдены", s.count(old), s.count(old2))
else:
    s = s.replace(old, new, 1).replace(old2, new2, 1)
    if "import org.telegram.messenger.ApplicationLoader;" not in s:
        s = s.replace("import org.telegram.messenger.AndroidUtilities;", "import org.telegram.messenger.AndroidUtilities;\nimport org.telegram.messenger.ApplicationLoader;", 1)
    open(p, "w", encoding="utf-8").write(s)
    print("intro2: логотип на приветственном экране заменён иконкой Telegyou")
PY
