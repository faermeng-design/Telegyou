#!/bin/bash
# Страница мода: толстая кнопка «Назад», удаление из архива свайпом влево,
# поиск во время набора, гирлянда, выключатель снега, бесплатный прокси.
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import to_ascii
B = "TMessagesProj/src/main/java/org/telegram/"

def edit(path, steps, mark, enc_ascii=True):
    try:
        s = open(path, encoding="utf-8").read()
    except FileNotFoundError:
        print("WARNING page: нет файла " + path)
        return
    if mark in s:
        print("page: уже готово " + path.split("/")[-1])
        return
    for old, new, name in steps:
        o, n = old, new
        if s.count(o) != 1 and enc_ascii:
            o = to_ascii(old)
        if s.count(o) != 1:
            print("WARNING page: место не найдено (" + name + ")")
            return
        s = s.replace(o, to_ascii(n) if enc_ascii else n, 1)
    open(path, "w", encoding="utf-8").write(s)
    print("page: готово " + path.split("/")[-1])

# ---------- архив: удаление одной записи ----------
edit(B + "messenger/TelegyouDeletedArchive.java", [(
'''    public static void clear() {''',
'''    public static String id(JSONObject o) {
        return keyOf(o);
    }

    /** Удаляет одну запись архива вместе с сохранённым файлом. */
    public static boolean remove(String id) {
        if (id == null || id.length() == 0) {
            return false;
        }
        synchronized (lock) {
            ArrayList<String> lines = readLines();
            ArrayList<String> rest = new ArrayList<>();
            ArrayList<String> files = new ArrayList<>();
            for (String l : lines) {
                try {
                    JSONObject o = new JSONObject(l);
                    if (id.equals(keyOf(o))) {
                        files.add(o.optString("file"));
                        continue;
                    }
                } catch (Throwable ignored) {
                }
                rest.add(l);
            }
            if (rest.size() == lines.size()) {
                return false;
            }
            File tmp = new File(dir(), "archive.tmp");
            try (FileWriter w = new FileWriter(tmp, false)) {
                for (String l : rest) {
                    w.write(l);
                    w.write('\\n');
                }
            } catch (Throwable t) {
                FileLog.e(t);
                tmp.delete();
                return false;
            }
            if (!tmp.renameTo(file())) {
                tmp.delete();
                return false;
            }
            for (String f : files) {
                if (f.length() > 0) {
                    new File(f).delete();
                }
            }
            return true;
        }
    }

    public static void clear() {''', "remove")], "boolean remove(String id)")

# ---------- нативный архив: свайп влево ----------
edit(B + "ui/TelegyouArchiveFragment.java", [
('''            TelegyouUi.press(row);
            card.addView(row, TelegyouUi.matchWrap());
''', '''            swipeToDelete(row, o);
            card.addView(row, TelegyouUi.matchWrap());
''', "свайп"),
('''        LinearLayout card = TelegyouUi.card(c);
        for (int i = 0; i < items.size(); i++) {''', '''        add(list, TelegyouUi.note(c, org.telegram.messenger.TelegyouLang.t("Смахни запись влево, чтобы удалить её из архива.")), 6);
        LinearLayout card = TelegyouUi.card(c);
        for (int i = 0; i < items.size(); i++) {''', "подсказка"),
('''    private void openChat(JSONObject o) {''', '''    private void swipeToDelete(final View row, final JSONObject o) {
        final float slop = android.view.ViewConfiguration.get(row.getContext()).getScaledTouchSlop();
        row.setOnTouchListener(new View.OnTouchListener() {
            private float x0, y0;
            private boolean swiping;

            @Override
            public boolean onTouch(final View v, android.view.MotionEvent e) {
                float dx = e.getRawX() - x0, dy = e.getRawY() - y0;
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        x0 = e.getRawX();
                        y0 = e.getRawY();
                        swiping = false;
                        return false;
                    case android.view.MotionEvent.ACTION_MOVE:
                        if (!swiping && dx < -slop && -dx > Math.abs(dy) * 1.5f) {
                            swiping = true;
                            v.getParent().requestDisallowInterceptTouchEvent(true);
                            android.view.MotionEvent cancel = android.view.MotionEvent.obtain(e);
                            cancel.setAction(android.view.MotionEvent.ACTION_CANCEL);
                            v.onTouchEvent(cancel);
                            cancel.recycle();
                            v.setBackgroundColor(0xFFC62828);
                        }
                        if (swiping) {
                            v.setTranslationX(Math.min(0, dx));
                        }
                        return swiping;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        if (!swiping) {
                            return false;
                        }
                        swiping = false;
                        if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP && -dx > v.getWidth() * 0.35f) {
                            v.setEnabled(false);
                            v.animate().translationX(-v.getWidth()).alpha(0f).setDuration(180).withEndAction(new Runnable() {
                                @Override
                                public void run() {
                                    removeItem(o);
                                }
                            }).start();
                        } else {
                            v.animate().translationX(0).setDuration(180).withEndAction(new Runnable() {
                                @Override
                                public void run() {
                                    v.setBackground(null);
                                }
                            }).start();
                        }
                        return true;
                }
                return swiping;
            }
        });
    }

    private void removeItem(final JSONObject o) {
        if (items == null || !items.remove(o)) {
            return;
        }
        rebuild();
        Utilities.globalQueue.postRunnable(() -> TelegyouDeletedArchive.remove(TelegyouDeletedArchive.id(o)));
    }

    private void openChat(JSONObject o) {''', "методы свайпа")], "swipeToDelete")

