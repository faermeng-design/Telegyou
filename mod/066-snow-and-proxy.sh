#!/bin/bash
# Падающий снег поверх приложения, сугроб на поле ввода (опадает при нажатии) и бесплатный прокси.
python3 - <<'PY'
import sys, json
sys.path.insert(0, "mod")
from _ascii import install, to_ascii
B = "TMessagesProj/src/main/java/org/telegram/"

def patch(path, anchor, add, name, mark, before=False):
    p = B + path
    try:
        s = open(p, encoding="utf-8").read()
    except FileNotFoundError:
        print("WARNING winter: нет файла " + path)
        return False
    if mark in s:
        print("winter: " + name + " уже есть")
        return True
    if s.count(anchor) != 1:
        print("WARNING winter: место не найдено (" + name + ")")
        return False
    s = s.replace(anchor, (add + anchor) if before else (anchor + add), 1)
    open(p, "w", encoding="utf-8").write(s)
    print("winter: " + name)
    return True

install("TelegyouSnow.java", B + "ui/")
patch("ui/LaunchActivity.java",
      "        frameLayout.addView(drawerLayoutContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));\n",
      "        frameLayout.addView(new TelegyouSnow(this), LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT)); // telegyou:snow\n",
      "падающий снег", "telegyou:snow")

# Снег на поле ввода (накопление и опадание при нажатии)
patch("ui/Components/chat/ChatInputViewsContainer.java",
      """        if (needDrawInAppKeyboard) {
            underKeyboardBackgroundDrawable.draw(canvas);
        }

        super.dispatchDraw(canvas);""",
      """
        if (drawInputBackground && blurredBackgroundDrawable != null) {
            org.telegram.ui.TelegyouSnow.drawInputSnow(canvas, this, blurredBackgroundDrawable.getPaddedBounds()); // telegyou:inputsnow
        }""",
      "сугроб на поле ввода (draw)", "telegyou:inputsnow")

p_civ = B + "ui/Components/chat/ChatInputViewsContainer.java"
try:
    sciv = open(p_civ, encoding="utf-8").read()
    a_touch = "    @Override\n    public boolean onTouchEvent(MotionEvent event) {\n"
    if "telegyou:inputsnow-tap" not in sciv:
        if sciv.count(a_touch) == 1:
            tap_hook = """    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev != null && ev.getAction() == MotionEvent.ACTION_DOWN && blurredBackgroundDrawable != null) {
            org.telegram.ui.TelegyouSnow.onInputTap(this, ev.getX(), ev.getY(), blurredBackgroundDrawable.getPaddedBounds()); // telegyou:inputsnow-tap
        }
        return super.dispatchTouchEvent(ev);
    }

"""
            sciv = sciv.replace(a_touch, tap_hook + a_touch, 1)
            open(p_civ, "w", encoding="utf-8").write(sciv)
            print("winter: нажатие на сугроб поля ввода")
        else:
            print("WARNING winter: место onTouchEvent в ChatInputViewsContainer не найдено")
    else:
        print("winter: нажатие на сугроб уже есть")
except FileNotFoundError:
    print("WARNING winter: ChatInputViewsContainer.java не найден")

# Пауза полноэкранного снега во время быстрой прокрутки: оверлей перестаёт
# инвалидировать весь экран, пока список движется (и возобновляет тик после).
patch("ui/DialogsActivity.java",
      "                public void onScrolled(RecyclerView recyclerView, int dx, int dy) {\n",
      "                    org.telegram.ui.TelegyouSnow.onListScroll(); // telegyou:snowpause\n",
      "пауза снега при прокрутке списка чатов", "telegyou:snowpause")
patch("ui/ChatActivity.java",
      "            public void onScrolled(RecyclerView recyclerView, int dx, int dy) {\n                final ChatActivity chatToUpdate = parentChatActivity != null ? parentChatActivity : ChatActivity.this;\n",
      "                org.telegram.ui.TelegyouSnow.onListScroll(); // telegyou:snowpause\n",
      "пауза снега при прокрутке сообщений", "telegyou:snowpause-chat")

