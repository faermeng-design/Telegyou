#!/bin/bash
# Telegyou: исправления — белая вспышка при отправке, квадраты при свайпе чата,
# гирлянда поверх текста, белый акцент, свои цвета, «Удалить всё» в архиве, аватарка.
mkdir -p TMessagesProj/src/main/assets/telegyou
cp mod/telegyou-avatar.jpg TMessagesProj/src/main/assets/telegyou/avatar.jpg
cp mod/telegyou-black.attheme TMessagesProj/src/main/assets/telegyou/black.attheme
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import to_ascii, install
B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouColors.java", B + "messenger/")
install("TelegyouColorsUi.java", B + "ui/")

def edit(path, old, new, name, count=1):
    p = path if path.startswith("TMessagesProj") else B + path
    try:
        s = open(p, encoding="utf-8").read()
    except FileNotFoundError:
        print("WARNING bugfix: нет файла " + p)
        return
    if s.count(old) != count:
        old2 = to_ascii(old)
        if s.count(old2) != count:
            print("WARNING bugfix: место не найдено (" + name + ")")
            return
        old = old2
    if p.endswith(".java"):
        new = to_ascii(new)
    open(p, "w", encoding="utf-8").write(s.replace(old, new))
    print("bugfix: " + name)

# 1. белая вспышка при отправке: прозрачный цвет (0) не накладывался на белую заготовку
edit("ui/ActionBar/MessageDrawable.java",
     "if (transitionDrawableColor != color) {",
     "if (transitionDrawableColor != color || color == 0) {", "вспышка при отправке")

# 2. свайп чата: уголок справа рисуется цветом карточки
edit("ui/Cells/DialogCell.java",
     """                Theme.dialogs_pinnedPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider));
                rect.set(getMeasuredWidth() - dp(64), 0, getMeasuredWidth(), getMeasuredHeight());""",
     """                Theme.dialogs_pinnedPaint.setColor(org.telegram.messenger.TelegyouExpressive.rowColor(this, Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)));
                rect.set(getMeasuredWidth() - dp(64), 0, getMeasuredWidth(), getMeasuredHeight());""",
     "свайп чата")

# 3. гирлянда не залезает на чаты и кнопки
edit("ui/MainTabsActivity.java",
     "        TelegyouGarland.strip(contentView, TelegyouGarland.EDGE_BOTTOM, AndroidUtilities.navigationBarHeight + AndroidUtilities.dp(58), 5, 0.85f); // telegyou:newyear\n",
     """        TelegyouGarland.strip(contentView, TelegyouGarland.EDGE_BOTTOM, AndroidUtilities.navigationBarHeight + AndroidUtilities.dp(58), 5, 0.85f); // telegyou:newyear
        AndroidUtilities.runOnUIThread(() -> { // telegyou:bugfix обновить старую тему Black
            if (org.telegram.messenger.TelegyouDesignSwitch.refreshBlack() && getParentLayout() != null) {
                getParentLayout().rebuildAllFragmentViews(false, false);
            }
        }, 800);
""", "гирлянда у нижней панели и обновление темы")
edit("ui/TelegyouPage.java",
     "TelegyouGarland.strip(root, TelegyouGarland.EDGE_TOP, AndroidUtilities.statusBarHeight, 9, 1f);",
     "TelegyouGarland.strip(root, TelegyouGarland.EDGE_TOP, AndroidUtilities.statusBarHeight - AndroidUtilities.dp(4), 3, 0.7f);",
     "гирлянда на страницах мода")

# 4. белый и серый акцент: без серой дымки, бегунок и галочка видны
edit("ui/TelegyouUi.java",
     """            p.setColor(0xFFFFFFFF);
            canvas.drawCircle(x, getHeight() / 2f, rad, p);""",
     """            int ac = TelegyouTheme.accent();
            boolean paleAccent = 0.299f * Color.red(ac) + 0.587f * Color.green(ac) + 0.114f * Color.blue(ac) > 190;
            p.setColor(paleAccent && k > 0.5f ? 0xFF222226 : 0xFFFFFFFF);
            canvas.drawCircle(x, getHeight() / 2f, rad, p);""", "бегунок на белом")
edit("ui/TelegyouUi.java",
     "            int strength = gl ? 120 : 38;\n",
     """            int strength = gl ? 120 : 38;
            float[] hsv = new float[3];
            Color.colorToHSV(acc, hsv);
            if (hsv[1] < 0.25f) {
                strength /= 4; // белый и графит не заливают фон серым
            }
""", "фон при белом акценте")
edit("ui/TelegyouLookFragment.java",
     "TelegyouUi.mix(TelegyouTheme.ACCENTS[index], Color.WHITE, 0.0f) == Color.WHITE ? Color.BLACK : Color.WHITE",
     "0.299f * Color.red(TelegyouTheme.ACCENTS[index]) + 0.587f * Color.green(TelegyouTheme.ACCENTS[index]) + 0.114f * Color.blue(TelegyouTheme.ACCENTS[index]) > 175 ? Color.BLACK : Color.WHITE",
     "галочка на белом")

