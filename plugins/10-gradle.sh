#!/bin/bash
# Подключает Chaquopy (Python 3.11) к модулю приложения TMessagesProj_App.
python3 - <<'PY'
import os, re, shutil
V = "17.2.0"
# 1) root build.gradle: classpath плагина Chaquopy (Maven Central)
p = "build.gradle"
s = open(p, encoding="utf-8").read()
if "chaquo.com/maven" not in s:
    s = s.replace("        mavenCentral()\n", "        maven { url 'https://chaquo.com/maven' }\n        mavenCentral()\n", 1)
if "com.chaquo.python:gradle" in s:
    open(p, "w", encoding="utf-8").write(s)
    print("plugins-gradle: classpath уже есть")
else:
    a = "classpath 'com.android.tools.build:gradle:"
    i = s.find(a)
    if i < 0:
        print("WARNING plugins-gradle: classpath AGP не найден"); raise SystemExit(1)
    s = s[:i] + "classpath 'com.chaquo.python:gradle:%s'\n        " % V + s[i:]
    open(p, "w", encoding="utf-8").write(s)
    print("plugins-gradle: classpath Chaquopy", V)

# 2) TMessagesProj_App/build.gradle: плагин, minSdk 24, Python 3.11
p = "TMessagesProj_App/build.gradle"
s = open(p, encoding="utf-8").read()
if "com.chaquo.python" in s:
    print("plugins-gradle: модуль уже настроен")
else:
    s = s.replace("apply plugin: 'com.android.application'\n",
                  "apply plugin: 'com.android.application'\napply plugin: 'com.chaquo.python'\n", 1)
    s, n = re.subn(r"minSdk 23\b", "minSdk 24", s, count=1)
    if n == 0:
        print("WARNING plugins-gradle: minSdk 23 не найден")
    s += '''
// Telegyou + плагины: Python для плагинов (система плагинов - функция exteraGram, exteraSquad)
chaquopy {
    defaultConfig {
        version = "3.11"
    }
}
'''
    open(p, "w", encoding="utf-8").write(s)
    print("plugins-gradle: Chaquopy подключён к TMessagesProj_App")

# 3) Python-файлы
dst = "TMessagesProj_App/src/main/python"
os.makedirs(dst, exist_ok=True)
for f in os.listdir("plugins/python"):
    src = os.path.join("plugins/python", f)
    if f == "__pycache__":
        continue
    if os.path.isdir(src):
        shutil.copytree(src, os.path.join(dst, f), dirs_exist_ok=True, ignore=shutil.ignore_patterns("__pycache__"))
    else:
        shutil.copy(src, dst)
print("plugins-gradle: python-файлы скопированы:", ", ".join(sorted(os.listdir(dst))))
PY

# Pure Python wheels only. Pin every dependency and verify it before packaging.
python3 -m pip install --disable-pip-version-check --no-compile --no-deps --require-hashes \
    --only-binary=:all: --platform any --python-version 311 --target TMessagesProj_App/src/main/python \
    -r plugins/requirements.txt
