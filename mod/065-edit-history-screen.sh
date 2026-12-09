#!/bin/bash
# Telegyou: дополняем EditHistory методом all() для страницы «Изменённые».
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import to_ascii

p = "TMessagesProj/src/main/java/org/telegram/messenger/EditHistory.java"
s = open(p, encoding="utf-8").read()
if "public static Entries all()" in s:
    print("edits: all() уже есть")
    raise SystemExit(0)

add = to_ascii('''
    /** Запись одной правки для списка. */
    public static class Entry {
        public final long dialogId;
        public final int msgId;
        public final String name;
        public final String text;

        public Entry(long dialogId, int msgId, String name, String text) {
            this.dialogId = dialogId;
            this.msgId = msgId;
            this.name = name;
            this.text = text;
        }
    }

    /** Все сохранённые правки. */
    public static class Entries {
        public final java.util.ArrayList<Entry> items = new java.util.ArrayList<>();
    }

    /** Все правки, отсортированные по времени (новые первыми). */
    public static synchronized Entries all() {
        Entries out = new Entries();
        try {
            java.util.Map<String, ?> all = prefs().getAll();
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.getDefault());
            java.util.List<String[]> sorted = new java.util.ArrayList<>();
            for (java.util.Map.Entry<String, ?> en : all.entrySet()) {
                String k = en.getKey();
                if (!k.contains("_")) {
                    continue;
                }
                String[] parts = k.split("_");
                long dialogId;
                int msgId;
                try {
                    dialogId = Long.parseLong(parts[0]);
                    msgId = Integer.parseInt(parts[1]);
                } catch (Throwable ignored) {
                    continue;
                }
                String arr;
                try {
                    arr = (String) en.getValue();
                    JSONArray ja = new JSONArray(arr);
                    if (ja.length() < 2) {
                        continue;
                    }
                    JSONObject last = ja.getJSONObject(ja.length() - 1);
                    out.items.add(new Entry(dialogId, msgId, last.optString("t", ""), ""));
                } catch (Throwable ignored) {
                }
            }
            out.items.sort(new java.util.Comparator<Entry>() {
                @Override
                public int compare(Entry a, Entry b) {
                    return Long.compare(b.msgId, a.msgId);
                }
            });
        } catch (Throwable ignored) {
        }
        return out;
    }
''')

anchor = '''    public static void show(Context context, long dialogId, int msgId) {'''
if s.count(anchor) != 1:
    print("WARNING edits: место show() не найдено")
    raise SystemExit(0)
s = s.replace(anchor, add + "\n" + anchor, 1)
open(p, "w", encoding="utf-8").write(s)
print("edits: all() добавлен")
PY
echo "edits: готово"
