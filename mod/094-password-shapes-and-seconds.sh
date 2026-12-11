#!/bin/bash
# Telegyou: случайные фигуры M3 Expressive вместо точек пароля + секунды везде через LocaleController.
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install

B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouPasswordShapes.java", B + "messenger/")

# 1) PasscodeView: фигуры на точках PIN-кода и на поле ввода пароля
pv = B + "ui/Components/PasscodeView.java"
s = open(pv, encoding="utf-8").read()
if "TelegyouPasswordShapes" not in s:
    a1 = "                dotTextViews.add(textView);\n"
    if s.count(a1) == 1:
        s = s.replace(a1, "                org.telegram.messenger.TelegyouPasswordShapes.stylePinDot(textView);\n" + a1, 1)
    a2 = "        passwordEditText.setTransformationMethod(PasswordTransformationMethod.getInstance());"
    if s.count(a2) == 1:
        s = s.replace(a2, "        org.telegram.messenger.TelegyouPasswordShapes.apply(passwordEditText);", 1)
    open(pv, "w", encoding="utf-8").write(s)
    print("password: PasscodeView обновлён")

# 2) LoginActivity & TwoStepVerificationActivity: фигуры при вводе скрытого пароля
for rel in ("ui/LoginActivity.java", "ui/TwoStepVerificationActivity.java"):
    p = B + rel
    s = open(p, encoding="utf-8").read()
    if "TelegyouPasswordShapes" not in s:
        s2 = s.replace("codeField.setTransformationMethod(PasswordTransformationMethod.getInstance());",
                       "org.telegram.messenger.TelegyouPasswordShapes.apply(codeField);")
        s2 = s2.replace("codeField[a].setTransformationMethod(PasswordTransformationMethod.getInstance());",
                        "org.telegram.messenger.TelegyouPasswordShapes.apply(codeField[a]);")
        s2 = s2.replace("passwordEditText.setTransformationMethod(PasswordTransformationMethod.getInstance());",
                        "org.telegram.messenger.TelegyouPasswordShapes.apply(passwordEditText);")
        if s2 != s:
            open(p, "w", encoding="utf-8").write(s2)
            print("password:", rel, "обновлён")

# 3) LocaleController.getFormatterDay(): глобальные секунды везде при TelegyouTheme.showSeconds()
lc_path = B + "messenger/LocaleController.java"
lc = open(lc_path, encoding="utf-8").read()
if "formatterDaySeconds" not in lc:
    anchor = "    public FastDateFormat getFormatterDay() {\n"
    repl = """    private volatile FastDateFormat formatterDaySeconds;
    private volatile boolean formatterDaySeconds24;

    public FastDateFormat getFormatterDay() {
        if (TelegyouTheme.showSeconds()) {
            if (formatterDaySeconds == null || formatterDaySeconds24 != is24HourFormat) {
                synchronized (this) {
                    if (formatterDaySeconds == null || formatterDaySeconds24 != is24HourFormat) {
                        final Locale locale = currentLocale == null ? Locale.getDefault() : currentLocale;
                        String lang = locale.getLanguage();
                        if (lang == null) lang = "en";
                        formatterDaySeconds24 = is24HourFormat;
                        formatterDaySeconds = createFormatter(lang.equalsIgnoreCase("ar") || lang.equalsIgnoreCase("ko") ? locale : Locale.US,
                                is24HourFormat ? "HH:mm:ss" : "h:mm:ss a",
                                is24HourFormat ? "HH:mm:ss" : "h:mm:ss a");
                    }
                }
            }
            return formatterDaySeconds;
        }
"""
    if lc.count(anchor) == 1:
        lc = lc.replace(anchor, repl, 1)
        open(lc_path, "w", encoding="utf-8").write(lc)
        print("seconds: LocaleController.getFormatterDay подключён")
    else:
        print("WARNING seconds: getFormatterDay не найден")
PY
