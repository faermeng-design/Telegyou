#!/bin/bash
# 096-settings-restructure.sh — перестройка вкладок настроек (Вариант 1, одобрен пользователем):
#   док: Главная / Удалённые / Оформление / Ещё
#   Главная  = версия/обновления/поиск + плитки-ссылки (Удалённые, Оформление, Ещё, Плагины, Статистика) + виджет питомца
#   Удалённые = старая вкладка 1 + весь архив из старой вкладки 3 (уведомления, матрица, поиск, фильтры, список)
#              + кнопки «Настройки архива» / «Полный архив»; свитчи «Защиты» уже были здесь (призрак/вид/сохранять)
#   Оформление = старая вкладка 2 (аватар/цвет/фон/снег/гирлянда) + карточки Стиль и чаты / Дизайн / Иконка / Баннер
#   Ещё       = Языки, Кто печатает, Расшифровка, Плагины, Питомец, Прокси, Статистика, Квесты,
#              Секунды везде, Панель владельца, Канал/Чат
# Фикс битых ссылок: «Все настройки» → таб «Ещё» (кейс more в мосте мёртв с 085);
#   «Статистика» → возврат кейса stats в мост (TelegyouStatsFragment); поиск ведёт к настройке (gotoSetting/gotoSub).
# Работает ПОСЛЕ 095 по финальным index.html и TelegyouWebFragment.java. Идемпотентен (маркер).
set -e
cd "$(dirname "$0")/.."

python3 - <<'PY'
import re

H = 'TMessagesProj/src/main/assets/telegyou/index.html'
W = 'TMessagesProj/src/main/java/org/telegram/ui/TelegyouWebFragment.java'

h = open(H, encoding='utf-8').read()
if 'telegyou:restructure' in h:
    print('096: index.html уже перестроен')
