#!/bin/bash
# Telegyou: детальная настройка архива и уведомлений (2 колонки, типы чатов, исключения) + пункт в меню ⋮ чата.
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import to_ascii, install

B = "TMessagesProj/src/main/java/org/telegram/"

def patch_once(path, anchor, repl, label):
    s = open(path, encoding="utf-8").read()
    c = s.count(anchor)
    if c != 1:
        raise SystemExit(f"095-archive: якорь '{label}' найден {c} раз в {path}")
    s = s.replace(anchor, repl, 1)
    open(path, "w", encoding="utf-8").write(s)

# 1) Нативный экран детальных настроек
install("TelegyouArchiveSettingsFragment.java", B + "ui/")
print("arch-settings: TelegyouArchiveSettingsFragment установлен")

# 2) Пункт «Уведомлять об удалении/изменении» в меню ⋮ чата (ChatActivity)
ca = B + "ui/ChatActivity.java"
ca_s = open(ca, encoding="utf-8").read()
if "telegyouArchNotifyItem" in ca_s:
    print("arch-settings: ChatActivity уже обновлён")
else:
    patch_once(
        ca,
        "    private ActionBarMenuItem.Item translateItem;",
        to_ascii(
            """    private ActionBarMenuItem.Item translateItem;
    private ActionBarMenuItem.Item telegyouArchNotifyItem;

    private void telegyouSyncArchNotifyItem() {
        if (telegyouArchNotifyItem == null) {
            return;
        }
        boolean on = org.telegram.messenger.TelegyouDeletedArchive.chatForced(getDialogId());
        telegyouArchNotifyItem.setIcon(on ? R.drawable.msg_notifications : R.drawable.msg_mute);
        if (telegyouArchNotifyItem.getView() instanceof ActionBarMenuSubItem) {
            ActionBarMenuSubItem sub = (ActionBarMenuSubItem) telegyouArchNotifyItem.getView();
            if (sub.checkView == null) {
                sub.makeCheckView(2);
                sub.setMultiline(false);
            }
            sub.setTextAndIcon(
                    org.telegram.messenger.TelegyouLang.t("Уведомлять об удалении/изменении"),
                    on ? R.drawable.msg_notifications : R.drawable.msg_mute
            );
            sub.setChecked(on);
        }
    }"""
        ),
        "ChatActivity translateItem field",
    )
    patch_once(
        ca,
        """            headerItem.setSubMenuDelegate(new ActionBarMenuItem.ActionBarSubMenuItemDelegate() {
                @Override
                public void onShowSubMenu() {
                    updateScrimSourceBitmap();
                }""",
        """            headerItem.setSubMenuDelegate(new ActionBarMenuItem.ActionBarSubMenuItemDelegate() {
                @Override
                public void onShowSubMenu() {
                    updateScrimSourceBitmap();
                    telegyouSyncArchNotifyItem();
                }""",
        "ChatActivity onShowSubMenu",
    )
    patch_once(
        ca,
        """            translateItem = headerItem.lazilyAddSubItem(translate, R.drawable.msg_translate, LocaleController.getString(R.string.TranslateMessage));
            updateTranslateItemVisibility();""",
        to_ascii(
            """            translateItem = headerItem.lazilyAddSubItem(translate, R.drawable.msg_translate, LocaleController.getString(R.string.TranslateMessage));
            updateTranslateItemVisibility();
            telegyouArchNotifyItem = headerItem.lazilyAddSubItem(
                    0x7e20,
                    org.telegram.messenger.TelegyouDeletedArchive.chatForced(getDialogId()) ? R.drawable.msg_notifications : R.drawable.msg_mute,
                    org.telegram.messenger.TelegyouLang.t("Уведомлять об удалении/изменении")
            );"""
        ),
        "ChatActivity lazilyAddSubItem",
    )
    patch_once(
        ca,
        """                } else if (id == search) {
                    openSearchWithText(isSupportedTags() ? "" : null);""",
        to_ascii(
            """                } else if (id == search) {
                    openSearchWithText(isSupportedTags() ? "" : null);
                } else if (id == 0x7e20) {
                    boolean telegyouOn = org.telegram.messenger.TelegyouDeletedArchive.toggleChatForced(currentAccount, getDialogId());
                    telegyouSyncArchNotifyItem();
                    if (BulletinFactory.canShowBulletin(ChatActivity.this)) {
                        BulletinFactory.of(ChatActivity.this).createSimpleBulletin(
                                telegyouOn ? R.raw.ic_unmute : R.raw.ic_mute,
                                telegyouOn
                                        ? org.telegram.messenger.TelegyouLang.t("Уведомления об удалении/изменении для этого чата включены")
                                        : org.telegram.messenger.TelegyouLang.t("Уведомления об удалении/изменении для этого чата отключены")
                        ).show();
                    }"""
        ),
        "ChatActivity click handler",
    )
    print("arch-settings: ChatActivity меню ⋮ подключено")

