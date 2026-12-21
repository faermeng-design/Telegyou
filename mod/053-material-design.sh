#!/bin/bash
# Дизайн Telegyou (Material 3 Expressive в списке чатов) + переключатель + плитки «Дизайн» и «Расшифровка».
python3 - <<'PY'
import sys, os
sys.path.insert(0, "mod")
from _ascii import to_ascii, install
B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouExpressive.java", B + "messenger/")
install("TelegyouMotionBlur.java", B + "messenger/")
install("TelegyouDesignFragment.java", B + "ui/")
install("TelegyouCallView.java", B + "ui/")
install("TelegyouVideoView.java", B + "ui/")

# поле ввода: цвет мода только при включённом дизайне
p = B + "ui/Components/ChatActivityEnterView.java"
s = open(p, encoding="utf-8").read()
a = s.count("org.telegram.messenger.TelegyouTheme.accent()")
o = s.count("org.telegram.messenger.TelegyouTheme.onAccent()")
s = s.replace("org.telegram.messenger.TelegyouTheme.accent()", "org.telegram.messenger.TelegyouExpressive.inputAccent()")
s = s.replace("org.telegram.messenger.TelegyouTheme.onAccent()", "org.telegram.messenger.TelegyouExpressive.inputOnAccent()")
open(p, "w", encoding="utf-8").write(s)
print("design: поле ввода, мест =", a + o)

# список чатов: карточки
p = B + "ui/DialogsActivity.java"
s = open(p, encoding="utf-8").read()
anchor = "            viewPage.listView = new DialogsRecyclerView(context, viewPage);\n"
if "TelegyouExpressive.attachDialogs" in s:
    print("design: список чатов уже готов")
elif s.count(anchor) != 1:
    print("WARNING design: место в DialogsActivity не найдено")
else:
    s = s.replace(anchor, anchor + "            org.telegram.messenger.TelegyouExpressive.attachDialogs(viewPage.listView);\n", 1)
    hook = "                public void onScrolled(RecyclerView recyclerView, int dx, int dy) {\n"
    if hook in s and "TelegyouMotionBlur.onFastScroll" not in s:
        s = s.replace(hook, hook + "                    org.telegram.messenger.TelegyouMotionBlur.onFastScroll(recyclerView, dy, org.telegram.messenger.TelegyouMotionBlur.LIST);\n", 1)
    open(p, "w", encoding="utf-8").write(s)
    print("design: карточки и экономный motion blur подключены в списке чатов")

# Основной список сообщений в чате: RenderEffect только на быстрых прокрутках.
p = B + "ui/ChatActivity.java"
s = open(p, encoding="utf-8").read()
chat_hook = "            public void onScrolled(RecyclerView recyclerView, int dx, int dy) {\n                final ChatActivity chatToUpdate = parentChatActivity != null ? parentChatActivity : ChatActivity.this;\n"
if "TelegyouMotionBlur.CHATS" not in s and s.count(chat_hook) == 1:
    s = s.replace(chat_hook, chat_hook + "                org.telegram.messenger.TelegyouMotionBlur.onFastScroll(recyclerView, dy, org.telegram.messenger.TelegyouMotionBlur.CHATS);\n", 1)
    open(p, "w", encoding="utf-8").write(s)
    print("design: motion blur подключён к быстрым прокруткам чата")
elif "TelegyouMotionBlur.CHATS" in s:
    print("design: motion blur в чате уже подключён")
else:
    print("WARNING design: не найден обработчик прокрутки списка сообщений")

# плитки в настройках мода
p = B + "ui/TelegyouSettingsFragment.java"
s = open(p, encoding="utf-8").read()
MIC = "M12,14c1.66,0 2.99,-1.34 2.99,-3L15,5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3zM17.3,11c0,3 -2.54,5.1 -5.3,5.1S6.7,14 6.7,11L5,11c0,3.41 2.72,6.23 6,6.72L11,21h2v-3.28c3.28,-0.48 6,-3.3 6,-6.72h-1.7z"
STAR = "M19,9l1.25,-2.75L23,5l-2.75,-1.25L19,1l-1.25,2.75L15,5l2.75,1.25L19,9zM11.5,9.5L9,4L6.5,9.5L1,12l5.5,2.5L9,20l2.5,-5.5L17,12l-5.5,-2.5zM19,15l-1.25,2.75L15,19l2.75,1.25L19,23l1.25,-2.75L23,19l-2.75,-1.25L19,15z"
def tile(var, icon, title, sub, frag):
    return '''View %s = tile(c, "%s", "%s", %s, new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new %s());
            }
        });
        ''' % (var, icon, title, sub, frag)
n = 0
if "TelegyouDesignFragment" in s:
    print("design: плитки уже есть")
else:
    a1 = "list.addView(row2(c, t7, new android.view.View(c)));"
    a2 = "list.addView(row2(c, tPet, new android.view.View(c)));"
    if s.count(a1) == 1:
        s = s.replace(a1, to_ascii(tile("tVoice", MIC, "Расшифровка", "TelegyouDesignFragment.Voice.shortStatus()", "TelegyouDesignFragment.Voice")) + "list.addView(row2(c, t7, tVoice));", 1)
        n += 1
    else:
        print("WARNING design: место для плитки «Расшифровка» не найдено")
    if s.count(a2) == 1:
        s = s.replace(a2, to_ascii(tile("tDesign", STAR, "Дизайн", "TelegyouDesignFragment.shortStatus()", "TelegyouDesignFragment")) + "list.addView(row2(c, tPet, tDesign));", 1)
        n += 1
    else:
        print("WARNING design: место для плитки «Дизайн» не найдено")
    open(p, "w", encoding="utf-8").write(s)
    print("design: плиток добавлено =", n)

# Нижняя панель вкладок: стиль M3 Expressive (тональный контейнер + акцентная таблетка)
p = B + "ui/MainTabsActivity.java"
if os.path.exists(p):
    s = open(p, encoding="utf-8").read()
    a = "        tabsView.setBackground(tabsViewBackground);\n"
    if "TelegyouExpressive.styleTabs" in s:
        print("design: нижняя панель уже готова")
    elif s.count(a) != 1:
        print("WARNING design: место нижней панели не найдено")
    else:
        s = s.replace(a, a + "        org.telegram.messenger.TelegyouExpressive.styleTabs(tabsView, tabsViewBackground, DialogsActivity.MAIN_TABS_MARGIN);\n", 1)
        open(p, "w", encoding="utf-8").write(s)
        print("design: нижняя панель M3 Expressive")
else:
    print("WARNING design: MainTabsActivity.java не найден")
PY
