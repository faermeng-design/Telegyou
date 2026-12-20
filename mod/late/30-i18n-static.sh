#!/bin/bash
# Перевод для строк в static-массивах: массив хранит русский текст,
# а перевод берётся в момент показа (иначе язык «застывает» при старте).
python3 - <<'PY'
import re, os
R = "TMessagesProj/src/main/java/org/telegram/"
T = "org.telegram.messenger.TelegyouLang.t("
WRAP = re.compile(r'org\.telegram\.messenger\.TelegyouLang\.t\(("(?:[^"\\]|\\.)*")\)')
total = 0

def unwrap_static(path):
    global total
    if not os.path.exists(path):
        print("WARNING i18n-static: нет файла", path)
        return None
    s = open(path, encoding="utf-8").read()
    out, pos = [], 0
    for m in re.finditer(r'static final String\[\](?:\[\])? [A-Z_]+ = \{', s):
        # конец инициализатора: парная скобка
        i = m.end(); depth = 1
        while depth and i < len(s):
            if s[i] == '"':
                i += 1
                while s[i] != '"':
                    i += 2 if s[i] == "\\" else 1
            elif s[i] == "{":
                depth += 1
            elif s[i] == "}":
                depth -= 1
            i += 1
        block = s[m.end():i]
        nb, k = WRAP.subn(r"\1", block)
        total += k
        out.append(s[pos:m.end()]); out.append(nb); pos = i
    out.append(s[pos:])
    return "".join(out)

def use_sites(s, pairs):
    global total
    for old, new in pairs:
        if new in s:
            continue
        c = s.count(old)
        if c == 0:
            print("WARNING i18n-static: не найдено:", old[:60])
        s = s.replace(old, new)
        total += c
    return s

# TelegyouTheme: названия цветов и фонов
p = R + "messenger/TelegyouTheme.java"
s = unwrap_static(p)
if s is not None:
    open(p, "w", encoding="utf-8").write(s)
p = R + "ui/TelegyouLookFragment.java"
if os.path.exists(p):
    s = open(p, encoding="utf-8").read()
    s2 = re.sub(r'(?<!TelegyouLang\.t\()TelegyouTheme\.(ACCENT_NAMES|BG_NAMES)\[((?:[^\[\]]|\[[^\[\]]*\])*)\]',
                lambda m: T + "TelegyouTheme.%s[%s])" % (m.group(1), m.group(2)), s)
    total += 1 if s2 != s else 0
    open(p, "w", encoding="utf-8").write(s2)

# Старая страница настроек и «Призрак»
p = R + "messenger/TelegyouSettingsActivity.java"
s = unwrap_static(p)
if s is not None:
    s = use_sites(s, [("row(it[0], it[1], it[2], it[3])", "row(it[0], %sit[1]), %sit[2]), it[3])" % (T, T))])
    open(p, "w", encoding="utf-8").write(s)
p = R + "ui/TelegyouGhostFragment.java"
s = unwrap_static(p)
if s is not None:
    s = use_sites(s, [("ITEMS[i][1], ITEMS[i][2]", "%sITEMS[i][1]), %sITEMS[i][2])" % (T, T))])
    open(p, "w", encoding="utf-8").write(s)

# Любые другие static-массивы с переводом — предупреждение
# Only Telegyou-owned classes are relevant to this static-array audit.
for package in ("messenger", "ui"):
    root = os.path.join(R, package)
    for f in os.listdir(root):
        if not f.startswith("Telegyou") or not f.endswith(".java"):
            continue
        s = open(os.path.join(root, f), encoding="utf-8").read()
        for m in re.finditer(r'static final String\[\](?:\[\])? ([A-Z_]+) = \{[^;]*TelegyouLang\.t\(', s):
            print("WARNING i18n-static: перевод внутри static-массива", f, m.group(1))
print("i18n-static: правок =", total)
PY