# ---------- мост страницы ----------
edit(B + "ui/TelegyouWebFragment.java", [
('''                    arr.put(it);''', '''                    it.put("id", TelegyouDeletedArchive.id(r));
                    arr.put(it);''', "id записи"),
('''                o.put("archive", arr);''', '''                o.put("archive", arr);
                o.put("snow", TelegyouSnow.isOn());
                o.put("garland", TelegyouGarland.isOn());''', "снег в load"),
('''        @JavascriptInterface
        public void setLabel(int v) {''', '''        @JavascriptInterface
        public void remove(String id) {
            TelegyouDeletedArchive.remove(id);
        }

        @JavascriptInterface
        public void setSnow(boolean value) {
            TelegyouSnow.setOn(value);
        }

        @JavascriptInterface
        public void setGarland(boolean value) {
            TelegyouGarland.setOn(value);
        }

        @JavascriptInterface
        public void setLabel(int v) {''', "методы моста"),
('''                if ("more".equals(page)) {''', '''                if ("close".equals(page)) {
                    finishFragment();
                } else if ("proxy".equals(page)) {
                    presentFragment(new TelegyouProxyFragment());
                } else if ("more".equals(page)) {''', "открытие страниц")], "setSnow")

# ---------- толстая стрелка на нативных страницах мода ----------
edit(B + "ui/TelegyouUi.java", [(
'public static final String BACK = "M20,11H7.83l5.59,-5.59L12,4l-8,8 8,8 1.41,-1.41L7.83,13H20v-2z";',
'public static final String BACK = "M21,10.1H9.7l5,-5L12,2.4 2.4,12 12,21.6l2.7,-2.7 -5,-5H21z";', "стрелка")], '"M21,10.1H9.7')
edit(B + "ui/TelegyouPage.java", [
('new FrameLayout.LayoutParams(TelegyouUi.dp(22), TelegyouUi.dp(22), Gravity.CENTER));',
 'new FrameLayout.LayoutParams(TelegyouUi.dp(25), TelegyouUi.dp(25), Gravity.CENTER));', "размер стрелки"),
('new FrameLayout.LayoutParams(TelegyouUi.dp(44), TelegyouUi.dp(44), Gravity.TOP | Gravity.LEFT);',
 'new FrameLayout.LayoutParams(TelegyouUi.dp(48), TelegyouUi.dp(48), Gravity.TOP | Gravity.LEFT);', "размер кнопки")], "TelegyouUi.dp(48)")

# ---------- HTML ----------
ARCH_OLD_START = '      <div id="archive-list">\n'
P = "TMessagesProj/src/main/assets/telegyou/index.html"
try:
    h = open(P, encoding="utf-8").read()
except FileNotFoundError:
    print("WARNING page: нет страницы")
    raise SystemExit(0)
if "tgy-today" in h:
    print("page: HTML уже готов")
    raise SystemExit(0)
bad = []
def rep(old, new, name, count=1):
    global h
    if h.count(old) != count:
        bad.append(name)
        return
    h = h.replace(old, new)