# 5. свои цвета
edit("ui/TelegyouLookFragment.java",
     """        bgs.addView(grid(c, bgCols, TelegyouTheme.BGS.length, true));
        list.addView(bgs);
""", """        bgs.addView(grid(c, bgCols, TelegyouTheme.BGS.length, true));
        list.addView(bgs);
        TelegyouColorsUi.add(c, list, new Runnable() {
            @Override
            public void run() {
                if (getParentLayout() != null) {
                    getParentLayout().rebuildAllFragmentViews(false, false);
                }
                apply();
            }
        });
""", "разделы цветов")
T = "ui/ActionBar/Theme.java"
edit(T, "        currentColors = colors;\n        if (!messages) {",
     "        org.telegram.messenger.TelegyouColors.apply(colors); // telegyou:colors\n        currentColors = colors;\n        if (!messages) {",
     "цвета в таблице темы")
edit(T, "    private static int getColorFromTable(SparseIntArray currentColors, int key, boolean[] isDefault) {\n",
     """    private static int getColorFromTable(SparseIntArray currentColors, int key, boolean[] isDefault) {
        Integer own = org.telegram.messenger.TelegyouColors.override(key, currentColors); // telegyou:colors
        if (own != null) {
            return own;
        }
""", "свои цвета поверх темы")

# 6. страница мода: «Удалить всё» в архиве и вход в свои цвета
edit("ui/TelegyouWebFragment.java",
     "        @JavascriptInterface\n        public void setSnow(boolean value) {",
     """        @JavascriptInterface
        public void clearArchive() {
            TelegyouDeletedArchive.clear();
        }

        @JavascriptInterface
        public void setSnow(boolean value) {""", "мост: удалить всё")
edit("ui/TelegyouWebFragment.java", 'if ("close".equals(page)) {',
     'if ("colors".equals(page)) {\n                    presentFragment(new TelegyouLookFragment());\n                } else if ("close".equals(page)) {', "открыть цвета")
H = "TMessagesProj/src/main/assets/telegyou/index.html"
edit(H, """      <div id="archive-list">${archiveListHTML()}</div>""",
     """      ${state.archiveItems.length ? `<button id="arch-clear" style="width:100%;margin:0 0 12px;padding:14px;border:0;border-radius:18px;background:#D32F2F;color:#fff;-webkit-text-fill-color:#fff;font-size:16px;font-weight:700;" onclick="askClearArchive(this)">Удалить всё (${state.archiveItems.length})</button>` : ''}
      <div id="archive-list">${archiveListHTML()}</div>""", "веб: кнопка удалить всё")
edit(H, "function attachArchiveSwipe() {", """let clearArmed = 0;
function askClearArchive(btn) {
  if (Date.now() - clearArmed > 4000) {
    clearArmed = Date.now();
    btn.textContent = 'Нажми ещё раз — удалить всё навсегда';
    setTimeout(() => { if (btn.isConnected && Date.now() - clearArmed >= 4000) btn.textContent = `Удалить всё (${state.archiveItems.length})`; }, 4100);
    return;
  }
  clearArmed = 0;
  if (NATIVE && NATIVE.clearArchive) NATIVE.clearArchive();
  state.archiveItems = [];
  saveState(); render();
  showToast('Архив очищен');
}

function attachArchiveSwipe() {""", "веб: удалить всё")
edit(H, """          <p class="subtext">Цвет, фон и иконка приложения.</p>
        </div>
""", """          <p class="subtext">Цвет, фон и иконка приложения.</p>
        </div>
      </div>
      <div class="card row-card" onclick="nativeOpen('colors')">
        <div class="icon-badge" style="margin:0;">🌈</div>
        <div>
          <div class="tile-title">Свои цвета Telegram</div>
          <p class="subtext">Сообщения, текст, ссылки, список чатов, фон</p>
        </div>
      </div>
""", "веб: свои цвета")
edit(H, '<div class="drag-hint">Тяни пузырь ↔</div>',
     '<style>@keyframes tgyHintOut{to{opacity:0;visibility:hidden}}</style><div class="drag-hint" style="pointer-events:none;animation:tgyHintOut .6s 3.5s forwards">Тяни пузырь ↔</div>',
     "веб: подсказка не закрывает кнопки")
PY