# 3) Мост TelegyouWebFragment
wf = B + "ui/TelegyouWebFragment.java"
wf_s = open(wf, encoding="utf-8").read()
if "setArchiveMatrix" in wf_s:
    print("arch-settings: TelegyouWebFragment уже обновлён")
else:
    patch_once(
        wf,
        '                o.put("archive_notify", TelegyouDeletedArchive.notifyEnabled());',
        """                o.put("archive_notify", TelegyouDeletedArchive.notifyEnabled());
                o.put("arch_cfg", TelegyouDeletedArchive.settingsJson(currentAccount));""",
        "TelegyouWebFragment load()",
    )
    patch_once(
        wf,
        """        @JavascriptInterface
        public void setArchiveNotify(boolean v) {
            TelegyouDeletedArchive.setNotifyEnabled(v);
        }""",
        """        @JavascriptInterface
        public void setArchiveNotify(boolean v) {
            TelegyouDeletedArchive.setNotifyEnabled(v);
        }

        @JavascriptInterface
        public void setArchiveMatrix(String what, boolean edit, int kind, boolean on) {
            if ("save".equals(what)) {
                TelegyouDeletedArchive.setSaveOn(edit, kind, on);
            } else if ("notify".equals(what)) {
                TelegyouDeletedArchive.setNotifyOn(edit, kind, on);
            }
        }

        @JavascriptInterface
        public void removeForcedChat(String idStr) {
            try {
                long id = Long.parseLong(idStr);
                TelegyouDeletedArchive.setChatForced(currentAccount, id, false);
            } catch (Throwable ignored) {
            }
        }""",
        "TelegyouWebFragment Bridge methods",
    )
    patch_once(
        wf,
        """                } else if ("archive".equals(page)) {
                    presentFragment(new TelegyouArchiveFragment());""",
        """                } else if ("archive".equals(page)) {
                    presentFragment(new TelegyouArchiveFragment());
                } else if ("archive_settings".equals(page)) {
                    presentFragment(new TelegyouArchiveSettingsFragment());""",
        "TelegyouWebFragment open()",
    )
    print("arch-settings: TelegyouWebFragment обновлён")

# 4) WebView (index.html): матрица 2 колонки, пресеты и список чатов-исключений
H = "TMessagesProj/src/main/assets/telegyou/index.html"
h = open(H, encoding="utf-8").read()
if "toggleArchMatrix" in h:
    print("arch-settings: index.html уже обновлён")
