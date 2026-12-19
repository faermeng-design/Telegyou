#!/bin/bash
# Route the Telegyou entry through the WebView settings and guarantee a single
# click handler. Older module combinations could leave two id=7777 branches,
# making the later handler unreachable.
set -e
python3 - <<'PY'
import re

path = "TMessagesProj/src/main/java/org/telegram/ui/SettingsActivity.java"
with open(path, encoding="utf-8") as f:
    source = f.read()

signature = "private void onClick(UItem item, View view, int position, float x, float y) {"
start = source.find(signature)
if start < 0:
    raise SystemExit("settings routing: onClick method not found")
body_start = start + len(signature)
# Find this method's closing brace while ignoring braces inside strings/comments
# is overkill here: its body contains many methods' statements but no nested
# declarations. Track Java braces, respecting strings and comments.
depth = 1
i = body_start
state = "code"
while i < len(source) and depth:
    c = source[i]
    n = source[i + 1] if i + 1 < len(source) else ""
    if state == "code":
        if c == '"': state = "string"
        elif c == "'": state = "char"
        elif c == "/" and n == "/": state = "line"
        elif c == "/" and n == "*": state = "block"
        elif c == "{": depth += 1
        elif c == "}": depth -= 1
    elif state == "string":
        if c == "\\": i += 1
        elif c == '"': state = "code"
    elif state == "char":
        if c == "\\": i += 1
        elif c == "'": state = "code"
    elif state == "line":
        if c == "\n": state = "code"
    elif state == "block" and c == "*" and n == "/":
        state = "code"
        i += 1
    i += 1
if depth:
    raise SystemExit("settings routing: unterminated onClick method")

body = source[body_start:i - 1]
branch = re.compile(
    r"\n[ \t]*if\s*\(\s*item\.id\s*==\s*7777\s*\)\s*\{.*?\n[ \t]*\}",
    re.S,
)
body, removed = branch.subn("", body)
route = "\n        if (item.id == 7777) {\n            presentSettingFragment(new TelegyouWebFragment());\n            return;\n        }"
body = route + body
source = source[:body_start] + body + source[i - 1:]
with open(path, "w", encoding="utf-8") as f:
    f.write(source)
print("settings routing: one canonical WebView route installed (old handlers removed:", removed, ")")
PY