CSS = '''
  /* tgy-today */
  .top-left { display: flex; align-items: center; gap: 12px; }
  .back-btn {
    width: 46px; height: 46px; flex-shrink: 0; padding: 0;
    border-radius: 50%; cursor: pointer;
    display: flex; align-items: center; justify-content: center;
    background: var(--card); border: 2px solid rgba(var(--accent-rgb), 0.65);
    color: var(--text);
  }
  .back-btn:active { transform: scale(0.92); }
  .back-row { display: flex; margin-bottom: 12px; }
  .scroll-area { padding-top: 34px; }
  #ny-garland { position: absolute; left: 0; top: 0; width: 100%; height: 30px; pointer-events: none; z-index: 30; }
  #ny-garland circle { animation: ny-blink 1.6s ease-in-out infinite; }
  @keyframes ny-blink { 0%, 100% { opacity: 1; } 50% { opacity: 0.3; } }
  body.typing #bottom-dock { display: none; }
  .swipe-fg.solid { background: #17121F; }
  body.light-mode .swipe-fg.solid { background: #FFFFFF; }
  .swipe-bg { color: #FFFFFF !important; inset: 2px; border-radius: 21px; }
  body.light-mode .swipe-bg { color: #FFFFFF !important; }
</style>
</head>'''
rep("</style>\n</head>", CSS, "стили")
rep('  <div id="screen" class="scroll-area"></div>\n',
    '  <svg id="ny-garland" aria-hidden="true"></svg>\n  <div id="screen" class="scroll-area"></div>\n', "гирлянда")

# кнопка назад слева, аватарка сдвинута вправо
rep('''      <div class="top-row">
        <div class="mini-avatar">${renderAvatarSVG(state.avatar, 40)}</div>
''', '''      <div class="top-row">
        <div class="top-left">
          ${backButton()}
          <div class="mini-avatar">${renderAvatarSVG(state.avatar, 40)}</div>
        </div>
''', "кнопка назад")
rep('''<button class="bell-btn" onclick="state.subView=null;render();">←</button>''', '''${backButton()}''', "стрелки подстраниц", 2)

# бесплатный прокси на главной
rep('''      <div class="card row-card" onclick="nativeOpen('more')">''', '''      <div class="card row-card" onclick="nativeOpen('proxy')">
        <div class="icon-badge" style="margin:0;">🌐</div>
        <div><div class="tile-title">Бесплатный прокси</div><p class="subtext">Авто-подбор сервера для Telegyou</p></div>
      </div>

      <div class="card row-card" onclick="nativeOpen('more')">''', "прокси")

# снег и гирлянда: один набор настроек — во «Внешнем виде» (нативном).
# Быстрые тумблеры здесь убраны, чтобы настройки не повторялись в двух разделах.
rep('''      <div class="section-label">ЦВЕТ</div>''', '''      <div class="card row-card" onclick="nativeOpen('appearance')">
        <div class="icon-badge" style="margin:0;"><svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M12 2v20M3.34 7l17.32 10M20.66 7L3.34 17"/><circle cx="12" cy="12" r="2.4"/></svg></div>
        <div><div class="tile-title" style="font-size:16px;">Снег и гирлянда</div><p class="subtext">Все настройки во «Внешнем виде»</p></div>
      </div>
      <div class="section-label">ЦВЕТ</div>''', "снег")

# кнопка назад на остальных вкладках
rep('''    screen.innerHTML = `
      <div class="card">
        <h2 style="margin:0 0 4px;font-size:22px;">Удалённые</h2>''', '''    screen.innerHTML = `
      <div class="back-row">${backButton()}</div>
      <div class="card">
        <h2 style="margin:0 0 4px;font-size:22px;">Удалённые</h2>''', "назад: удалённые")
rep('''    screen.innerHTML = `
      <div class="card" style="display:flex;justify-content:space-between;align-items:center;">
        <div>
          <h2 style="margin:0 0 4px;font-size:22px;">Внешний вид</h2>''', '''    screen.innerHTML = `
      <div class="back-row">${backButton()}</div>
      <div class="card" style="display:flex;justify-content:space-between;align-items:center;">
        <div>
          <h2 style="margin:0 0 4px;font-size:22px;">Внешний вид</h2>''', "назад: вид")
rep('''    screen.innerHTML = `
      <div class="card" style="display:flex;justify-content:space-between;align-items:center;position:relative;">''', '''    screen.innerHTML = `
      <div class="back-row">${backButton()}</div>
      <div class="card" style="display:flex;justify-content:space-between;align-items:center;position:relative;">''', "назад: архив")