else:
    def must(s, sub, n=1, label=''):
        c = s.count(sub)
        assert c == n, '096 anchor [%s] %r: count=%d expected=%d' % (label, sub[:70], c, n)
        return c

    def block_end(s, i):
        """Конец html-блока <div ...>...</div>, начинающегося с '<div' в позиции i.
        depth стартует с 1 — сам внешний div считается открытым, иначе обход
        останавливается на закрытии ПЕРВОГО дочернего элемента и блок режется
        пополам (это ломало вёрстку: висячие </div> наложили карточки)."""
        j = s.find('<div', i)
        assert j != -1, '096 block_end: no <div'
        depth = 1
        k = j + 4
        while True:
            no = s.find('<div', k)
            nc = s.find('</div', k)
            assert nc != -1, '096 block_end: unclosed'
            if no != -1 and no < nc:
                depth += 1
                k = no + 4
            else:
                depth -= 1
                k = nc + 5
                if depth == 0:
                    end = s.find('>', nc) + 1
                    assert end > 0, '096 block_end: no >'
                    if s[end:end + 1] == '\n':
                        end += 1
                    return end

    def cut_block(s, marker):
        i = s.find(marker)
        assert i >= 0, '096 cut: marker not found: ' + marker[:70]
        end = block_end(s, i)
        return s[:i] + s[end:], s[i:end]

    # ---------- 1. вырезать куски старой вкладки 3 (архив) ДО её перезаписи ----------
    t3s = h.find('} else if (state.tab === 3) {')
    t3e = h.find('function tgyTick()')
    assert t3s != -1 and t3e != -1 and t3s < t3e, '096: tab3 bounds'
    tab3 = h[t3s:t3e]

    mc = re.search(r'    const cats = \[[^\n]*\];\n', tab3)
    assert mc, '096: cats line'
    cats_line = mc.group(0)

    ns = tab3.find('      <div class="card switch-row" onclick="toggleArchiveNotify()">')
    mi = tab3.find('${archMatrixHTML()}')
    assert ns != -1 and mi != -1 and ns < mi, '096: notify/matrix order'
    ms = tab3.rfind('\n', 0, mi) + 1
    notify_block = tab3[ns:ms]
    me = tab3.find('\n', mi) + 1
    matrix_line = tab3[ms:me]

    ss = tab3.find('      <input class="dev-input"')
    se = tab3.find('      <div id="archive-list">', ss)
    assert ss != -1 and se != -1 and ns < ss < se, '096: search/list bounds'
    se_end = block_end(tab3, se)
    if tab3[se_end:se_end + 1] == '\n':
        se_end += 1
    search_block = tab3[ss:se_end]
    assert 'attachArchiveSwipe' not in search_block, '096: search_block leaked swipe'
    # Кнопки «Удалить всё» в веб-списке больше нет: очистка/удаление чатов архива
    # живёт только в меню (⋮) нативного Архива (mod/097).

    # ---------- 2. tab0: вырезать переносимые блоки ----------
    # Секунды → Ещё
    h, seconds_row = cut_block(h, "      <div class=\"card switch-row\" onclick=\"toggleSeconds()\">")
    # Панель владельца → Ещё (шаблон-выражение, свой разбор)
    oi = h.find('      ${state.isOwner')
    assert oi != -1, '096: owner row'
    oe = h.find(": ''}", oi)
    assert oe != -1, '096: owner end'
    oe = h.find('\n', oe) + 1
    owner_row = h[oi:oe]
    h = h[:oi] + h[oe:]
    # Канал/Чат → Ещё (два одинаковых маркера)
    h, ch1 = cut_block(h, '      <div class="card channel-card">')
    h, ch2 = cut_block(h, '      <div class="card channel-card">')
    # Убрать с главной: прокси-строка, сетки security/appearance, banner/lang, typing/voice
    proxy_row = '      <div class="card row-card" onclick="nativeOpen(\'proxy\')">'
    if proxy_row in h:
        h, _ = cut_block(h, proxy_row)
    h, _ = cut_block(h, "      <div class=\"grid-2\">\n        <div class=\"tile-card\" onclick=\"nativeOpen('security')\">")
    h, _ = cut_block(h, "      <div class=\"grid-2\">\n        <div class=\"tile-card\" onclick=\"nativeOpen('banner')\">")
    h, _ = cut_block(h, "      <div class=\"grid-2\">\n        <div class=\"tile-card\" onclick=\"nativeOpen('typing')\">")

    # ---------- 3. tab0: переименовать плитки + вставить плитку Статистика после питомца ----------
    must(h, "<div class=\"tile-title\">${T('Внешний вид')}</div>\n            <p class=\"subtext\">${T('Аватар и цвета')}</p>", 1, 'tile-of')
    h = h.replace(
        "<div class=\"tile-title\">${T('Внешний вид')}</div>\n            <p class=\"subtext\">${T('Аватар и цвета')}</p>",
        "<div class=\"tile-title\">${T('Оформление')}</div>\n            <p class=\"subtext\">${T('Цвета, эффекты и стиль')}</p>", 1)
    must(h, "<div class=\"tile-title\">${T('Архив')}</div>", 1, 'tile-eshche')
    h = h.replace("<div class=\"tile-title\">${T('Архив')}</div>",
                  "<div class=\"tile-title\">${T('Ещё')}</div>", 1)
    must(h, "<p class=\"subtext\">${T('Сохранённые копии')}</p>", 1, 'tile-eshche-sub')
    h = h.replace("<p class=\"subtext\">${T('Сохранённые копии')}</p>",
                  "<p class=\"subtext\">${T('Все остальные настройки')}</p>", 1)

    pi = h.find('      <div class="card" onclick="nativeOpen(\'pet\')" style="cursor:pointer;">')
    assert pi != -1, '096: pet card'
    pend = block_end(h, pi)
    stats_row = (
        '      <div class="card row-card" onclick="nativeOpen(\'stats\')">\n'
        '        <div class="icon-badge" style="margin:0;">\U0001f4ca</div>\n'
        '        <div><div class="tile-title">${T(\'Статистика\')}</div>'
        '<p class="subtext">${T(\'Активность и цифры\')}</p></div>\n'
        '      </div>\n')
    h = h[:pend] + stats_row + h[pend:]

    # ---------- 4. tab1 (Удалённые): cats + архив + кнопки + swipe ----------
    mobj = '    const mObj = MARKS.find(m => m.id === state.deletedMark) || MARKS[0];\n    const markPrefix'
    must(h, mobj, 1, 'tab1 mObj')
    h = h.replace(mobj, cats_line + mobj, 1)

    buttons = (
        '      <div style="display:flex;gap:8px;margin-bottom:12px;">\n'
        '        <button class="swatch-btn" style="flex:1;" onclick="nativeOpen(\'archive_settings\')">Настройки архива</button>\n'
        '        <button class="swatch-btn" style="flex:1;" onclick="nativeOpen(\'archive\')">Полный архив</button>\n'
        '      </div>\n')
    label = '      <div class="section-label">Список архива</div>\n'
    tab1_new = notify_block + matrix_line + buttons + label + search_block
    a1 = '\n    `;\n  } else if (state.tab === 2) {'
    must(h, a1, 1, 'tab1 close')
    h = h.replace(a1, '\n' + tab1_new + '    `;\n    attachArchiveSwipe();\n  } else if (state.tab === 2) {', 1)

    # ---------- 5. tab2 (Оформление): заголовок + карточки разделов ----------
    must(h, '<h2 style="margin:0 0 4px;font-size:22px;">Внешний вид</h2>', 1, 'tab2 h2')
    h = h.replace('<h2 style="margin:0 0 4px;font-size:22px;">Внешний вид</h2>',
                  '<h2 style="margin:0 0 4px;font-size:22px;">Оформление</h2>', 1)
    must(h, '<p class="subtext">Аватар, цвет и фон — всё сразу.</p>', 1, 'tab2 sub')
    h = h.replace('<p class="subtext">Аватар, цвет и фон — всё сразу.</p>',
                  '<p class="subtext">Аватар, цвет, фон и эффекты.</p>', 1)

    def tile(onclick, emoji, title, sub):
        return (
            '        <div class="tile-card" onclick="%s">\n'
            '          <div style="font-size:28px;">%s</div>\n'
            '          <div>\n'
            '            <div class="tile-title">${T(\'%s\')}</div>\n'
            '            <p class="subtext">${T(\'%s\')}</p>\n'
            '          </div>\n'
            '        </div>\n' % (onclick, emoji, title, sub))

    def grid(t1, t2):
        return '      <div class="grid-2">\n' + t1 + t2 + '      </div>\n'

    tab2_new = (
        '      <div class="section-label">Стиль и разделы</div>\n'
        + grid(tile("nativeOpen('appearance')", '\U0001f3a8', 'Внешний вид', 'Нативные цвета, тема, снег'),
               tile("nativeOpen('design')", '\U0001f9f1', 'Дизайн', 'Стиль интерфейса, тема, панель'))
        + grid(tile("nativeOpen('icon')", '✳️', 'Иконка', 'Значок приложения'),
               tile("nativeOpen('banner')", '\U0001f5bc️', 'Баннер', 'Картинка в профиле')))
    a2 = '\n    `;\n  } else if (state.tab === 3) {'
    must(h, a2, 1, 'tab2 close')
    h = h.replace(a2, '\n' + tab2_new + '    `;\n  } else if (state.tab === 3) {', 1)

    # ---------- 6. tab3 → «Ещё» ----------
    t3s = h.find('} else if (state.tab === 3) {')
    t3e = h.find('function tgyTick()')
    assert t3s != -1 and t3e != -1 and t3s < t3e, '096: tab3 bounds 2'
    body = (
        '      <div class="back-row">${backButton()}</div>\n'
        '      <div class="card">\n'
        '        <h2 style="margin:0 0 4px;font-size:22px;">${T(\'Ещё\')}</h2>\n'
        '        <p class="subtext">${T(\'Языки, плагины, статистика и мелочи\')}</p>\n'
        '      </div>\n'
        + grid(tile("nativeOpen('language')", '\U0001f30d', 'Языки', 'Больше 50 языков'),
               tile("nativeOpen('typing')", '\U0001f4ac', 'Кто печатает', 'Подсказка, когда тебе пишут'))
        + grid(tile("nativeOpen('voice')", '\U0001f399️', 'Расшифровка', 'Голос в текст: Telegyou'),
               tile("nativeOpen('quests')", '\U0001f3c6', 'Квесты', 'Награды за активность'))
        + grid(tile("nativeOpen('plugins')", '\U0001f9e9', 'Плагины', 'exteraGram'),
               tile("nativeOpen('pet')", '\U0001f43e', 'Питомец', 'Милый питомец на главной'))
        + grid(tile("nativeOpen('proxy')", '\U0001f310', 'Прокси', 'Бесплатный прокси Telegram'),
               tile("nativeOpen('stats')", '\U0001f4ca', 'Статистика', 'Активность и цифры'))
        + seconds_row
        + owner_row
        + ch1
        + ch2
        + """      <div class="card row-card" onclick="nativeOpen('visual_gifts')" style="cursor:pointer;">
        <div class="icon-badge" style="margin:0;"><svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3l2.2 5.2L20 10l-4.3 3.4.2 5.9L12 16.4l-3.9 2.9.2-5.9L4 10l5.8-1.8L12 3z"/></svg></div>
        <div><div class="tile-title">${T('Визуальные подарки')}</div><p class="subtext">${T('Украшение профиля рядом с ником или аватаром')}</p></div>
      </div>
""")
    new_t3 = ('} else if (state.tab === 3) {\n'
              '    screen.innerHTML = `\n'
              + body +
              '    `;\n'
              '  }\n'
              '}\n\n')
    h = h[:t3s] + new_t3 + h[t3e:]

    # ---------- 7. док: подписи, dockNames, иконка «Ещё», маркер ----------
    must(h, '<span>Внешний вид</span>', 1, 'dock span of')
    h = h.replace('<span>Внешний вид</span>', '<span>Оформление</span>', 1)
    must(h, '<span>Архив</span>', 1, 'dock span eshche')
    h = h.replace('<span>Архив</span>', '<span>Ещё</span>', 1)
    dn = "const dockNames = ['Главная', 'Удалённые', 'Внешний вид', 'Архив'];"
    must(h, dn, 1, 'dockNames')
    h = h.replace(dn,
                  "// telegyou:restructure\nconst dockNames = ['Главная', 'Удалённые', 'Оформление', 'Ещё'];", 1)
    svg_old = ('<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" '
               'stroke-width="2"><rect x="3" y="4" width="18" height="4" rx="1"/>'
               '<path d="M5 8v11a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8"/>'
               '<path d="M12 12v5M9.5 14.5h5"/></svg>')
    must(h, svg_old, 1, 'dock svg eshche')
    svg_new = ('<svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor">'
               '<circle cx="6" cy="12" r="1.8"/><circle cx="12" cy="12" r="1.8"/>'
               '<circle cx="18" cy="12" r="1.8"/></svg>')
    h = h.replace(svg_old, svg_new, 1)

    # ---------- 8. реестр поиска + переход к настройке ----------
    helpers = (
        'function gotoSetting(tab, needle) {\n'
        '  state.subView = null;\n'
        '  switchTab(tab);\n'
        '  setTimeout(function () {\n'
        "    var els = document.querySelectorAll('#screen .switch-row, #screen .section-label, #screen .tile-card, #screen .row-card, #screen .card');\n"
        '    for (var i = 0; i < els.length; i++) {\n'
        "      if ((els[i].textContent || '').indexOf(needle) !== -1) {\n"
        '        els[i].scrollIntoView({ block: \'center\' });\n'
        "        els[i].style.outline = '2px solid var(--accent)';\n"
        "        (function (el) { setTimeout(function () { el.style.outline = ''; }, 1600); })(els[i]);\n"
        '        break;\n'
        '      }\n'
        '    }\n'
        '  }, 80);\n'
        '}\n'
        'function gotoSub(tab, sub) {\n'
        '  state.tab = tab;\n'
        '  state.subView = sub;\n'
        '  saveState();\n'
        '  updateDockPill(tab);\n'
        '  render();\n'
        '}\n'
        '\n')
    reg = (
        'var SETTINGS_INDEX = [\n'
        "  { t: 'Снег', s: 'полноэкранные снежинки, зимний эффект', k: 'снег снежинки падающий зима зимний новогодний snow эффект', go: function(){ nativeOpen('appearance'); } },\n"
        "  { t: 'Гирлянда', s: 'ёлка, лампочки, новогоднее оформление', k: 'гирлянда ёлка лампочки огни новогодний праздничный garland', go: function(){ nativeOpen('appearance'); } },\n"
        "  { t: 'Сугроб у поля ввода', s: 'снег наметает при нажатии', k: 'сугроб поле ввода снег нажатие клавиатура', go: function(){ nativeOpen('appearance'); } },\n"
        "  { t: 'Цвета и фон', s: 'палитра и фон приложения', k: 'цвет цвета акцент палитра фон сменить оформление', go: function(){ gotoSetting(2, 'ЦВЕТ'); } },\n"
        "  { t: 'Внешний вид', s: 'цвета, тема, снег и эффекты', k: 'внешний вид цвета тема оформление стиль эффекты снег', go: function(){ nativeOpen('appearance'); } },\n"
        "  { t: 'Дизайн', s: 'стиль интерфейса: стекло или Material', k: 'дизайн стиль стекло glassmorphism m3 expressive материал панель размытие blur', go: function(){ nativeOpen('design'); } },\n"
        "  { t: 'Лёгкий режим', s: 'меньше анимаций для слабых телефонов', k: 'лёгкий легкий слабый слабые телефон производительность скорость тормозит режим экономия', go: function(){ nativeOpen('lite'); } },\n"
        "  { t: 'Иконка приложения', s: 'значок на рабочем столе', k: 'иконка значок сменить launcher обои рабочего стола', go: function(){ nativeOpen('icon'); } },\n"
        "  { t: 'Баннер профиля', s: 'картинка в профиле', k: 'баннер картинка шапка профиль фото', go: function(){ nativeOpen('banner'); } },\n"
        "  { t: 'Языки', s: 'больше 50 языков интерфейса', k: 'язык языки перевод интерфейс английский українська', go: function(){ nativeOpen('language'); } },\n"
        "  { t: 'Кто печатает', s: 'подсказка, когда тебе пишут', k: 'печатает набирает статус набор текста подсказка', go: function(){ nativeOpen('typing'); } },\n"
        "  { t: 'Расшифровка голоса', s: 'голос в текст: Telegyou', k: 'голос расшифровка аудио транскрибация диктовка', go: function(){ nativeOpen('voice'); } },\n"
        "  { t: 'Плагины', s: 'exteraGram, Python-плагины', k: 'плагин плагины extera exteraGram python py пакет расширение', go: function(){ nativeOpen('plugins'); } },\n"
        "  { t: 'Питомец', s: 'милый питомец на главной', k: 'питомец зверь животное кормить гладить настроение', go: function(){ nativeOpen('pet'); } },\n"
        "  { t: 'Прокси', s: 'бесплатный прокси Telegram', k: 'прокси proxy сервер соединение адрес', go: function(){ nativeOpen('proxy'); } },\n"
        "  { t: 'VPN', s: 'быстрое подключение Telegyou', k: 'vpn впн туннель подключение сервер защита', go: function(){ nativeOpen('proxy'); } },\n"
        "  { t: 'Статистика', s: 'активность и цифры', k: 'статистика цифры активность счётчики аналитика', go: function(){ nativeOpen('stats'); } },\n"
        "  { t: 'Квесты', s: 'награды за активность', k: 'квест награда задание ежедневный', go: function(){ nativeOpen('quests'); } },\n"
        "  { t: 'Режим призрака', s: 'онлайн, «печатает», прочитано — скрыты', k: 'призрак невидимость ghost скрыть онлайн в сети прочитано печатает статус истории', go: function(){ gotoSub(1, 'ghost'); } },\n"
        "  { t: 'Вид удалённых', s: 'пометка и прозрачность', k: 'пометка прозрачность удалённые изменённые стиль', go: function(){ gotoSub(1, 'deletedView'); } },\n"
        "  { t: 'Сохранять удалённые', s: 'копии и сгорающие чаты', k: 'сохранять копии сгорание исчезающие ttl сохранить удалённое', go: function(){ gotoSetting(1, 'Сохранять'); } },\n"
        "  { t: 'Уведомления мода', s: 'последние события', k: 'уведомления пуши события оповещения мод', go: function(){ openNotifications(); } },\n"
        "  { t: 'Настройки архива чатов', s: 'что сохранять и о чём уведомлять', k: 'архив настройки чатов уведомления сохранять', go: function(){ nativeOpen('archive_settings'); } },\n"        "  { t: 'Скрыть архив', s: 'спрятать архив из списка чатов', k: 'скрыть архив спрятать hidden свайп поиск вход', go: function(){ nativeOpen('archive_settings'); } },\n"
        "  { t: 'Архив удалённых', s: 'список и поиск', k: 'архив удалённые скопированное список поиск', go: function(){ switchTab(1); } },\n"
        "  { t: 'Все настройки', s: 'остальные разделы', k: 'все настройки ещё разделы', go: function(){ switchTab(3); } },\n"
        "  { t: 'Секунды везде', s: 'секунды в статусах', k: 'секунды время статус часы', go: function(){ gotoSetting(3, 'Секунды'); } },\n"
        "  { t: 'Панель владельца', s: 'бейджи и проверка стриков', k: 'админ бейдж владельца панель стрик', go: function(){ nativeOpen('badges'); } },\n"
        "  { t: 'Админ-панель', s: 'скрытая панель разработчика', k: 'админ admin панель разработчик dev', go: function(){ nativeOpen('admin'); } },\n"
        '];')
    a = 'var SETTINGS_INDEX = ['
    must(h, a, 1, 'registry start')
    st = h.find(a)
    en = h.find('\n];', st)
    assert en != -1, '096: registry end'
    en += len('\n];')
    h = h[:st] + helpers + reg + h[en:]

    # ---------- 9. эмодзи-иконки пунктов настроек → настоящие SVG (Tabler outline) ----------
    EMOJI_SVG = {
        '🎨': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M12 21a9 9 0 0 1 0 -18c4.97 0 9 3.582 9 8c0 1.06 -.474 2.078 -1.318 2.828c-.844 .75 -1.989 1.172 -3.182 1.172h-2.5a2 2 0 0 0 -1 3.75a1.3 1.3 0 0 1 -1 2.25" /> <path d="M7.5 10.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0" /> <path d="M11.5 7.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0" /> <path d="M15.5 10.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0" /></svg>',
        '🧱': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M3 21v-4a4 4 0 1 1 4 4h-4" /> <path d="M21 3a16 16 0 0 0 -12.8 10.2" /> <path d="M21 3a16 16 0 0 1 -10.2 12.8" /> <path d="M10.6 9a9 9 0 0 1 4.4 4.4" /></svg>',
        '✳️': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M3 7a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-10" /> <path d="M6 8h.01" /> <path d="M9 8h.01" /></svg>',
        '🖼️': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M15 8h.01" /> <path d="M3 6a3 3 0 0 1 3 -3h12a3 3 0 0 1 3 3v12a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3v-12" /> <path d="M3 16l5 -5c.928 -.893 2.072 -.893 3 0l5 5" /> <path d="M14 14l1 -1c.928 -.893 2.072 -.893 3 0l3 3" /></svg>',
        '🌍': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M9 6.371c0 4.418 -2.239 6.629 -5 6.629" /> <path d="M4 6.371h7" /> <path d="M5 9c0 2.144 2.252 3.908 6 4" /> <path d="M12 20l4 -9l4 9" /> <path d="M19.1 18h-6.2" /> <path d="M6.694 3l.793 .582" /></svg>',
        '💬': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M3 20l1.3 -3.9c-2.324 -3.437 -1.426 -7.872 2.1 -10.374c3.526 -2.501 8.59 -2.296 11.845 .48c3.255 2.777 3.695 7.266 1.029 10.501c-2.666 3.235 -7.615 4.215 -11.574 2.293l-4.7 1" /></svg>',
        '🎙️': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M9 5a3 3 0 0 1 3 -3a3 3 0 0 1 3 3v5a3 3 0 0 1 -3 3a3 3 0 0 1 -3 -3l0 -5" /> <path d="M5 10a7 7 0 0 0 14 0" /> <path d="M8 21l8 0" /> <path d="M12 17l0 4" /></svg>',
        '🏆': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M8 21l8 0" /> <path d="M12 17l0 4" /> <path d="M7 4l10 0" /> <path d="M17 4v8a5 5 0 0 1 -10 0v-8" /> <path d="M3 9a2 2 0 1 0 4 0a2 2 0 1 0 -4 0" /> <path d="M17 9a2 2 0 1 0 4 0a2 2 0 1 0 -4 0" /></svg>',
        '🧩': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M4 7h3a1 1 0 0 0 1 -1v-1a2 2 0 0 1 4 0v1a1 1 0 0 0 1 1h3a1 1 0 0 1 1 1v3a1 1 0 0 0 1 1h1a2 2 0 0 1 0 4h-1a1 1 0 0 0 -1 1v3a1 1 0 0 1 -1 1h-3a1 1 0 0 1 -1 -1v-1a2 2 0 0 0 -4 0v1a1 1 0 0 1 -1 1h-3a1 1 0 0 1 -1 -1v-3a1 1 0 0 1 1 -1h1a2 2 0 0 0 0 -4h-1a1 1 0 0 1 -1 -1v-3a1 1 0 0 1 1 -1" /></svg>',
        '🐾': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M14.7 13.5c-1.1 -2 -1.441 -2.5 -2.7 -2.5c-1.259 0 -1.736 .755 -2.836 2.747c-.942 1.703 -2.846 1.845 -3.321 3.291c-.097 .265 -.145 .677 -.143 .962c0 1.176 .787 2 1.8 2c1.259 0 3 -1 4.5 -1s3.241 1 4.5 1c1.013 0 1.8 -.823 1.8 -2c0 -.285 -.049 -.697 -.146 -.962c-.475 -1.451 -2.512 -1.835 -3.454 -3.538" /> <path d="M20.188 8.082a1.039 1.039 0 0 0 -.406 -.082h-.015c-.735 .012 -1.56 .75 -1.993 1.866c-.519 1.335 -.28 2.7 .538 3.052c.129 .055 .267 .082 .406 .082c.739 0 1.575 -.742 2.011 -1.866c.516 -1.335 .273 -2.7 -.54 -3.052l-.001 0" /> <path d="M9.474 9c.055 0 .109 0 .163 -.011c.944 -.128 1.533 -1.346 1.32 -2.722c-.203 -1.297 -1.047 -2.267 -1.932 -2.267c-.055 0 -.109 0 -.163 .011c-.944 .128 -1.533 1.346 -1.32 2.722c.204 1.293 1.048 2.267 1.933 2.267" /> <path d="M16.456 6.733c.214 -1.376 -.375 -2.594 -1.32 -2.722a1.164 1.164 0 0 0 -.162 -.011c-.885 0 -1.728 .97 -1.93 2.267c-.214 1.376 .375 2.594 1.32 2.722c.054 .007 .108 .011 .162 .011c.885 0 1.73 -.974 1.93 -2.267" /> <path d="M5.69 12.918c.816 -.352 1.054 -1.719 .536 -3.052c-.436 -1.124 -1.271 -1.866 -2.009 -1.866c-.14 0 -.277 .027 -.407 .082c-.816 .352 -1.054 1.719 -.536 3.052c.436 1.124 1.271 1.866 2.009 1.866c.14 0 .277 -.027 .407 -.082" /></svg>',
        '🌐': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0" /> <path d="M3.6 9h16.8" /> <path d="M3.6 15h16.8" /> <path d="M11.5 3a17 17 0 0 0 0 18" /> <path d="M12.5 3a17 17 0 0 1 0 18" /></svg>',
        '📊': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M3 13a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v6a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1l0 -6" /> <path d="M15 9a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v10a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1l0 -10" /> <path d="M9 5a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v14a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1l0 -14" /> <path d="M4 20h14" /></svg>',
        '👻': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M5 11a7 7 0 0 1 14 0v7a1.78 1.78 0 0 1 -3.1 1.4a1.65 1.65 0 0 0 -2.6 0a1.65 1.65 0 0 1 -2.6 0a1.65 1.65 0 0 0 -2.6 0a1.78 1.78 0 0 1 -3.1 -1.4v-7" /> <path d="M10 10l.01 0" /> <path d="M14 10l.01 0" /> <path d="M10 14a3.5 3.5 0 0 0 4 0" /></svg>',
        '👁️': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M10 12a2 2 0 1 0 4 0a2 2 0 0 0 -4 0" /> <path d="M21 12c-2.4 4 -5.4 6 -9 6c-3.6 0 -6.6 -2 -9 -6c2.4 -4 5.4 -6 9 -6c3.6 0 6.6 2 9 6" /></svg>',
        '🗑️': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M4 7l16 0" /> <path d="M10 11l0 6" /> <path d="M14 11l0 6" /> <path d="M5 7l1 12a2 2 0 0 0 2 2h8a2 2 0 0 0 2 -2l1 -12" /> <path d="M9 7v-3a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v3" /></svg>',
        '❌': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M18 6l-12 12" /> <path d="M6 6l12 12" /></svg>',
        '🚫': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0" /> <path d="M5.7 5.7l12.6 12.6" /></svg>',
        '⛔': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M4 6a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2l0 -12" /> <path d="M4 8h16" /> <path d="M20 12h-16" /> <path d="M4 16h16" /> <path d="M9 4v4" /> <path d="M14 8v4" /> <path d="M8 12v4" /> <path d="M16 12v4" /> <path d="M11 16v4" /></svg>',
        '💨': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M5 8h8.5a2.5 2.5 0 1 0 -2.34 -3.24" /> <path d="M3 12h15.5a2.5 2.5 0 1 1 -2.34 3.24" /> <path d="M4 16h5.5a2.5 2.5 0 1 1 -2.34 3.24" /></svg>',
        '🔥': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M12 10.941c2.333 -3.308 .167 -7.823 -1 -8.941c0 3.395 -2.235 5.299 -3.667 6.706c-1.43 1.408 -2.333 3.294 -2.333 5.588c0 3.704 3.134 6.706 7 6.706c3.866 0 7 -3.002 7 -6.706c0 -1.712 -1.232 -4.403 -2.333 -5.588c-2.084 3.353 -3.257 3.353 -4.667 2.235" /></svg>',
        '🕳': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M7.5 4.21l0 .01" /> <path d="M4.21 7.5l0 .01" /> <path d="M3 12l0 .01" /> <path d="M4.21 16.5l0 .01" /> <path d="M7.5 19.79l0 .01" /> <path d="M12 21l0 .01" /> <path d="M16.5 19.79l0 .01" /> <path d="M19.79 16.5l0 .01" /> <path d="M21 12l0 .01" /> <path d="M19.79 7.5l0 .01" /> <path d="M16.5 4.21l0 .01" /> <path d="M12 3l0 .01" /></svg>',
        '⚠️': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M12 9v4" /> <path d="M10.363 3.591l-8.106 13.534a1.914 1.914 0 0 0 1.636 2.871h16.214a1.914 1.914 0 0 0 1.636 -2.87l-8.106 -13.536a1.914 1.914 0 0 0 -3.274 0" /> <path d="M12 16h.01" /></svg>',
        '✖️': '<svg width="1.1em" height="1.1em" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-0.15em"><path stroke="none" d="M0 0h24v24H0z" fill="none" /> <path d="M3 12l18 0" /> <path d="M12 3l0 18" /> <path d="M16.5 4.5l3 3" /> <path d="M19.5 4.5l-3 3" /> <path d="M6 4l0 4" /> <path d="M4 6l4 0" /> <path d="M18 16l.01 0" /> <path d="M18 20l.01 0" /> <path d="M4 18l4 0" /></svg>',
    }
    replaced = 0
    for emo, svg in EMOJI_SVG.items():
        c = h.count(emo)
        if c:
            h = h.replace(emo, svg)
            replaced += c
    assert replaced >= 15, '096: слишком мало эмодзи-конверсий: %d' % replaced
    h = h.replace('🔍 ', '')  # плейсхолдер поиска без эмодзи

    # ---------- 10. финальные структурные проверки (ловят обрыв блоков/наложения) ----------
    i0 = h.find('if (state.tab === 0) {')
    i1 = h.find('} else if (state.tab === 1) {')
    i2 = h.find('} else if (state.tab === 2) {')
    i3 = h.find('} else if (state.tab === 3) {')
    ie = h.find('function tgyTick()')
    assert -1 not in (i0, i1, i2, i3, ie) and i0 < i1 < i2 < i3 < ie, '096: final tab bounds'
    tabs = {'tab0': h[i0:i1], 'tab1': h[i1:i2], 'tab2': h[i2:i3], 'tab3': h[i3:ie]}
    for name, t in tabs.items():
        o, c = t.count('<div'), t.count('</div')
        assert o == c, '096: %s div balance %d/%d' % (name, o, c)
    t0, t1, t2, t3 = tabs['tab0'], tabs['tab1'], tabs['tab2'], tabs['tab3']
    for bad in ("nativeOpen('proxy')", "nativeOpen('security')", "nativeOpen('language')",
                "nativeOpen('typing')", "nativeOpen('voice')", 'toggleSeconds()',
                'channel-card', '${state.isOwner'):
        assert bad not in t0, '096: главная всё ещё содержит ' + bad
    for good in ('switchTab(1)', 'switchTab(2)', 'switchTab(3)', "nativeOpen('plugins')",
                 "nativeOpen('pet')", "nativeOpen('stats')", 'update-btn'):
        assert good in t0, '096: главная без ' + good
    for good in ('${archMatrixHTML()}', 'archive-list', 'attachArchiveSwipe();', 'Настройки архива'):
        assert good in t1, '096: таб1 без ' + good
    for bad in ('arch-clear', 'askClearArchive', 'Удалить всё'):
        assert bad not in t1, '096: таб1 всё ещё содержит ' + bad
    for good in ("nativeOpen('appearance')", "nativeOpen('design')",
                 "nativeOpen('icon')", "nativeOpen('banner')"):
        assert good in t2, '096: таб2 без ' + good
    for good in ('toggleSeconds()', '${state.isOwner', 'channel-card', "nativeOpen('language')",
                 "nativeOpen('proxy')", "nativeOpen('stats')", "nativeOpen('quests')"):
        assert good in t3, '096: таб3 без ' + good
    left = set(re.findall(r'[\U0001F000-\U0001FAFF☀-➿⬀-⯿⭐]', h)) - {'✓'}
    assert not left, '096: остались эмодзи-иконки: ' + ''.join(sorted(left))
    print('096: структурные проверки OK (баланс div по вкладкам, эмодзи→SVG: %d)' % replaced)

    open(H, 'w', encoding='utf-8').write(h)
    print('096: index.html перестроен (док=Главная/Удалённые/Оформление/Ещё, архив→таб1, Ещё→таб3, реестр обновлён)')

