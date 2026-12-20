#!/bin/bash
# Telegyou: пункты нативной страницы «Все настройки» (TelegyouSettingsFragment)
# переехали прямо на главный экран веб-страницы мода. Сама страница
# «Все настройки» остаётся доступной для поиска.
set -e
python3 - <<'PY'
P = "TMessagesProj/src/main/assets/telegyou/index.html"
h = open(P, encoding="utf-8").read()

MARK = "telegyou:settingsmerge"
if MARK in h:
    print("settingsmerge: уже готово")
    raise SystemExit(0)

OLD = '''      <div class="card row-card" onclick="nativeOpen('more')">
        <div class="icon-badge" style="margin:0;">⚙️</div>
        <div><div class="tile-title">Все настройки</div><p class="subtext">Прокси, питомец, статистика</p></div>
      </div>'''

if h.count(OLD) != 1:
    raise SystemExit("settingsmerge: блок «Все настройки» не найден")

def tile(onclick, svg, title, sub):
    return '''<div class="tile-card" onclick="''' + onclick + '''">
          <div class="icon-badge">
            ''' + svg + '''
          </div>
          <div>
            <div class="tile-title">''' + title + '''</div>
            <p class="subtext">''' + sub + '''</p>
          </div>
        </div>'''

SHIELD = '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M12 3l7 3v5c0 5-3 8.5-7 10-4-1.5-7-5-7-10V6l7-3z"/></svg>'
STARI = '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M12 2.5l2.7 6 6.6.6-5 4.3 1.6 6.5-5.9-3.6-5.9 3.6 1.6-6.5-5-4.3 6.6-.6z"/></svg>'
IMG = '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="5" width="18" height="14" rx="2"/><circle cx="8.5" cy="10" r="1.5"/><path d="M21 16l-5.5-5.5-4 4L9 12l-6 6"/></svg>'
GLOBE = '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="9"/><path d="M3 12h18"/><path d="M12 3c2.6 2.5 2.6 15.5 0 18c-2.6-2.5-2.6-15.5 0-18z"/></svg>'
EYE = '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M1.5 12S5.5 5 12 5s10.5 7 10.5 7-4 7-10.5 7S1.5 12 1.5 12z"/><circle cx="12" cy="12" r="3"/></svg>'
MIC = '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="9" y="2" width="6" height="12" rx="3"/><path d="M5 11a7 7 0 0 0 14 0"/><path d="M12 18v4"/></svg>'
PUZZLE = '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="3" width="7.5" height="7.5" rx="1.2"/><rect x="13.5" y="3" width="7.5" height="7.5" rx="1.2"/><rect x="3" y="13.5" width="7.5" height="7.5" rx="1.2"/><rect x="13.5" y="13.5" width="7.5" height="7.5" rx="1.2"/></svg>'

t_security = tile("nativeOpen('security')", SHIELD, "${T('Защита')}", "${T('Призрак, удалённые, изменённые')}")
t_design = tile("nativeOpen('appearance')", STARI, "${T('Внешний вид')}", "${T('Цвета, иконки, тема, снег и эффекты')}")
t_banner = tile("nativeOpen('banner')", IMG, "${T('Баннер')}", "${T('Картинка в твоём профиле')}")
t_lang = tile("nativeOpen('language')", GLOBE, "${T('Языки')}", "${T('Больше 50 языков')}")
t_typing = tile("nativeOpen('typing')", EYE, "${T('Кто печатает')}", "${T('Подсказка, когда тебе пишут')}")
t_voice = tile("nativeOpen('voice')", MIC, "${T('Расшифровка')}", "${T('Голос в текст: Telegyou')}")
t_plugins = tile("nativeOpen('plugins')", PUZZLE, "${T('Плагины')}", "exteraGram")

NEW = '''      <div class="grid-2">
        ''' + t_security + '''
        ''' + t_design + '''
      </div>

      <div class="card row-card" onclick="nativeOpen('plugins')">
        <div class="icon-badge" style="margin:0;">
          ''' + PUZZLE + '''
        </div>
        <div><div class="tile-title">${T('Плагины')}</div><p class="subtext">exteraGram</p></div>
      </div>

      <div class="grid-2">
        ''' + t_banner + '''
        ''' + t_lang + '''
      </div>

      <div class="grid-2">
        ''' + t_typing + '''
        ''' + t_voice + '''
      </div>

      <!-- ''' + MARK + ''' -->'''

h = h.replace(OLD, NEW, 1)
open(P, "w", encoding="utf-8").write(h)
print("settingsmerge: плитки перенесены на главный экран")
PY

python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/ui/TelegyouWebFragment.java"
s = open(p, encoding="utf-8").read()

OLD = '''if ("more".equals(page)) {
                    presentFragment(new TelegyouSettingsFragment());
                } else if ("archive".equals(page)) {'''

NEW = '''if ("more".equals(page)) {
                    presentFragment(new TelegyouSettingsFragment());
                } else if ("stats".equals(page)) {
                    presentFragment(new TelegyouStatsFragment());
                } else if ("marks".equals(page)) {
                    presentFragment(new TelegyouMarksFragment());
                } else if ("whatsnew".equals(page)) {
                    org.telegram.ui.Components.TelegyouWhatsNew.show(getParentActivity());
                } else if ("close".equals(page)) {
                    TelegyouWebFragment.this.finishFragment();
                } else if ("streaks".equals(page)) {
                    presentFragment(new TelegyouStreakListFragment());
                } else if ("proxy".equals(page)) {
                    presentFragment(new TelegyouProxyFragment());
                } else if ("security".equals(page)) {
                    presentFragment(new TelegyouSecurityFragment());
                } else if ("appearance".equals(page)) {
                    presentFragment(new TelegyouLookFragment());
                } else if ("design".equals(page)) {
                    presentFragment(new TelegyouDesignFragment());
                } else if ("banner".equals(page)) {
                    presentFragment(new TelegyouBannerFragment());
                } else if ("language".equals(page)) {
                    presentFragment(new TelegyouLanguageFragment());
                } else if ("typing".equals(page)) {
                    presentFragment(new TelegyouTypingFragment());
                } else if ("voice".equals(page)) {
                    presentFragment(new TelegyouDesignFragment.Voice());
                } else if ("plugins".equals(page)) {
                    presentFragment(new TelegyouPluginsFragment());
                } else if ("archive".equals(page)) {'''

if "security\".equals(page)" in s:
    print("settingsmerge: мост уже готов")
elif s.count(OLD) == 1:
    s = s.replace(OLD, NEW, 1)
    open(p, "w", encoding="utf-8").write(s)
    print("settingsmerge: мост подключён, поиск и все разделы доступны")
else:
    raise SystemExit("settingsmerge: место моста не найдено")
PY
echo "settingsmerge: готово"