# архив: список отдельно, поиск во время набора, свайп
a = h.find("    const filtered = state.archiveItems.filter(")
b = h.find("\n\n    screen.innerHTML = `", a)
if a < 0 or b < 0:
    bad.append("фильтр архива")
else:
    h = h[:a].rstrip(" ") + h[b + 2:]
s0 = h.find('      <div id="archive-list">\n')
s1 = h.find("    `;\n  }\n}\n", s0)
if s0 < 0 or s1 < 0:
    bad.append("список архива")
else:
    h = h[:s0] + '      <p class="subtext" style="padding:0 4px 8px;">Смахни запись влево, чтобы удалить.</p>\n      <div id="archive-list">${archiveListHTML()}</div>\n' + h[s1:]
    h = h.replace("    `;\n  }\n}\n", "    `;\n    attachArchiveSwipe();\n  }\n}\n", 1)
rep('''onchange="state.archiveQuery=this.value;render();" />''', '''oninput="state.archiveQuery=this.value;updateArchiveList();" enterkeyhint="search" onkeydown="if(event.key==='Enter')this.blur();" />''', "поиск")

JS = '''function backButton() {
  return `<button class="back-btn" aria-label="Назад" onclick="backPressed()"><svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3.6" stroke-linecap="round" stroke-linejoin="round"><path d="M20 12H5"/><path d="M11 5l-7 7 7 7"/></svg></button>`;
}

function backPressed() {
  if (state.subView || document.querySelector('.modal-backdrop.open') || state.tab !== 0) goBack();
  else nativeOpen('close');
}

function toggleSnow() {
  state.snow = !state.snow;
  if (NATIVE && NATIVE.setSnow) NATIVE.setSnow(state.snow);
  saveState(); render();
}

function toggleGarland() {
  state.garland = !state.garland;
  if (NATIVE && NATIVE.setGarland) NATIVE.setGarland(state.garland);
  saveState(); render(); drawGarland();
}

function archiveFiltered() {
  const q = (state.archiveQuery || '').toLowerCase();
  return state.archiveItems.filter(it =>
    (state.archiveCat === 'Все' || it.cat === state.archiveCat) &&
    (!q || it.text.toLowerCase().includes(q) || it.sender.toLowerCase().includes(q)));
}

function archiveListHTML() {
  const list = archiveFiltered();
  if (!list.length) {
    return `<div style="text-align:center;padding:34px 12px;">
      <p class="subtext" style="margin-bottom:12px;">Ничего не найдено.</p>
      <button class="swatch-btn" style="margin:0 auto;" onclick="state.archiveCat='Все';state.archiveQuery='';render();">Сбросить фильтры</button>
    </div>`;
  }
  return list.map(it => `
    <div class="swipe-wrap" data-index="${state.archiveItems.indexOf(it)}">
      <div class="swipe-bg">Удалить</div>
      <div class="swipe-fg solid">
        <div style="display:flex;justify-content:space-between;font-size:12px;margin-bottom:6px;">
          <span style="font-weight:700;">${esc(it.sender)}</span>
          <span class="subtext">${esc(it.time)}</span>
        </div>
        <div style="font-size:14px;line-height:1.4;">${esc(it.text)}</div>
      </div>
    </div>`).join('');
}

function updateArchiveList() {
  const box = document.getElementById('archive-list');
  if (!box) return;
  box.innerHTML = archiveListHTML();
  attachArchiveSwipe();
}

function attachArchiveSwipe() {
  attachSwipeHandlers('#archive-list .swipe-fg', (el) => {
    const i = Number(el.parentElement.dataset.index);
    const item = state.archiveItems[i];
    if (!item) return;
    if (NATIVE && NATIVE.remove && item.id) NATIVE.remove(item.id);
    state.archiveItems.splice(i, 1);
    saveState();
    updateArchiveList();
    showToast('Удалено из архива');
  });
}

function drawGarland() {
  const svg = document.getElementById('ny-garland');
  if (!svg) return;
  if (!state.garland) { svg.innerHTML = ''; return; }
  const w = svg.clientWidth || 390, n = Math.max(3, Math.round(w / 120)), seg = w / n;
  const colors = ['#FF4D5A', '#FFD23F', '#3DDC84', '#4FB6FF', '#C77DFF'];
  let wire = '', bulbs = '', k = 0;
  for (let i = 0; i < n; i++) {
    const x = seg * i;
    wire += `M${x} 3Q${x + seg / 2} 25 ${x + seg} 3`;
    [0.14, 0.33, 0.5, 0.67, 0.86].forEach(t => {
      const bx = x + seg * t, by = 3 + 44 * t * (1 - t) + 5;
      bulbs += `<circle cx="${bx.toFixed(1)}" cy="${by.toFixed(1)}" r="3.8" fill="${colors[k % 5]}" style="animation-delay:-${(k % 5) * 0.32}s"/>`;
      k++;
    });
  }
  svg.innerHTML = `<path d="${wire}" fill="none" stroke="#2F6B45" stroke-width="1.6"/>${bulbs}`;
}

document.addEventListener('focusin', (e) => {
  if (e.target.matches('input:not([type=range]), textarea')) document.body.classList.add('typing');
});
document.addEventListener('focusout', () => document.body.classList.remove('typing'));
window.addEventListener('resize', drawGarland);

function attachSwipeHandlers(selector, onRemove) {'''
rep("function attachSwipeHandlers(selector, onRemove) {", JS, "функции")

