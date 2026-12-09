#!/bin/bash
python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/messenger/BadgeManager.java"
s = open(p, encoding="utf-8").read()

if "decodeBadge" in s:
    print("zz-zzzzzsvg: уже подключено")
else:
    sig = "private static Bitmap bitmapOf(String name) {"
    i = s.find(sig)
    if i < 0:
        print("WARNING zz-zzzzzsvg: bitmapOf не найдена")
    else:
        call = "BitmapFactory.decodeFile(f.getPath())"
        j = s.find(call, i)
        if j < 0:
            print("WARNING zz-zzzzzsvg: decodeFile в bitmapOf не найден")
        else:
            s = s[:j] + "decodeBadge(f)" + s[j + len(call):]
            method = """private static Bitmap decodeBadge(File f) {
        try {
            byte[] head = new byte[2048];
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            int n = in.read(head);
            in.close();
            String h = n > 0 ? new String(head, 0, n, "UTF-8") : "";
            if (h.contains("<svg") || h.contains("<?xml")) {
                Bitmap svg = SvgHelper.getBitmap(f, 192, 192, false);
                if (svg != null) {
                    return svg;
                }
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
        return BitmapFactory.decodeFile(f.getPath());
    }

    """
            s = s[:i] + method + s[i:]
            open(p, "w", encoding="utf-8").write(s)
            print("zz-zzzzzsvg: поддержка SVG для значков подключена")
PY
