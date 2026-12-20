#!/bin/bash
set -eu
python3 - <<'PY'
import sys
from pathlib import Path
sys.path.insert(0, "mod")
from _ascii import install, to_ascii

root = Path("TMessagesProj/src/main/java/org/telegram")
for name in ("TelegyouFont", "TelegyouFontFile"):
    install(name + ".java", str(root / "messenger") + "/")


def patch(path, old, new):
    file = root / (path + ".java")
    text = file.read_text()
    new = to_ascii(new)
    if new in text:
        return
    if text.count(old) != 1:
        raise ValueError("Font hook missing or ambiguous in " + path + ": " + old)
    file.write_text(text.replace(old, new))


for signature, code in [
    ("bold()", "        if (TelegyouFont.bold() != null) return TelegyouFont.bold();"),
    ("getTypeface(String assetPath)", """        if ((TYPEFACE_ROBOTO_MEDIUM.equals(assetPath) || TYPEFACE_ROBOTO_EXTRA_BOLD.equals(assetPath))
                && TelegyouFont.bold() != null) return TelegyouFont.bold();""")
]:
    anchor = "    public static Typeface " + signature + " {"
    patch("messenger/AndroidUtilities", anchor, anchor + "\n" + code)

for paint, flag in [("dialogs_messagePaint[a]", "TextPaint"), ("chat_msgTextPaint", "Paint")]:
    anchor = paint + " = new TextPaint(" + flag + ".ANTI_ALIAS_FLAG);"
    patch("ui/ActionBar/Theme", anchor, anchor + "\n                " + paint +
          ".setTypeface(org.telegram.messenger.TelegyouFont.regular());")

patch("ui/TelegyouUi", "t.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);",
      "t.setTypeface(bold ? org.telegram.messenger.AndroidUtilities.bold() : org.telegram.messenger.TelegyouFont.regular());")

page = "ui/TelegyouLookFragment"
patch(page, "public class TelegyouLookFragment extends TelegyouPage {",
"""public class TelegyouLookFragment extends TelegyouPage {
    private static final int PICK_FONT = 27841;
    private boolean fontPending;

    private void chooseFont() {
        if (fontPending) return;
        android.content.Intent picker = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(android.content.Intent.CATEGORY_OPENABLE);
        // Some providers report font files as application/octet-stream.
        picker.setType("*/*");
        picker.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(picker, PICK_FONT);
        } catch (android.content.ActivityNotFoundException e) {
            android.widget.Toast.makeText(getParentActivity(), TelegyouLang.t("Файловый менеджер недоступен"),
                    android.widget.Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, android.content.Intent data) {
        if (requestCode != PICK_FONT) {
            super.onActivityResultFragment(requestCode, resultCode, data);
        } else if (resultCode == android.app.Activity.RESULT_OK && data != null && data.getData() != null) {
            changeFont(data.getData());
        }
    }

    private void changeFont(android.net.Uri uri) {
        if (fontPending) return;
        fontPending = true;
        org.telegram.messenger.Utilities.globalQueue.postRunnable(() -> {
            boolean ok = org.telegram.messenger.TelegyouFont.change(uri);
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                fontPending = false;
                if (ok) {
                    org.telegram.messenger.TelegyouFont.refresh();
                    if (getParentActivity() != null && fragmentView != null) apply();
                }
                android.widget.Toast.makeText(org.telegram.messenger.ApplicationLoader.applicationContext,
                        ok ? TelegyouLang.t("Шрифт обновлён") : TelegyouLang.t("Проверьте файл шрифта. Допустимы TTF, OTF и TTC до 32 МБ"),
                        android.widget.Toast.LENGTH_LONG).show();
            });
        });
    }
""")
patch(page, "        list.addView(designCard);", """        list.addView(designCard);

        list.addView(TelegyouUi.section(c, TelegyouLang.t("Шрифт интерфейса")));
        LinearLayout fontCard = TelegyouUi.card(c);
        String fontName = org.telegram.messenger.TelegyouFont.name();
        fontCard.addView(TelegyouUi.arrowRow(c, TelegyouLang.t("Выбрать шрифт из файлов"),
                fontName.isEmpty() ? "TTF · OTF · TTC" : fontName, this::chooseFont));
        if (!fontName.isEmpty()) {
            fontCard.addView(TelegyouUi.divider(c));
            fontCard.addView(TelegyouUi.arrowRow(c, TelegyouLang.t("Вернуть стандартный шрифт"),
                    "", () -> changeFont(null)));
        }
        list.addView(fontCard);
        list.addView(TelegyouUi.note(c, TelegyouLang.t("До 32 МБ. Из коллекции TTC используется первый шрифт.")));""")
PY