# свайп: только по горизонтали, отменённый жест ничего не удаляет
a = h.find("  document.querySelectorAll(selector).forEach(card => {\n    let startX = 0")
b = h.find("\nfunction toggleKey(key)", a)
if a < 0 or b < 0:
    bad.append("обработчик свайпа")
else:
    h = h[:a] + '''  document.querySelectorAll(selector).forEach(card => {
    let startX = 0, startY = 0, dx = 0, pointer = null, dragging = false;
    card.addEventListener('pointerdown', (e) => {
      if (pointer !== null) return;
      pointer = e.pointerId; startX = e.clientX; startY = e.clientY; dx = 0; dragging = false;
    });
    card.addEventListener('pointermove', (e) => {
      if (e.pointerId !== pointer) return;
      const mx = e.clientX - startX, my = e.clientY - startY;
      if (!dragging) {
        if (mx > -8 || Math.abs(mx) < Math.abs(my) * 1.5) return;
        dragging = true;
        card.style.transition = 'none';
        try { card.setPointerCapture(pointer); } catch (_) {}
      }
      dx = Math.min(0, mx);
      card.style.transform = `translateX(${dx}px)`;
    });
    const end = (e, cancelled) => {
      if (e.pointerId !== pointer) return;
      pointer = null;
      if (!dragging) return;
      dragging = false;
      card.style.transition = 'transform 0.22s ease';
      if (!cancelled && dx < -Math.max(75, card.offsetWidth * 0.3)) {
        card.style.transform = 'translateX(-110%)';
        setTimeout(() => onRemove(card), 180);
      } else {
        card.style.transform = 'translateX(0)';
      }
    };
    card.addEventListener('pointerup', (e) => end(e, false));
    card.addEventListener('pointercancel', (e) => end(e, true));
  });
}
''' + h[b:]

rep("  if (open) open.classList.remove('open'); else state.subView = null;\n  render();",
    "  if (open) open.classList.remove('open');\n  else if (state.subView) state.subView = null;\n  else if (state.tab !== 0) { switchTab(0); return; }\n  render();", "назад по вкладкам")
rep("const sub = Boolean(state.subView) || Boolean(document.querySelector('.modal-backdrop.open'));",
    "const sub = Boolean(state.subView) || state.tab !== 0 || Boolean(document.querySelector('.modal-backdrop.open'));", "системная назад")
rep("    state.archiveItems = s.archive;\n", "    state.archiveItems = s.archive;\n    if (typeof s.snow === 'boolean') state.snow = s.snow;\n    if (typeof s.garland === 'boolean') state.garland = s.garland;\n", "снег из настроек")
rep("  archiveItems: [],\n", "  archiveItems: [],\n  snow: true,\n  garland: true,\n", "снег по умолчанию")
rep("setupDockDrag();\nupdateDockPill(state.tab);\nrender();", "setupDockDrag();\nupdateDockPill(state.tab);\nrender();\ndrawGarland();", "запуск гирлянды")
if bad:
    print("WARNING page: не найдены места: " + ", ".join(bad))
else:
    open(P, "w", encoding="utf-8").write(h)
    print("page: HTML готов")
PY