install("TelegyouFreeProxy.java", B + "ui/")
button = '''        add(list, pill(c, org.telegram.messenger.TelegyouLang.t("Бесплатный сервер (авто)"), true, new TelegyouUi.OnClick() {
            @Override
            public void run() {
                askFree();
            }
        }), 14); // telegyou:freeproxy
'''
methods = '''    private void askFree() {
        try {
            org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity());
            b.setTitle(org.telegram.messenger.TelegyouLang.t("Бесплатный сервер"));
            b.setMessage(org.telegram.messenger.TelegyouLang.t("Мод скачает открытый список бесплатных прокси, проверит их и включит самые быстрые. Это не VPN: работает только для Telegyou. Серверы принадлежат посторонним людям: они видят твой IP-адрес и могут показывать спонсорский канал, но не читают сообщения. Скорость и стабильность не гарантируются."));
            b.setPositiveButton(org.telegram.messenger.TelegyouLang.t("Подключить"), new org.telegram.ui.ActionBar.AlertDialog.OnButtonClickListener() {
                @Override
                public void onClick(org.telegram.ui.ActionBar.AlertDialog dialog, int which) {
                    findFree();
                }
            });
            b.setNegativeButton(org.telegram.messenger.TelegyouLang.t("Отмена"), null);
            showDialog(b.create());
        } catch (Throwable ignored) {
        }
    }

    private void findFree() {
        TelegyouFreeProxy.find(new TelegyouFreeProxy.Listener() {
            @Override
            public void progress(int step) {
                if (statusTitle != null && statusInfo != null) {
                    statusTitle.setText(org.telegram.messenger.TelegyouLang.t("Ищу сервер…"));
                    statusInfo.setText(org.telegram.messenger.TelegyouLang.t(step == 0 ? "Скачиваю список" : "Проверяю подключение"));
                }
            }

            @Override
            public void done(int connected, long bestMs) {
                refreshStatus();
                if (connected == 0) {
                    toast(org.telegram.messenger.TelegyouLang.t("Рабочий сервер не нашёлся. Попробуй ещё раз"));
                } else {
                    toast(org.telegram.messenger.TelegyouLang.t("Подключено. Рабочих серверов: ") + connected);
                }
            }
        });
    }

'''
ok = patch("ui/TelegyouProxyFragment.java", "    @Override\n    protected void build(final Context c, LinearLayout list) {\n",
           to_ascii(methods), "поиск бесплатного сервера", "findFree", before=True)
if ok:
    p = B + "ui/TelegyouProxyFragment.java"
    s = open(p, encoding="utf-8").read()
    a = "        add(list, status, 4);\n        refreshStatus();\n"
    if "telegyou:freeproxy" not in s:
        if s.count(a) == 1:
            s = s.replace(a, a + to_ascii(button), 1)
            open(p, "w", encoding="utf-8").write(s)
            print("winter: кнопка бесплатного сервера")
        else:
            print("WARNING winter: место для кнопки прокси не найдено")

T = {
    "Бесплатный сервер (авто)": ["Free server (auto)", "Безкоштовний сервер (авто)"],
    "Бесплатный сервер": ["Free server", "Безкоштовний сервер"],
    "Мод скачает открытый список бесплатных прокси, проверит их и включит самые быстрые. Это не VPN: работает только для Telegyou. Серверы принадлежат посторонним людям: они видят твой IP-адрес и могут показывать спонсорский канал, но не читают сообщения. Скорость и стабильность не гарантируются.":
        ["The mod downloads a public list of free proxies, tests them and enables the fastest ones. This is not a VPN: it works only for Telegyou. The servers belong to strangers: they see your IP address and may show a sponsor channel, but cannot read messages. Speed and stability are not guaranteed.",
         "Мод завантажить відкритий список безкоштовних проксі, перевірить їх і увімкне найшвидші. Це не VPN: працює лише для Telegyou. Сервери належать стороннім людям: вони бачать твою IP-адресу і можуть показувати спонсорський канал, але не читають повідомлення. Швидкість і стабільність не гарантуються."],
    "Ищу сервер…": ["Looking for a server…", "Шукаю сервер…"],
    "Скачиваю список": ["Downloading the list", "Завантажую список"],
    "Проверяю подключение": ["Testing the connection", "Перевіряю підключення"],
    "Рабочий сервер не нашёлся. Попробуй ещё раз": ["No working server found. Try again", "Робочий сервер не знайдено. Спробуй ще раз"],
    "Подключено. Рабочих серверов: ": ["Connected. Working servers: ", "Підключено. Робочих серверов: "],
    "Смахни запись влево, чтобы удалить её из архива.": ["Swipe an entry left to delete it from the archive.", "Змахни запис ліворуч, щоб видалити його з архіву."],
    "Удалить": ["Delete", "Видалити"],
}
d = json.load(open("mod/i18n.json", encoding="utf-8"))
for k, v in T.items():
    d.setdefault(k, v)
json.dump(d, open("mod/i18n.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1)
PY