# ---------- мост: кейс stats ----------
w = open(W, encoding='utf-8').read()
if '"stats".equals(page)' in w:
    print('096: bridge stats case уже есть')
else:
    m = re.search(r'([ \t]*)\} else if \("channel"\.equals\(page\)\) \{', w)
    assert m, '096: channel anchor в мосте не найден'
    ind = m.group(1)
    ls = w.rfind('\n', 0, m.start()) + 1
    ins = ('%s} else if ("stats".equals(page)) {\n'
           '%s    presentFragment(new TelegyouStatsFragment());\n') % (ind, ind)
    w = w[:ls] + ins + w[ls:]
    open(W, 'w', encoding='utf-8').write(w)
    print('096: bridge +stats case (TelegyouStatsFragment)')
PY

# ---------- обычный поиск настроек Telegram находит и настройки мода ----------
python3 - <<'PY'
P = "TMessagesProj/src/main/java/org/telegram/ui/ProfileActivity.java"
s = open(P, encoding="utf-8").read()
if "telegyou:settings-search" in s:
    print("stock-search: уже готово")
else:
    last = ('                    new SearchResult(404, getString(R.string.PrivacyPolicy), getString(R.string.SettingsHelp), '
            'R.drawable.msg2_help, () -> Browser.openUrl(f.getParentActivity(), getString(R.string.PrivacyPolicyUrl))).withLink("tg://settings/privacy-policy"),')
    assert s.count(last) == 1, "stock-search: якорь не найден"
    entries = [
        "                    // telegyou:settings-search",
        '                    new SearchResult(990101, "Режим призрака", 0, () -> f.presentFragment(new TelegyouSecurityFragment())),',
        '                    new SearchResult(990102, "Снег и гирлянда", 0, () -> f.presentFragment(new TelegyouLookFragment())),',
        '                    new SearchResult(990103, "Баннер профиля", 0, () -> f.presentFragment(new TelegyouBannerFragment())),',
        '                    new SearchResult(990104, "Плагины Telegyou", 0, () -> f.presentFragment(new TelegyouPluginsFragment())),',
        '                    new SearchResult(990105, "Питомец", 0, () -> f.presentFragment(new TelegyouPetFragment())),',
        '                    new SearchResult(990106, "Прокси и VPN", 0, () -> f.presentFragment(new TelegyouProxyFragment())),',
        '                    new SearchResult(990107, "Статистика Telegyou", 0, () -> f.presentFragment(new TelegyouStatsFragment())),',
        '                    new SearchResult(990108, "Настройки архива", 0, () -> f.presentFragment(new TelegyouArchiveSettingsFragment())),',
        '                    new SearchResult(990109, "Кто печатает", 0, () -> f.presentFragment(new TelegyouTypingFragment())),',
        '                    new SearchResult(990110, "Расшифровка голоса", 0, () -> f.presentFragment(new TelegyouDesignFragment.Voice())),',
    ]
    s = s.replace(last, last + "\n" + "\n".join(entries), 1)
    open(P, "w", encoding="utf-8").write(s)
    print("stock-search: настройки мода добавлены в обычный поиск Telegram (10 пунктов)")
PY
