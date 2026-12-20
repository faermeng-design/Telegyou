#!/bin/bash
# Telegyou: подключение в новый веб-экран настроек:
# 1) интерактивный питомец в фоне (лицо, настроение, погладить/покормить + переход в TelegyouPetFragment)
# 2) квесты открываются из профиля (кнопка-кубок), плитка убрана
# 3) плитка владельца «Выдача бейджей» (TelegyouBadgeAdmin, gate isOwner 8512557198)
# 4) обновлённое название плитки «Стиль и чаты» с живым статусом дизайна
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import to_ascii

# ---- 1. TelegyouWebFragment.java: мост load(), petAction() и open() ----
J = "TMessagesProj/src/main/java/org/telegram/ui/TelegyouWebFragment.java"
s = open(J, encoding="utf-8").read()

if "telegyou:webfeatures" not in s:
    a_load = '                o.put("blocked", GhostMode.blocked());'
    n_load = '''                o.put("blocked", GhostMode.blocked());
                o.put("isOwner", TelegyouBadgeAdmin.isOwner(currentAccount)); // telegyou:webfeatures
                o.put("designStatus", TelegyouDesignFragment.shortStatus());
                try {
                    android.content.Context ctx = ApplicationLoader.applicationContext;
                    String[] pm = org.telegram.messenger.NotificationsService.mood(ctx);
                    o.put("petName", org.telegram.messenger.NotificationsService.petName(ctx));
                    o.put("petFace", pm[0]);
                    o.put("petMood", pm[1]);
                    o.put("petBgOn", org.telegram.messenger.MessagesController.getGlobalNotificationsSettings().getBoolean("pushService", true));
                } catch (Throwable ignored) {}'''
    if s.count(a_load) != 1:
        raise SystemExit("webfeatures: место load() не найдено")
    s = s.replace(a_load, to_ascii(n_load), 1)

    a_bridge = "        @JavascriptInterface\n        public void open(final String page) {"
    n_bridge = '''        @JavascriptInterface
        public void petAction(final String kind) {
            try {
                android.content.Context ctx = ApplicationLoader.applicationContext;
                String act = "feed".equals(kind)
                        ? org.telegram.messenger.NotificationsService.ACT_FEED
                        : org.telegram.messenger.NotificationsService.ACT_PET;
                org.telegram.messenger.NotificationsService.send(ctx, act);
                AndroidUtilities.runOnUIThread(() -> {
                    if (web != null && loaded) {
                        web.evaluateJavascript("refreshFromNative()", null);
                    }
                }, 150);
            } catch (Throwable ignored) {}
        }

        @JavascriptInterface
        public void open(final String page) {'''
    if s.count(a_bridge) != 1:
        raise SystemExit("webfeatures: место Bridge.petAction не найдено")
    s = s.replace(a_bridge, n_bridge, 1)

    a_open = '} else if ("plugins".equals(page)) {'
    n_open = '''} else if ("pet".equals(page)) {
                    presentFragment(new TelegyouPetFragment());
                } else if ("quests".equals(page)) {
                    presentFragment(new TelegyouQuestsFragment());
                } else if ("badges".equals(page)) {
                    if (TelegyouBadgeAdmin.isOwner(currentAccount)) presentFragment(new TelegyouBadgeAdmin());
                } else if ("plugins".equals(page)) {'''
    if s.count(a_open) != 1:
        raise SystemExit("webfeatures: место open() не найдено")
    s = s.replace(a_open, to_ascii(n_open), 1)
    open(J, "w", encoding="utf-8").write(s)
    print("webfeatures: мост TelegyouWebFragment обновлён")
else:
    print("webfeatures: мост уже обновлён")

# ---- 2. index.html: синхронизация, питомец, квесты, владелец, стиль ----
H = "TMessagesProj/src/main/assets/telegyou/index.html"
h = open(H, encoding="utf-8").read()

if "telegyou:webfeatures" in h:
    print("webfeatures: index.html уже обновлён")
    raise SystemExit(0)

a_state = "  archiveItems: [],\n"
n_state = """  archiveItems: [],
  isOwner: false,
  designStatus: 'Material 3 Expressive',
  petName: 'Пипа',
  petFace: '(^_^)',
  petMood: 'Всё хорошо',
  petBgOn: true,
"""
if h.count(a_state) != 1:
    raise SystemExit("webfeatures: state не найден")
h = h.replace(a_state, n_state, 1)

a_sync = "    state.archive_notify = Boolean(s.archive_notify);\n"
n_sync = """    state.archive_notify = Boolean(s.archive_notify);
    state.isOwner = Boolean(s.isOwner);
    if (s.designStatus) state.designStatus = s.designStatus;
    if (s.petName) state.petName = s.petName;
    if (s.petFace) state.petFace = s.petFace;
    if (s.petMood) state.petMood = s.petMood;
    if (typeof s.petBgOn === 'boolean') state.petBgOn = s.petBgOn;
"""
if h.count(a_sync) != 1:
    raise SystemExit("webfeatures: syncFromNative не найден")
