#!/bin/bash
# Profile date subtitle + independent visibility settings (no calendar row/icon).
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install

B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouDateDisplay.java", B + "messenger/")
install("TelegyouDateDisplayFragment.java", B + "ui/")

profile_path = B + "ui/ProfileActivity.java"
s = open(profile_path, encoding="utf-8").read()
MARK = "telegyou:profile-date-line"
if MARK not in s:
    def patch(old, new, name):
        global s
        count = s.count(old)
        if count != 1:
            raise SystemExit("profile-date: expected one anchor for %s, found %d" % (name, count))
        s = s.replace(old, new, 1)

    patch(
        "    private TLRPC.ChannelParticipant currentChannelParticipant;",
        "    private TLRPC.ChannelParticipant currentChannelParticipant;\n"
        "    private CharSequence telegyouDateLine; // " + MARK + "\n"
        "    private int conversationDateRow, conversationDateDivider, conversationDate;\n    private boolean telegyouDateRequestStarted;",
        "date fields",
    )

    patch(
        "        setActionsMode();\n\n        additionNavigationBarHeight = hasMainTabs ? dp(DialogsActivity.MAIN_TABS_HEIGHT_WITH_MARGINS) : 0;",
        "        setActionsMode();\n"
        "        loadTelegyouProfileDate();\n\n"
        "        additionNavigationBarHeight = hasMainTabs ? dp(DialogsActivity.MAIN_TABS_HEIGHT_WITH_MARGINS) : 0;",
        "load profile date",
    )

    patch(
        "                chatInfo = chatFull;\n                if (mergeDialogId == 0 && chatInfo.migrated_from_chat_id != 0) {",
        "                chatInfo = chatFull;\n"
        "                loadTelegyouProfileDate();\n"
        "                if (mergeDialogId == 0 && chatInfo.migrated_from_chat_id != 0) {",
        "refresh group date after chat info",
    )

    patch(
        "        onlineTextView.setTextSizePx(dp(13.5f));\n        onlineTextView.setGravity(Gravity.LEFT);",
        "        onlineTextView.setTextSizePx(dp(13.5f));\n"
        "        onlineTextView.setMaxLines(2);\n"
        "        onlineTextView.setGravity(Gravity.LEFT);",
        "allow date subtitle line",
    )

    patch(
        "    /** The status from the profile data, shown under the name. */\n    private CharSequence profileStatusText;",
        """    /** The status from the profile data, shown under the name. */
    private CharSequence profileStatusText;

    private void loadTelegyouProfileDate() {
        if (telegyouDateRequestStarted) {
            return;
        }
        telegyouDateRequestStarted = true;
        if (userId != 0) {
            if (!org.telegram.messenger.TelegyouDateDisplay.showPrivate() || userId == getUserConfig().getClientUserId()) {
                return;
            }
            final long directDialogId = arguments.getLong("dialog_id", userId);
            getMessagesStorage().getTelegyouOldestMessageDate(directDialogId, date -> {
                if (date > 0 && getParentActivity() != null) {
                    conversationDate = date;
                    updateListAnimated(false);
                }
            });
            return;
        }
        if (currentChat == null) {
            return;
        }
        if (ChatObject.isChannel(currentChat)) {
            if (currentChat.megagroup) {
                if (!org.telegram.messenger.TelegyouDateDisplay.showGroups()) {
                    return;
                }
            } else if (!org.telegram.messenger.TelegyouDateDisplay.showChannels()) {
                return;
            }
            final boolean isGroup = currentChat.megagroup;
            final TLRPC.Chat chatForDate = currentChat;
            final TLRPC.User self = getUserConfig().getCurrentUser();
            if (self == null) {
                return;
            }
            getMessagesController().getChannelParticipant(chatForDate, self, participant ->
                    AndroidUtilities.runOnUIThread(() -> {
                        if (participant != null && !participant.left && participant.date > 0
                                && currentChat != null && currentChat.id == chatForDate.id) {
                            setTelegyouDateLine(isGroup ? "Зашёл" : "Подписался", participant.date);
                        }
                    }));
            return;
        }
        if (!org.telegram.messenger.TelegyouDateDisplay.showGroups()) {
            return;
        }
        if (chatInfo == null || chatInfo.participants == null || chatInfo.participants.participants == null) {
            telegyouDateRequestStarted = false;
            return;
        }
        long selfId = getUserConfig().getClientUserId();
        for (TLRPC.ChatParticipant participant : chatInfo.participants.participants) {
            if (participant.user_id == selfId && participant.date > 0) {
                setTelegyouDateLine("Зашёл", participant.date);
                return;
            }
        }
    }

    private void setTelegyouDateLine(String label, int date) {
        if (date <= 0) {
            return;
        }
        telegyouDateLine = org.telegram.messenger.TelegyouLang.t(label) + " ("
                + LocaleController.formatDateTime(date, true) + ")";
        updateOnlineText(true);
    }""",
        "date subtitle helpers",
    )

    patch(
        "        } else {\n            text = profileStatusText;\n        }\n        if (onlineTextView.setTextAnimated(text, animated && !openAnimationInProgress) && fragmentView != null) {",
        """        } else {
            if (telegyouDateLine != null && !TextUtils.isEmpty(profileStatusText)) {
                text = new SpannableStringBuilder(profileStatusText).append("\\n").append(telegyouDateLine);
            } else if (telegyouDateLine != null) {
                text = telegyouDateLine;
            } else {
                text = profileStatusText;
            }
        }
        if (onlineTextView.setTextAnimated(text, animated && !openAnimationInProgress) && fragmentView != null) {""",
        "append date under status",
    )
    patch("        birthdayRow = -1;", """        birthdayRow = -1;
        conversationDateRow = conversationDateDivider = -1;""", "reset conversation date")
    patch("                infoStartRow = rowCount;", """                if (conversationDate > 0 && org.telegram.messenger.TelegyouDateDisplay.showPrivate()) {
                    conversationDateRow = rowCount++;
                    conversationDateDivider = rowCount++;
                }
                infoStartRow = rowCount;""", "conversation date card")
    patch("position == locationRow || position == numberRow || position == birthdayRow)", "position == locationRow || position == numberRow || position == birthdayRow || position == conversationDateRow)", "date type")
    patch("position == channelBalanceSectionRow || position == unofficialSecurityRiskDividerRow", "position == channelBalanceSectionRow || position == conversationDateDivider || position == unofficialSecurityRiskDividerRow", "date divider")
    patch("            put(++pointer, birthdayRow, sparseIntArray);", """            put(++pointer, birthdayRow, sparseIntArray);
            put(++pointer, conversationDateRow, sparseIntArray);
            put(++pointer, conversationDateDivider, sparseIntArray);""", "date diff")
    patch("                    boolean containsGift = false;\n                    if (position == birthdayRow) {", """                    boolean containsGift = false;
                    if (position == conversationDateRow) {
                        detailCell.setTextAndValue(LocaleController.formatDateTime(conversationDate, true),
                                org.telegram.messenger.TelegyouLang.t("Начало переписки"), false);
                    } else if (position == birthdayRow) {""", "date content")
    open(profile_path, "w", encoding="utf-8").write(s)
    print("profile-date: subtitle data installed; calendar row removed")
