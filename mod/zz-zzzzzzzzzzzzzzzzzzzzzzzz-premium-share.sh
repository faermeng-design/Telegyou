#!/bin/bash
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install, to_ascii
B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouPremiumShare.java", B + "messenger/")

# Rehydrate only Telegyou envelopes in the main MessageObject layout pass.
p = B + "messenger/MessageObject.java"
s = open(p, encoding="utf-8").read()
marker = "TelegyouPremiumShare.render(messageText"
if marker not in s:
    start = s.find("        if (generateLayout) {\n            TextPaint paint;")
    end = s.find("        layoutCreated = generateLayout;", start)
    if start < 0 or end < 0:
        raise SystemExit("premium-share: MessageObject layout block missing")
    chunk = s[start:end]
    call = "            messageText = replaceAnimatedEmoji(messageText, paint.getFontMetricsInt());\n"
    if chunk.count(call) != 1:
        raise SystemExit("premium-share: animated emoji call not unique in layout block")
    chunk = chunk.replace(call, call + "            messageText = TelegyouPremiumShare.render(messageText, paint); // telegyou:premium-share\n", 1)
    s = s[:start] + chunk + s[end:]
    open(p, "w", encoding="utf-8").write(s)

# Offer a private-share action for premium sticker/custom emoji selections.
p = B + "ui/Components/ChatActivityEnterView.java"
s = open(p, encoding="utf-8").read()
field = "    private Activity parentActivity;\n"
if "telegyouSkipPremiumShare" not in s:
    if s.count(field) != 1:
        raise SystemExit("premium-share: ChatActivityEnterView field anchor missing")
    s = s.replace(field, field + "    private boolean telegyouSkipPremiumShare;\n", 1)
method = "    public void onStickerSelected(TLRPC.Document sticker, String query, Object parent, MessageObject.SendAnimationData sendAnimationData, boolean clearsInputField, boolean notify, int scheduleDate, int scheduleRepeatPeriod) {\n"
if "TelegyouPremiumShare.isPremium(sticker)" not in s:
    if s.count(method) != 1:
        raise SystemExit("premium-share: sticker selection method missing")
    gate = method + '''        if (!telegyouSkipPremiumShare && (!isInScheduleMode() || scheduleDate != 0)
                && org.telegram.messenger.TelegyouPremiumShare.isPremium(sticker)) {
            new AlertDialog.Builder(parentActivity)
                    .setTitle(org.telegram.messenger.TelegyouLang.t("Премиум-контент только для Telegyou"))
                    .setMessage(org.telegram.messenger.TelegyouLang.t("Этот стикер или премиум-эмодзи в исходном виде увидят только пользователи мода Telegyou. Остальные увидят обычную эмодзи-подстановку. Telegram может потребовать Premium для обычной отправки. Продолжить?"))
                    .setPositiveButton(org.telegram.messenger.TelegyouLang.t("Отправить для Telegyou"), (dialog, which) -> {
                        String envelope = org.telegram.messenger.TelegyouPremiumShare.encode(sticker);
                        if (envelope == null) {
                            android.widget.Toast.makeText(parentActivity, org.telegram.messenger.TelegyouLang.t("Не удалось упаковать этот файл (слишком большой или неподдерживаемый)."), android.widget.Toast.LENGTH_LONG).show();
                            return;
                        }
                        org.telegram.messenger.SendMessagesHelper.SendMessageParams params = org.telegram.messenger.SendMessagesHelper.SendMessageParams.of(envelope, dialog_id);
                        params.replyToMsg = replyingMessageObject;
                        params.replyToTopMsg = getThreadMessage();
                        params.replyQuote = replyingQuote;
                        params.notify = notify;
                        params.scheduleDate = scheduleDate;
                        params.scheduleRepeatPeriod = scheduleRepeatPeriod;
                        params.sendMessageChatArguments = parentFragment != null ? parentFragment.getMessageChatSendParams() : null;
                        params.monoForumPeer = getSendMonoForumPeerId();
                        params.suggestionParams = getSendMessageSuggestionParams();
                        org.telegram.messenger.SendMessagesHelper.getInstance(currentAccount).sendMessage(params);
                        android.widget.Toast.makeText(parentActivity, org.telegram.messenger.TelegyouLang.t("Отправлено: оригинал увидят только пользователи Telegyou"), android.widget.Toast.LENGTH_SHORT).show();
                        setStickersExpanded(false, true, false);
                        if (clearsInputField) setFieldText("");
                        if (delegate != null) delegate.onMessageSend(null, notify, scheduleDate, scheduleRepeatPeriod, 0);
                    })
                    .setNegativeButton(org.telegram.messenger.TelegyouLang.t("Обычная отправка"), (dialog, which) -> {
                        telegyouSkipPremiumShare = true;
                        try { onStickerSelected(sticker, query, parent, sendAnimationData, clearsInputField, notify, scheduleDate, scheduleRepeatPeriod); }
                        finally { telegyouSkipPremiumShare = false; }
                    })
                    .setNeutralButton(org.telegram.messenger.TelegyouLang.t("Отмена"), null)
                    .show();
            return;
        }
'''
    s = s.replace(method, gate, 1)
    open(p, "w", encoding="utf-8").write(s)
print("premium-share: private premium sticker/emoji path installed")
PY