else:
    patch_once(
        H,
        "</style>\n</head>",
        r"""  .arch-matrix-title {
    font-size: 13px;
    font-weight: 700;
    color: var(--accent);
    margin: 10px 0 6px;
  }
  .arch-grid-table {
    display: grid;
    grid-template-columns: minmax(0, 1.55fr) minmax(0, 1fr) minmax(0, 1fr);
    align-items: center;
    row-gap: 4px;
    column-gap: 4px;
    width: 100%;
  }
  .arch-col-head {
    font-size: 12px;
    font-weight: 700;
    color: var(--text-muted);
    text-align: center;
    padding: 8px 4px;
    border-radius: 12px;
    cursor: pointer;
    user-select: none;
  }
  .arch-row-label {
    font-size: 14.5px;
    font-weight: 600;
    color: var(--text);
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    padding: 10px 4px 10px 0;
  }
  .arch-chk-cell {
    display: flex;
    align-items: center;
    justify-content: center;
    min-width: 44px;
    min-height: 44px;
    cursor: pointer;
    border-radius: 14px;
  }
  .m3-chk {
    width: 22px;
    height: 22px;
    border-radius: 7px;
    border: 2px solid var(--text-muted);
    display: inline-flex;
    align-items: center;
    justify-content: center;
    background: transparent;
    color: #FFFFFF;
    transition: background-color 0.16s ease, border-color 0.16s ease, transform 0.16s ease;
  }
  .m3-chk.on {
    background: var(--accent);
    border-color: var(--accent);
    color: #FFFFFF;
  }
  body.light-mode:not(.m3e-mode) .m3-chk.on {
    background: #1D1B20;
    border-color: #1D1B20;
  }
  .arch-preset-row {
    display: flex;
    flex-wrap: wrap;
    gap: 6px;
    margin: 4px 0 10px;
  }
  .arch-forced-list {
    display: flex;
    flex-wrap: wrap;
    gap: 6px;
    margin: 6px 0 10px;
  }
  .arch-forced-chip {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    max-width: 100%;
    padding: 7px 10px 7px 12px;
    border-radius: 999px;
    background: rgba(var(--accent-rgb), 0.16);
    color: var(--text);
    font-size: 13px;
    font-weight: 600;
  }
  .arch-forced-chip span {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
  .arch-forced-x {
    background: none;
    border: none;
    color: var(--text-muted);
    font-size: 16px;
    line-height: 1;
    padding: 0 2px;
    cursor: pointer;
  }
</style>
</head>""",
        "index.html </style>",
    )
    patch_once(
        H,
        "  notifs: [...DEFAULT_NOTIFS]",
        """  archCfg: { save_d: [true, true, true], save_e: [true, true, true], notify_d: [true, true, true], notify_e: [true, true, true], forced: [] },
  archCfgOpen: true,
  notifs: [...DEFAULT_NOTIFS]""",
        "index.html state",
    )
    patch_once(
        H,
        "    state.archive_notify = Boolean(s.archive_notify);",
        """    state.archive_notify = Boolean(s.archive_notify);
    if (s.arch_cfg && typeof s.arch_cfg === 'object') state.archCfg = s.arch_cfg;""",
        "index.html syncFromNative",
    )
    patch_once(
        H,
        """function toggleArchiveNotify() {
  state.archive_notify = !state.archive_notify;
  if (NATIVE && NATIVE.setArchiveNotify) NATIVE.setArchiveNotify(state.archive_notify);
  saveState();
  render();
}""",
        r"""function toggleArchiveNotify() {
  state.archive_notify = !state.archive_notify;
  if (NATIVE && NATIVE.setArchiveNotify) NATIVE.setArchiveNotify(state.archive_notify);
  saveState();
  render();
}

function ensureArchCfg() {
  if (!state.archCfg || typeof state.archCfg !== 'object') {
    state.archCfg = { save_d: [true, true, true], save_e: [true, true, true], notify_d: [true, true, true], notify_e: [true, true, true], forced: [] };
  }
  ['save_d', 'save_e', 'notify_d', 'notify_e'].forEach(k => {
    if (!Array.isArray(state.archCfg[k])) state.archCfg[k] = [true, true, true];
  });
  if (!Array.isArray(state.archCfg.forced)) state.archCfg.forced = [];
  return state.archCfg;
}

function toggleArchMatrix(what, edit, kind) {
  const cfg = ensureArchCfg();
  const key = (what === 'save' ? 'save_' : 'notify_') + (edit ? 'e' : 'd');
  const nxt = !Boolean(cfg[key][kind]);
  cfg[key][kind] = nxt;
  if (NATIVE && NATIVE.setArchiveMatrix) NATIVE.setArchiveMatrix(what, !!edit, Number(kind), nxt);
  saveState();
  render();
}

function toggleArchCol(what, edit) {
  const cfg = ensureArchCfg();
  const key = (what === 'save' ? 'save_' : 'notify_') + (edit ? 'e' : 'd');
  const allTrue = [0, 1, 2].every(k => Boolean(cfg[key][k]));
  const nxt = !allTrue;
  [0, 1, 2].forEach(k => {
    cfg[key][k] = nxt;
    if (NATIVE && NATIVE.setArchiveMatrix) NATIVE.setArchiveMatrix(what, !!edit, k, nxt);
  });
  saveState();
  render();
}

function setArchSavePreset(mode) {
  const cfg = ensureArchCfg();
  [0, 1, 2].forEach(k => {
    const dOn = (mode === 'all' || mode === 'del');
    const eOn = (mode === 'all' || mode === 'edit');
    cfg.save_d[k] = dOn;
    cfg.save_e[k] = eOn;
    if (NATIVE && NATIVE.setArchiveMatrix) {
      NATIVE.setArchiveMatrix('save', false, k, dOn);
      NATIVE.setArchiveMatrix('save', true, k, eOn);
    }
  });
  saveState();
  render();
}

function removeArchForced(idx) {
  const cfg = ensureArchCfg();
  const item = cfg.forced[idx];
  if (!item) return;
  cfg.forced.splice(idx, 1);
  if (NATIVE && NATIVE.removeForcedChat) NATIVE.removeForcedChat(String(item.id));
  saveState();
  render();
}

function archChkBox(on) {
  return `<span class="m3-chk ${on ? 'on' : ''}">${on ? '<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round"><polyline points="20 6 9 17 4 12"/></svg>' : ''}</span>`;
}

function archGridHTML(what, dArr, eArr) {
  const labels = [T('Личные чаты'), T('Группы'), T('Каналы')];
  return `
    <div class="arch-grid-table">
      <div></div>
      <div class="arch-col-head" onclick="toggleArchCol('${what}',false)">${T('Удалённые')}</div>
      <div class="arch-col-head" onclick="toggleArchCol('${what}',true)">${T('Изменённые')}</div>
      ${labels.map((lbl, k) => `
        <div class="arch-row-label">${esc(lbl)}</div>
        <div class="arch-chk-cell" onclick="toggleArchMatrix('${what}',false,${k})">${archChkBox(Boolean(dArr[k]))}</div>
        <div class="arch-chk-cell" onclick="toggleArchMatrix('${what}',true,${k})">${archChkBox(Boolean(eArr[k]))}</div>
      `).join('')}
    </div>
  `;
}

function archMatrixHTML() {
  const cfg = ensureArchCfg();
  const allOn = [0, 1, 2].every(k => cfg.save_d[k] && cfg.save_e[k]);
  const onlyDel = [0, 1, 2].every(k => cfg.save_d[k] && !cfg.save_e[k]);
  const onlyEdit = [0, 1, 2].every(k => !cfg.save_d[k] && cfg.save_e[k]);
  const forced = cfg.forced || [];
  return `
    <div class="card">
      <div style="display:flex;justify-content:space-between;align-items:center;cursor:pointer;" onclick="state.archCfgOpen=!state.archCfgOpen;render();">
        <div>
          <div class="tile-title" style="font-size:15.5px;">${T('Детальная настройка')}</div>
          <p class="subtext">${forced.length ? `${T('Всегда уведомлять из этих чатов')}: ${forced.length}` : T('Удалённые и изменённые по типам чатов')}</p>
        </div>
        <span class="subtext" style="font-size:18px;font-weight:700;">${state.archCfgOpen ? '▾' : '▸'}</span>
      </div>
      ${state.archCfgOpen ? `
        <div style="margin-top:12px;">
          <div class="arch-matrix-title">${T('Что сохранять в архив')}</div>
          <div class="arch-preset-row">
            <button class="swatch-btn ${allOn ? 'active' : ''}" style="padding:6px 12px;font-size:12.5px;" onclick="setArchSavePreset('all')">${T('Всё')}</button>
            <button class="swatch-btn ${onlyDel ? 'active' : ''}" style="padding:6px 12px;font-size:12.5px;" onclick="setArchSavePreset('del')">${T('Только удалённые')}</button>
            <button class="swatch-btn ${onlyEdit ? 'active' : ''}" style="padding:6px 12px;font-size:12.5px;" onclick="setArchSavePreset('edit')">${T('Только изменённые')}</button>
          </div>
          ${archGridHTML('save', cfg.save_d, cfg.save_e)}
          <div class="arch-matrix-title" style="margin-top:14px;">${T('О чём уведомлять')}</div>
          ${archGridHTML('notify', cfg.notify_d, cfg.notify_e)}
          <div class="arch-matrix-title" style="margin-top:14px;">${T('Всегда уведомлять из этих чатов')}</div>
          ${forced.length ? `
            <div class="arch-forced-list">
              ${forced.map((fc, idx) => `
                <div class="arch-forced-chip">
                  <span>${esc(fc.title || fc.id)}</span>
                  <button class="arch-forced-x" aria-label="${T('убрать')}" onclick="removeArchForced(${idx})">×</button>
                </div>
              `).join('')}
            </div>
          ` : `<p class="subtext" style="margin:4px 0 10px;">${T('Чатов нет')}</p>`}
          <button class="swatch-btn" style="width:100%;padding:10px 14px;font-weight:700;" onclick="nativeOpen('archive_settings')">${T('Выбрать чаты')}</button>
        </div>
      ` : ''}
    </div>
  `;
}""",
        "index.html toggleArchiveNotify",
    )
    patch_once(
        H,
        """        <div id="arch-menu" style="display:none;position:absolute;right:16px;top:64px;z-index:20;">
          <button class="swatch-btn" onclick="if(NATIVE)NATIVE.open('archive');">${T('Открыть полный архив')}</button>
        </div>""",
        """        <div id="arch-menu" style="display:none;position:absolute;right:16px;top:64px;z-index:20;">
          <div style="display:flex;flex-direction:column;gap:6px;">
            <button class="swatch-btn" onclick="if(NATIVE)NATIVE.open('archive');">${T('Открыть полный архив')}</button>
            <button class="swatch-btn" onclick="nativeOpen('archive_settings');">${T('Настройки архива')}</button>
          </div>
        </div>""",
        "index.html arch-menu",
    )
    patch_once(
        H,
        """      <div class="card switch-row" onclick="toggleArchiveNotify()">
        <div>
          <div class="tile-title" style="font-size:16px;">${T('Сообщения об удалённых и изменённых')}</div>
          <p class="subtext">${T('Уведомлять, когда собеседник удаляет или изменяет сообщение')}</p>
        </div>
        <div class="switch ${state.archive_notify ? 'on' : ''}"></div>
      </div>""",
        """      <div class="card switch-row" onclick="toggleArchiveNotify()">
        <div>
          <div class="tile-title" style="font-size:16px;">${T('Сообщения об удалённых и изменённых')}</div>
          <p class="subtext">${T('Уведомлять, когда собеседник удаляет или изменяет сообщение')}</p>
        </div>
        <div class="switch ${state.archive_notify ? 'on' : ''}"></div>
      </div>

      ${archMatrixHTML()}""",
        "index.html archive switch row",
    )
    print("arch-settings: index.html обновлён")
PY