else:
    print("profile-date: already patched")

storage_path = B + "messenger/MessagesStorage.java"
storage = open(storage_path, encoding="utf-8").read()
STORAGE_MARK = "telegyou:oldest-dialog-message-date"
if STORAGE_MARK not in storage:
    anchor = "    public void getMessages(long dialogId, long mergeDialogId, boolean loadInfo, int count, int max_id, int offset_date, int minDate, int classGuid, int load_type, int mode, long replyMessageId, int loadIndex, boolean processMessages, boolean isTopic, Timer loaderLogger) {"
    method = '''    /** Reads the oldest message date currently cached for a private dialog. */
    public void getTelegyouOldestMessageDate(final long dialogId, final Utilities.Callback<Integer> callback) {
        storageQueue.postRunnable(() -> {
            int date = 0;
            SQLiteCursor cursor = null;
            try {
                cursor = database.queryFinalized(String.format(Locale.US,
                        "SELECT MIN(date) FROM messages_v2 WHERE uid = %d AND date > 0 AND mid > 0", dialogId));
                if (cursor.next()) {
                    date = cursor.intValue(0);
                }
            } catch (Throwable ignored) {
            } finally {
                if (cursor != null) {
                    cursor.dispose();
                }
            }
            final int result = date;
            AndroidUtilities.runOnUIThread(() -> {
                if (callback != null) callback.run(result);
            });
        });
    } // telegyou:oldest-dialog-message-date

'''
    if storage.count(anchor) != 1:
        raise SystemExit("profile-date: MessagesStorage anchor not found exactly once")
    storage = storage.replace(anchor, method + anchor, 1)
    open(storage_path, "w", encoding="utf-8").write(storage)
    print("profile-date: local earliest private-message date query installed")
else:
    print("profile-date: local date query already installed")
PY

echo "profile-date: готово"