h = h.replace(a_sync, n_sync, 1)

a_fn = "function nativeOpen(page) {"
n_fn = """function quickPet(kind, ev) {
  if (ev) ev.stopPropagation();
  if (NATIVE && NATIVE.petAction) {
    NATIVE.petAction(kind);
    if (NATIVE.vibrate) NATIVE.vibrate();
    showToast(kind === 'feed' ? 'Покормили питомца!' : 'Погладили питомца!');
  } else {
    showToast('Доступно внутри Telegram');
  }
}
function nativeOpen(page) {"""
if h.count(a_fn) != 1:
    raise SystemExit("webfeatures: nativeOpen не найден")
h = h.replace(a_fn, n_fn, 1)

a_des = """<div class="tile-title">${T('Дизайн')}</div>
            <p class="subtext">${T('Glassmorphism и M3 Expressive')}</p>"""
n_des = """<div class="tile-title">${T('Стиль и чаты')}</div>
            <p class="subtext">${esc(state.designStatus)}</p>"""
# The settings-layout module may already have renamed this entry to Внешний вид.
# Support both source layouts so one optional copy change cannot abort the
# pet/developer menu integration below.
a_appearance = """<div class="tile-title">${T('Внешний вид')}</div>
            <p class="subtext">${T('Цвета, иконки, тема, снег и эффекты')}</p>"""
n_appearance = """<div class="tile-title">${T('Стиль и чаты')}</div>
            <p class="subtext">${esc(state.designStatus)}</p>"""
if h.count(a_des) == 1:
    h = h.replace(a_des, n_des, 1)
elif h.count(a_appearance) == 1:
    h = h.replace(a_appearance, n_appearance, 1)
else:
    print("webfeatures: design subtitle rename skipped; settings tile remains intact")

PAW_SVG = '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="6.5" cy="9.5" r="1.5"/><circle cx="10" cy="6.5" r="1.5"/><circle cx="14" cy="6.5" r="1.5"/><circle cx="17.5" cy="9.5" r="1.5"/><path d="M8.5 14.5c1-1.3 2.2-2 3.5-2s2.5.7 3.5 2c1.2 1.5 2 3 1.3 4.3-.6 1.1-2 1.2-4.8 1.2s-4.2-.1-4.8-1.2c-.7-1.3.1-2.8 1.3-4.3z"/></svg>'
QUEST_SVG = '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2"/></svg>'
CROWN_SVG = '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M3 17l-1-9 5.5 4L12 4l4.5 8L22 8l-1 9H3z"/><line x1="4" y1="20" x2="20" y2="20"/></svg>'

a_mark = "      <!-- telegyou:settingsmerge -->"
n_mark = '''      <div class="card" onclick="nativeOpen('pet')" style="cursor:pointer;">
        <div style="display:flex;align-items:center;justify-content:space-between;gap:12px;">
          <div style="display:flex;align-items:center;gap:12px;min-width:0;">
            <div class="icon-badge" style="margin:0;font-size:15px;font-weight:700;width:44px;height:44px;flex-shrink:0;">''' + PAW_SVG + '''</div>
            <div style="min-width:0;">
              <div class="tile-title">${esc(state.petFace)} ${esc(state.petName)}</div>
              <p class="subtext">${esc(T(state.petMood))} • ${T(state.petBgOn ? 'фон активен' : 'фон выкл')}</p>
            </div>
          </div>
          <span class="subtext" style="font-size:12px;font-weight:600;">${T('Настроить')} ›</span>
        </div>
        <div style="display:flex;gap:8px;margin-top:12px;">
          <button class="swatch-btn" style="flex:1;padding:9px 10px;font-size:13px;font-weight:700;" onclick="quickPet('pet',event)">${T('Погладить')}</button>
          <button class="swatch-btn" style="flex:1;padding:9px 10px;font-size:13px;font-weight:700;" onclick="quickPet('feed',event)">${T('Покормить')}</button>
        </div>
      </div>

      <!-- квесты перенесены в профиль (кнопка-кубок в шапке своего профиля) -->

      ${state.isOwner ? `<div class="card row-card" onclick="nativeOpen('badges')">
        <div class="icon-badge" style="margin:0;">''' + CROWN_SVG + '''</div>
        <div><div class="tile-title">${T('Панель владельца')}</div><p class="subtext">${T('Бейджи и проверка стриков')}</p></div>
      </div>` : ''}

      <!-- telegyou:settingsmerge -->
      <!-- telegyou:webfeatures -->'''

if h.count(a_mark) != 1:
    raise SystemExit("webfeatures: метка settingsmerge в index.html не найдена")
h = h.replace(a_mark, n_mark, 1)

open(H, "w", encoding="utf-8").write(h)
print("webfeatures: index.html обновлён")
PY
echo "webfeatures: готово"

