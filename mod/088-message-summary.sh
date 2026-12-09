#!/bin/bash
# Add Telegram's native summarizeText AI action to the message long-press menu.
set -e
python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java"
s = open(p, encoding="utf-8").read()
marker = "// telegyou:message-summary"
if marker in s:
    print("summary: already installed")
    raise SystemExit(0)
anchor = "    public final static int OPTION_OPEN_PROFILE = 104;"
if s.count(anchor) != 1:
    raise SystemExit("summary: option constants anchor missing")
s = s.replace(anchor, anchor + "\n    public final static int OPTION_TELEGYOU_SUMMARY = 105; // telegyou:message-summary", 1)
anchor = '''                    icons.add(R.drawable.msg_translate);
                }
                if (message.canEditMessage(currentChat)'''
insert = '''                    icons.add(R.drawable.msg_translate);
                    if (selectedObject.messageOwner != null && !TextUtils.isEmpty(selectedObject.messageOwner.message)) {
                        items.add(org.telegram.messenger.TelegyouLang.t("Короткий пересказ"));
                        options.add(OPTION_TELEGYOU_SUMMARY);
                        icons.add(R.drawable.msg_translate);
                    }
                }
                if (message.canEditMessage(currentChat)'''
if s.count(anchor) != 1:
    raise SystemExit("summary: message menu anchor missing")
s = s.replace(anchor, insert, 1)
anchor = '''                        processSelectedOption(options.get(i));
                    });'''
insert = '''                        int selectedOption = options.get(i);
                        if (selectedOption == OPTION_TELEGYOU_SUMMARY) {
                            requestTelegyouSummary(selectedObject);
                            closeMenu(false);
                        } else {
                            processSelectedOption(selectedOption);
                        }
                    });'''
if s.count(anchor) != 1:
    raise SystemExit("summary: menu click anchor missing")
s = s.replace(anchor, insert, 1)
anchor = "    private void processSelectedOption(int option) {"
method = '''    private void requestTelegyouSummary(final MessageObject object) { // telegyou:message-summary
        if (object == null || object.messageOwner == null || getParentActivity() == null) return;
        TLRPC.InputPeer peer = getMessagesController().getInputPeer(object.getDialogId());
        if (peer == null) return;
        TLRPC.TL_messages_summarizeText request = new TLRPC.TL_messages_summarizeText();
        request.flags |= 1;
        request.peer = peer;
        request.id = object.getId();
        request.to_lang = LocaleController.getInstance().getCurrentLocale().getLanguage();
        getConnectionsManager().sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (getParentActivity() == null) return;
            String summary = response instanceof TLRPC.TL_textWithEntities
                    ? ((TLRPC.TL_textWithEntities) response).text : null;
            if (TextUtils.isEmpty(summary)) {
                String reason = error == null
                        ? "Сервер не вернул краткий пересказ. Попробуйте позже."
                        : "Суммаризация недоступна для этого аккаунта или сообщения.";
                new AlertDialog.Builder(getParentActivity(), themeDelegate)
                        .setTitle(org.telegram.messenger.TelegyouLang.t("Короткий пересказ"))
                        .setMessage(org.telegram.messenger.TelegyouLang.t(reason))
                        .setPositiveButton(org.telegram.messenger.TelegyouLang.t("Закрыть"), null)
                        .show();
                return;
            }
            new AlertDialog.Builder(getParentActivity(), themeDelegate)
                    .setTitle(org.telegram.messenger.TelegyouLang.t("Короткий пересказ"))
                    .setMessage(summary)
                    .setPositiveButton(org.telegram.messenger.TelegyouLang.t("Закрыть"), null)
                    .show();
        }));
    }

'''
if s.count(anchor) != 1:
    raise SystemExit("summary: selected-option method anchor missing")
s = s.replace(anchor, method + anchor, 1)
open(p, "w", encoding="utf-8").write(s)
print("summary: Telegram AI action and explicit unavailable-state message installed")
PY
