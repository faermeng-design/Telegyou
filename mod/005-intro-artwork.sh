#!/bin/bash
set -e
pip install --quiet pillow || true
python3 - <<'PY'
import glob, os, sys
try:
    from PIL import Image
except Exception:
    print("WARNING: Pillow не установился")
    sys.exit(0)
if not os.path.exists("icon.png"):
    print("WARNING: icon.png не найден")
    sys.exit(0)
img = Image.open("icon.png").convert("RGBA")
n = 0
for f in glob.glob("TMessagesProj*/src/*/res/drawable*/intro_tg_plane.*"):
    ext = os.path.splitext(f)[1].lower()
    fmt = {".webp": "WEBP", ".png": "PNG"}.get(ext)
    try:
        w, h = Image.open(f).size
    except Exception:
        fmt = None
    if not fmt:
        print("пропущен:", f)
        continue
    k = min(w, h)
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    out.paste(img.resize((k, k), Image.LANCZOS), ((w - k) // 2, (h - k) // 2))
    out.save(f, fmt)
    print("заменён:", f, w, h)
    n += 1
print("Приветственный экран: заменено файлов =", n)
PY
python3 - <<'PY'
import glob, re
msgs = {
    "values-ru": "Telegyou — мод на Telegram с большими возможностями кастомизации.",
    "values-uk": "Telegyou — мод на Telegram з великими можливостями кастомізації.",
    "values": "Telegyou — a Telegram mod with extensive customization features.",
}
for f in glob.glob("TMessagesProj*/src/*/res/values*/strings.xml"):
    s = open(f, encoding="utf-8").read()
    if 'name="Page1Message"' not in s:
        continue
    val = msgs["values"]
    for k, v in msgs.items():
        if "/" + k + "/" in f.replace("\\", "/"):
            val = v
            break
    s2 = re.sub(r'(<string name="Page1Message"[^>]*>)[^<]*(</string>)', r'\g<1>' + val + r'\2', s)
    if s2 != s:
        open(f, "w", encoding="utf-8").write(s2)
        print("intro text updated:", f)
PY
