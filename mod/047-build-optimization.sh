#!/bin/bash
# Скорость и вес: сборка без отладки (оптимизированный нативный код, без логов отладки), R8 сжимает код и ресурсы.
python3 - <<'PY'
import re
# 1) Модуль приложения: debug-сборка как release, но с тем же именем пакета (.beta) и той же подписью
p = "TMessagesProj_App/build.gradle"
s = open(p, encoding="utf-8").read()
bt = s.find("buildTypes {")
m = re.compile(r"\n        debug \{\n(.*?)\n        \}", re.S).search(s, bt if bt >= 0 else 0)
if not m:
    print("WARNING speed: debug в TMessagesProj_App не найден")
elif "telegyou:speed" in m.group(1):
    print("speed: TMessagesProj_App уже настроен")
else:
    body = m.group(1)
    body = body.replace("debuggable true", "debuggable false // telegyou:speed")
    body = body.replace("jniDebuggable true", "jniDebuggable false")
    body = body.replace("minifyEnabled false", "minifyEnabled true")
    body = body.replace("shrinkResources false", "shrinkResources true")
    body = body.replace("ndk.debugSymbolLevel = 'FULL'", "ndk.debugSymbolLevel = 'NONE'")
    s = s[:m.start(1)] + body + s[m.end(1):]
    open(p, "w", encoding="utf-8").write(s)
    print("speed: TMessagesProj_App: без отладки, R8 включён")

# 2) Библиотека: оптимизированный нативный код и выключенные отладочные функции
p = "TMessagesProj/build.gradle"
s = open(p, encoding="utf-8").read()
bt = s.find("buildTypes {")
m = re.compile(r"\n        debug \{\n(.*?)\n        \}", re.S).search(s, bt if bt >= 0 else 0)
if not m:
    print("WARNING speed: debug в TMessagesProj не найден")
elif "telegyou:speed" in m.group(1):
    print("speed: TMessagesProj уже настроен")
else:
    body = m.group(1)
    body = body.replace("jniDebuggable true", "jniDebuggable false // telegyou:speed")
    body = body.replace("ndk.debugSymbolLevel = 'FULL'", "ndk.debugSymbolLevel = 'NONE'")
    body = body.replace('buildConfigField "boolean", "DEBUG_VERSION", "true"', 'buildConfigField "boolean", "DEBUG_VERSION", "false"')
    body = body.replace('buildConfigField "boolean", "DEBUG_PRIVATE_VERSION", "true"', 'buildConfigField "boolean", "DEBUG_PRIVATE_VERSION", "false"')
    s = s[:m.start(1)] + body + s[m.end(1):]
    open(p, "w", encoding="utf-8").write(s)
    print("speed: TMessagesProj: нативный код оптимизирован, отладка выключена")

# Both application variants require Android 6.0 (API 23). APS2 packs
# dynamic relocations without dropping any ABI or changing executable code.
from pathlib import Path
cmake = Path("TMessagesProj/jni/CMakeLists.txt")
if cmake.exists() and "--pack-dyn-relocs" not in cmake.read_text():
    with cmake.open("a") as out:
        out.write("""
if(ANDROID AND CMAKE_SYSTEM_VERSION GREATER_EQUAL 23)
    target_link_options(${NATIVE_LIB} PRIVATE "-Wl,--pack-dyn-relocs=android")
    target_link_options(twidget PRIVATE "-Wl,--pack-dyn-relocs=android")
endif()
""")

# 3) Правила R8 для классов мода
p = "TMessagesProj/proguard-rules.pro"
try:
    s = open(p, encoding="utf-8").read()
except OSError:
    s = None
if s is None:
    print("WARNING speed: proguard-rules.pro не найден")
elif "Telegyou" in s:
    print("speed: правила R8 уже есть")
else:
    s += """
# Telegyou
-keep class org.telegram.messenger.Telegyou** { *; }
-keep class org.telegram.ui.Telegyou** { *; }
-keep class org.telegram.messenger.GhostMode { *; }
-keep class org.telegram.messenger.EditHistory { *; }
-keep class org.telegram.messenger.BadgeManager { *; }
-keep class org.telegram.messenger.IconGuard { *; }
"""
    open(p, "w", encoding="utf-8").write(s)
    print("speed: правила R8 для мода добавлены")
PY
