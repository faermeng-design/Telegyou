#!/bin/bash
# Telegyou: фото значков и тема в «Внешнем виде», перетаскиваемый пузырь, исправления страницы мода.
set -e
A="TMessagesProj/src/main/assets/telegyou"
mkdir -p "$A/av"
cp mod/telegyou-black.attheme "$A/black.attheme"
pip install --quiet pillow >/dev/null 2>&1 || true
python3 - <<'PY'
from PIL import Image
A = "TMessagesProj/src/main/assets/telegyou"
SRC = [("classic","icon.png"),("snow","icons/snow.jpg"),("tropic","icons/tropic.jpg"),("fluffy","icons/fluffy.jpg"),
       ("bright","icons/bright.jpg"),("neon","icons/neon.jpg"),("drop","icons/drop.jpg"),
       ("gloss","icons/gloss.jpg"),("midnight","icons/midnight.jpg"),("summer","icons/summer.jpg"),
       ("autumn","icons/autumn.jpg"),("spring","icons/spring.jpg"),("winter","icons/winter.jpg"),("soft","mod/soft.jpg")]
for key, src in SRC:
    im = Image.open(src).convert("RGB")
    w, h = im.size
    s = min(w, h)
    im = im.crop(((w-s)//2, (h-s)//2, (w-s)//2+s, (h-s)//2+s))
    k = int(s * 0.08)
    im.crop((k, k, s-k, s-k)).resize((360, 360), Image.LANCZOS).save("%s/av/%s.jpg" % (A, key), quality=86)

import re
def patch(s, old, new, what):
    if old not in s:
        raise SystemExit("Telegyou look: не найдено место: " + what)
    return s.replace(old, new, 1)

def cut(s, start, end, new, what):
    a = s.find(start); b = s.find(end, a + 1)
    if a < 0 or b < 0:
        raise SystemExit("Telegyou look: не найдено место: " + what)
    return s[:a] + new + s[b:]

p = A + "/index.html"
s = open(p, encoding="utf-8").read()
if "telegyou look" not in s:
    s = patch(s, "script-src 'unsafe-inline'", "script-src 'unsafe-inline'; img-src file:", "CSP")
    s = patch(s, "</style>", """  /* telegyou look */
  #dock-bar, #dock-bar .nav-btn, #nav-glass-pill { touch-action: none; }
  .av-img { display: block; object-fit: cover; }
  .wide-btn { width: 100%; justify-content: center; padding: 13px; margin-bottom: 10px; }
  .swatch-btn { color: inherit; font-family: inherit; }
  body.light-mode .avatar-label { color: #fff !important; -webkit-text-fill-color: #fff; background: rgba(0, 0, 0, 0.62); }
  .toast { width: max-content; max-width: calc(100% - 32px); white-space: normal; text-align: center; border-radius: 18px; color: #fff; transform: translateX(-50%) translateY(-160px); }
  .toast.show { transform: translateX(-50%) translateY(0); }
  .drag-hint { width: max-content; margin: 0 auto 6px; padding: 3px 10px; border-radius: 999px; background: var(--dock-bg); backdrop-filter: blur(12px); -webkit-backdrop-filter: blur(12px); }
</style>""", "CSS")
    s = cut(s, "const AVATARS = [", "const COLORS = [", """const AVATARS = [
  ['classic','Классика'],['snow','Снежная'],['tropic','Тропики'],['fluffy','Пушистик'],['bright','Яркая'],['neon','Неон'],
  ['drop','Капля'],['gloss','Глянец'],['midnight','Полночь'],['summer','Лето'],['autumn','Осень'],['spring','Весна'],
  ['winter','Зима'],['soft','Объёмная']
].map(a => ({ id: a[0], name: a[1] }));
let pickedIcon = null;

""", "AVATARS")
    s = cut(s, "function renderAvatarSVG(", "function applyTheme()", """function renderAvatarSVG(avId, size = 104) {
  const av = AVATARS.find(a => a.id === avId) || AVATARS[0];
  return `<img class="av-img" src="av/${av.id}.jpg" alt="${av.name}" draggable="false" style="width:${size}px;height:${size}px;max-width:100%;">`;
}

function pickIcon(id) { pickedIcon = id; render(); }

function saveIcon() {
  const id = pickedIcon || state.avatar;
  if (NATIVE) NATIVE.setIcon(AVATARS.findIndex(a => a.id === id));
  state.avatar = id; pickedIcon = null; saveState(); render();
  showToast('Готово! Значок на рабочем столе сменится через несколько секунд');
}

function useBlackTheme() {
  if (!NATIVE) { showToast('Доступно внутри Telegram'); return; }
  NATIVE.applyTheme();
}

function goBack() {
  const open = document.querySelector('.modal-backdrop.open');
  if (open) open.classList.remove('open'); else state.subView = null;
  render();
}

""", "renderAvatarSVG")
    s = patch(s, """  { id: 'white', name: 'Белый', hex: '#FFFFFF', rgb: '255, 255, 255', light: true }
];""", """  { id: 'white', name: 'Белый', hex: '#FFFFFF', rgb: '255, 255, 255', light: true },
  { id: 'raspberry', name: 'Малина', hex: '#E11D74', rgb: '225, 29, 116' },
  { id: 'lavender', name: 'Лаванда', hex: '#C4B5FD', rgb: '196, 181, 253' },
  { id: 'emerald', name: 'Изумруд', hex: '#10B981', rgb: '16, 185, 129' }
];""", "COLORS")
    s = patch(s, """  { id: 'stop', label: 'Кирпич', icon: '⛔' }
];""", """  { id: 'stop', label: 'Кирпич', icon: '⛔' },
  { id: 'wind', label: 'Ветер', icon: '💨' },
  { id: 'fire', label: 'Огонь', icon: '🔥' },
  { id: 'hole', label: 'Дыра', icon: '🕳' },
  { id: 'warn', label: 'Внимание', icon: '⚠️' },
  { id: 'x', label: 'Икс', icon: '✖️' },
  { id: 'erase', label: 'Стёрто', icon: '⌫' },
  { id: 'empty', label: 'Пусто', icon: '∅' }
];""", "MARKS")
    s = patch(s, "onclick=\"state.avatar='${av.id}';saveState();render();\"", "onclick=\"pickIcon('${av.id}')\"", "avatar click")
    s = patch(s, "${state.avatar === av.id ? 'active' : ''}", "${(pickedIcon || state.avatar) === av.id ? 'active' : ''}", "avatar active")
    s = patch(s, '<div class="section-label">ЦВЕТ</div>', """${pickedIcon && pickedIcon !== state.avatar ? '<button class="update-btn" onclick="saveIcon()">Поставить этот значок</button>' : ''}
      <div class="section-label">ЦВЕТ</div>""", "theme button")
    s = patch(s, "    blockedTotal = s.blocked;", "    blockedTotal = s.blocked;\n    if (AVATARS[s.icon]) state.avatar = AVATARS[s.icon].id;", "sync icon")
    s = patch(s, "function switchTab(idx) {\n", "function switchTab(idx) {\n  pickedIcon = null;\n  const sc = document.getElementById('screen'); if (sc) sc.scrollTop = 0;\n", "switchTab")
    s = cut(s, "function setupDockDrag() {", "function render() {", """function setupDockDrag() {
  const bar = document.getElementById('dock-bar');
  const pill = document.getElementById('nav-glass-pill');
  let pointer = null, startX = 0, dragging = false, swallow = false;

  const place = (clientX) => {
    const rect = bar.getBoundingClientRect();
    const w = pill.offsetWidth;
    const x = Math.max(0, Math.min(3 * w, clientX - rect.left - pill.offsetLeft - bar.clientLeft - w / 2));
    const idx = Math.round(x / w);
    pill.style.transform = `translateX(${x}px)`;
    document.querySelectorAll('.nav-btn').forEach((b, i) => b.classList.toggle('active', i === idx));
    return idx;
  };

  bar.addEventListener('pointerdown', (e) => {
    if (pointer !== null) return;
    pointer = e.pointerId; startX = e.clientX; dragging = false; swallow = false;
  });
  bar.addEventListener('pointermove', (e) => {
    if (e.pointerId !== pointer) return;
    if (!dragging) {
      if (Math.abs(e.clientX - startX) < 8) return;
      dragging = true;
      try { bar.setPointerCapture(pointer); } catch (_) {}
      pill.style.transition = 'none';
    }
    place(e.clientX);
  });
  const finish = (e, cancelled) => {
    if (e.pointerId !== pointer) return;
    pointer = null;
    if (!dragging) return;
    dragging = false;
    pill.style.transition = '';
    const idx = cancelled ? state.tab : place(e.clientX);
    swallow = true;
    setTimeout(() => { swallow = false; }, 60);
    if (idx !== state.tab) switchTab(idx); else updateDockPill(idx);
  };
  bar.addEventListener('pointerup', (e) => finish(e, false));
  bar.addEventListener('pointercancel', (e) => finish(e, true));
  bar.addEventListener('click', (e) => { if (swallow) { e.stopPropagation(); e.preventDefault(); } }, true);
}

""", "dock")
    s = patch(s, "function render() {\n  applyTheme();", """function reportChrome() {
  if (!NATIVE) return;
  const light = document.body.classList.contains('light-mode');
  const bg = BACKGROUNDS.find(b => b.id === state.bg) || BACKGROUNDS[0];
  const sub = Boolean(state.subView) || Boolean(document.querySelector('.modal-backdrop.open'));
  NATIVE.chrome(sub, light ? '#F5F5F7' : bg.bg, light);
}

function render() {
  applyTheme();
  reportChrome();""", "render")
    s = patch(s, "  renderNotifs();\n  document.getElementById('notif-modal').classList.add('open');", "  renderNotifs();\n  document.getElementById('notif-modal').classList.add('open');\n  reportChrome();", "modal open")
    s = patch(s, "  document.getElementById(id).classList.remove('open');", "  document.getElementById(id).classList.remove('open');\n  reportChrome();", "modal close")
    open(p, "w", encoding="utf-8").write(s)

p = "TMessagesProj/src/main/java/org/telegram/ui/TelegyouWebFragment.java"
s = open(p, encoding="utf-8").read()
if "telegyou look" not in s:
    s = patch(s, "import org.telegram.messenger.AndroidUtilities;", """import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.ui.ActionBar.Theme;""", "imports")
    s = patch(s, "    private boolean loaded;\n", """    private boolean loaded;
    // telegyou look
    private volatile boolean inSubPage;
""", "fields")
    s = patch(s, "    @Override\n    public void onResume() {", """    @Override
    public boolean onBackPressed(boolean invoked) {
        if (inSubPage && web != null) {
            if (invoked) {
                inSubPage = false;
                web.evaluateJavascript("goBack()", null);
            }
            return false;
        }
        return super.onBackPressed(invoked);
    }

    private void useBlackTheme() {
        try {
            java.io.File file = new java.io.File(ApplicationLoader.getFilesDirFixed(), "telegyou-black-source.attheme");
            try (java.io.InputStream in = ApplicationLoader.applicationContext.getAssets().open("telegyou/black.attheme");
                 java.io.OutputStream out = new java.io.FileOutputStream(file)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
            }
            Theme.ThemeInfo info = Theme.applyThemeFile(file, "Telegyou Black", null, false);
            if (info == null) {
                toast("Не удалось применить тему");
                return;
            }
            ApplicationLoader.applicationContext.getSharedPreferences("themeconfig", Context.MODE_PRIVATE)
                    .edit().putString("lastDayTheme", info.getKey()).apply();
            Theme.turnOffAutoNight(this);
            if (getParentLayout() != null) {
                getParentLayout().rebuildAllFragmentViews(false, false);
            }
            toast("Тема Telegyou Black применена");
        } catch (Throwable t) {
            FileLog.e(t);
            toast("Не удалось применить тему");
        }
    }

    private void toast(String text) {
        if (web != null) {
            web.evaluateJavascript("showToast(" + JSONObject.quote(text) + ")", null);
        }
    }

    @Override
    public void onResume() {""", "methods")
    if "public boolean isLightStatusBar" not in s:
        s = patch(s, "    private void useBlackTheme() {", """    @Override
    public boolean isLightStatusBar() {
        return lightPage;
    }

    private void useBlackTheme() {""", "light status bar")
    s = patch(s, '                o.put("blocked", GhostMode.blocked());', """                o.put("blocked", GhostMode.blocked());
                o.put("icon", TelegyouIconFragment.currentIndex(ApplicationLoader.applicationContext));""", "load icon")
    s = patch(s, "        @JavascriptInterface\n        public void open(final String page) {", """        @JavascriptInterface
        public void setIcon(int v) {
            if (v >= 0 && v < org.telegram.messenger.TelegyouIcons.LIST.length) {
                TelegyouIconFragment.apply(ApplicationLoader.applicationContext, v);
            }
        }

        @JavascriptInterface
        public void applyTheme() {
            AndroidUtilities.runOnUIThread(() -> {
                if (web != null) {
                    useBlackTheme();
                }
            });
        }

        @JavascriptInterface
        public void chrome(final boolean sub, final String color, final boolean light) {
            inSubPage = sub;
            AndroidUtilities.runOnUIThread(() -> {
                if (web == null || fragmentView == null) {
                    return;
                }
                lightPage = light;
                try {
                    fragmentView.setBackgroundColor(Color.parseColor(color));
                } catch (Throwable ignored) {
                }
                if (getParentActivity() != null) {
                    AndroidUtilities.setLightStatusBar(getParentActivity().getWindow(), light);
                }
            });
        }

        @JavascriptInterface
        public void open(final String page) {""", "bridge")
    open(p, "w", encoding="utf-8").write(s)

# 11 значков вместо 10
p = "TMessagesProj/src/main/java/org/telegram/ui/TelegyouIconFragment.java"
s = open(p, encoding="ascii").read()
def esc(t):
    return "".join(c if ord(c) < 128 else "\\u%04x" % ord(c) for c in t)
for a, b in ((esc("из 10 иконок"), esc("из 11 иконок")), ("из 10 иконок", esc("из 11 иконок"))):
    s = s.replace(a, b)
open(p, "w", encoding="ascii").write(s)
print("Telegyou look: фото, тема и пузырь подключены")
PY
