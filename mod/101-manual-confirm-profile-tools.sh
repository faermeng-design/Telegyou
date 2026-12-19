#!/bin/bash
# Telegyou: manual VPN confirmation, hide proxy sponsor, jump-to-start,
# channel join date and local visual gift decorations. No build is run here.
set -e
cd "$(dirname "$0")/.."
python3 - <<'PY'
import sys, os
sys.path.insert(0, 'mod')
from _ascii import to_ascii, install
B='TMessagesProj/src/main/java/org/telegram/'
# Hide only the official proxy promo dialog from the normal chat-list projection.
p=B+'ui/DialogsActivity.java'
s=open(p,encoding='utf-8').read()
old='''            return messagesController.getDialogs(folderId);'''
new='''            return filterTelegyouProxySponsorDialogs(messagesController, messagesController.getDialogs(folderId));'''
if 'filterTelegyouProxySponsorDialogs(messagesController, messagesController.getDialogs(folderId))' not in s:
    if old not in s: raise SystemExit('101 dialogs array anchor missing')
    s=s.replace(old,new,1)
old_unread='''                return messagesController.dialogsUnreadOnly;'''
new_unread='''                return filterTelegyouProxySponsorDialogs(messagesController, messagesController.dialogsUnreadOnly);'''
if new_unread not in s:
    if s.count(old_unread)!=1: raise SystemExit('101 unread dialogs anchor missing')
    s=s.replace(old_unread,new_unread,1)
method='''    private ArrayList<TLRPC.Dialog> filterTelegyouProxySponsorDialogs(MessagesController controller, ArrayList<TLRPC.Dialog> source) {
        ArrayList<TLRPC.Dialog> result = new ArrayList<>(source.size());
        for (int i = 0; i < source.size(); i++) {
            TLRPC.Dialog dialog = source.get(i);
            if (dialog == null || !controller.isPromoDialog(dialog.id, true)) result.add(dialog);
        }
        return result;
    }

'''
anchor='''    public ArrayList<TLRPC.Dialog> getDialogsArray(int currentAccount, int dialogsType, int folderId, boolean frozen) {'''
if 'filterTelegyouProxySponsorDialogs(MessagesController controller' not in s:
    if s.count(anchor)!=1: raise SystemExit('101 dialogs method anchor missing')
    s=s.replace(anchor,method+anchor,1)
open(p,'w',encoding='utf-8').write(s)

# Suppress the read-time suffix while retaining the checkmark/read-time feature itself.
p=B+'messenger/TelegyouReadTime.java'
if os.path.exists(p):
    s=open(p,encoding='utf-8').read()
    s=s.replace('return " · " + TelegyouLang.t("проч.") + " " + time;', 'return "";')
    open(p,'w',encoding='utf-8').write(s)
else:
    # The module is applied after 088 and this file is normally already installed.
    pass

# Add a native menu action to return to the oldest currently reachable message.
p=B+'ui/ChatActivity.java'
s=open(p,encoding='utf-8').read()
anchor='''            translateItem = headerItem.lazilyAddSubItem(translate, R.drawable.msg_translate, LocaleController.getString(R.string.TranslateMessage));
            updateTranslateItemVisibility();'''
insert=anchor+'''\n            headerItem.lazilyAddSubItem(0x7e22, R.drawable.caption_arrow_up, org.telegram.messenger.TelegyouLang.t("Вернуться в начало"));'''
if '0x7e22' not in s:
    if s.count(anchor)!=1: raise SystemExit('101 chat menu insertion anchor missing')
    s=s.replace(anchor,insert,1)
anchor='''                } else if (id == translate) {'''
block='''                } else if (id == 0x7e22) {
                    final int[] attempts = {0};
                    Runnable[] loadOlder = new Runnable[1];
                    loadOlder[0] = () -> {
                        if (chatListView == null || chatLayoutManager == null || chatAdapter == null) return;
                        // Position zero is the newest end in Telegram's reversed chat list.
                        // The oldest edge is the last adapter position and is governed by endReached.
                        chatLayoutManager.scrollToPosition(Math.max(0, chatAdapter.getItemCount() - 1));
                        if (endReached[0] || attempts[0]++ >= 100) return;
                        checkScrollForLoad(true);
                        AndroidUtilities.runOnUIThread(loadOlder[0], 220);
                    };
                    loadOlder[0].run();
                } else if (id == translate) {'''
if 'id == 0x7e22' not in s:
    if s.count(anchor)!=1: raise SystemExit('101 chat menu action anchor missing')
    s=s.replace(anchor,block,1)
open(p,'w',encoding='utf-8').write(s)

# Install the profile decoration settings page and route it through the native settings bridge.
install('TelegyouVisualGifts.java',B+'ui/')
install('TelegyouVisualGiftsFragment.java',B+'ui/')
p='mod/java/TelegyouDeepLink.java'
s=open(p,encoding='utf-8').read()
if 'case "visual_gifts"' not in s:
    a='''            case "archive_settings":
                dst = new TelegyouArchiveSettingsFragment();
                break;'''
    b=a+'''\n            case "visual_gifts":
                dst = new TelegyouVisualGiftsFragment();
                break;'''
    if s.count(a)!=1: raise SystemExit('101 deep-link route anchor missing')
    s=s.replace(a,b,1)
    a='''        if (f instanceof TelegyouArchiveSettingsFragment) return "archive_settings";'''
    if s.count(a)!=1: raise SystemExit('101 deep-link section anchor missing')
    s=s.replace(a,a+'\n        if (f instanceof TelegyouVisualGiftsFragment) return "visual_gifts";',1)
    open(p,'w',encoding='utf-8').write(to_ascii(s))

# Add a searchable entry; the visible «Ещё» row is generated by module 096.
p='TMessagesProj/src/main/assets/telegyou/index.html'
s=open(p,encoding='utf-8').read()
if "t: 'Визуальные подарки'" not in s:
    start=s.find('var SETTINGS_INDEX = [')
    stop=s.find('\n];', start)
    if start < 0 or stop < 0: raise SystemExit('101 SETTINGS_INDEX bounds missing')
    gift="  { t: 'Визуальные подарки', s: 'украшение профиля подарком или NFT', k: 'подарок подарки nft визуальный профиль', go: function(){ nativeOpen('visual_gifts'); } },\n"
    s=s[:stop] + gift + s[stop:]
    open(p,'w',encoding='utf-8').write(s)

# Profile header: compact calendar button near channel name, plus local gift label/ring.
p=B+'ui/ProfileActivity.java'
s=open(p,encoding='utf-8').read()
if 'telegyouJoinDateIcon' not in s:
    field='''    private SimpleTextView nameTextView;'''
    if s.count(field)!=1: raise SystemExit('101 profile field anchor missing')
    s=s.replace(field,field+'\n    private ImageView telegyouJoinDateIcon;',1)
    add='''        avatarContainer2.addView(nameTextView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 109, -6, 0, 0));'''
    code='''        avatarContainer2.addView(nameTextView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 109, -6, 0, 0));
        telegyouJoinDateIcon = new ImageView(context);
        telegyouJoinDateIcon.setImageResource(R.drawable.msg_calendar);
        telegyouJoinDateIcon.setColorFilter(getThemedColor(Theme.key_actionBarDefaultSubtitle));
        telegyouJoinDateIcon.setPadding(dp(2), dp(2), dp(2), dp(2));
        telegyouJoinDateIcon.setContentDescription("Дата вступления");
        telegyouJoinDateIcon.setVisibility(currentChat != null ? View.VISIBLE : View.GONE);
        FrameLayout.LayoutParams joinDateLp = LayoutHelper.createFrame(18, 18, Gravity.LEFT | Gravity.TOP);
        avatarContainer2.addView(telegyouJoinDateIcon, joinDateLp);
        nameTextView.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (telegyouJoinDateIcon != null) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) telegyouJoinDateIcon.getLayoutParams();
                lp.leftMargin = nameTextView.getLeft() + nameTextView.getMeasuredWidth() + dp(3);
                lp.topMargin = nameTextView.getTop() + dp(2);
                telegyouJoinDateIcon.setLayoutParams(lp);
            }
        });
        telegyouJoinDateIcon.setOnClickListener(v -> showTelegyouJoinDate());'''
    s=s.replace(add,code,1)
    # Add date helper method before updateProfileData, anchored on unique declaration.
    decl='''    private void updateProfileData(boolean reload) {'''
    helper='''    private void showTelegyouJoinDate() {
        if (currentChat == null) return;
        if (!ChatObject.isChannel(currentChat)) {
            int date = 0;
            if (chatInfo != null && chatInfo.participants != null) {
                TLRPC.ChatParticipant self = chatInfo.participants.self_participant;
                if (self != null && self.user_id == getUserConfig().clientUserId) date = self.date;
                for (int i = 0; date == 0 && i < chatInfo.participants.participants.size(); i++) {
                    TLRPC.ChatParticipant participant = chatInfo.participants.participants.get(i);
                    if (participant != null && participant.user_id == getUserConfig().clientUserId) date = participant.date;
                }
            }
            if (date > 0) showTelegyouJoinDateDialog(date, false);
            else BulletinFactory.of(this).createSimpleBulletin(R.raw.error, "Дата вступления недоступна для этой группы").show();
            return;
        }
        TLRPC.TL_channels_getParticipant req = new TLRPC.TL_channels_getParticipant();
        req.channel = MessagesController.getInputChannel(currentChat);
        req.participant = getMessagesController().getInputPeer(getUserConfig().clientUserId);
        getConnectionsManager().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (response instanceof TLRPC.TL_channels_channelParticipant) {
                showTelegyouJoinDateDialog(((TLRPC.TL_channels_channelParticipant) response).participant.date, true);
            } else {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.error, "Не удалось получить дату вступления").show();
            }
        }));
    }

    private void showTelegyouJoinDateDialog(int date, boolean channel) {
        String formatted = new java.text.SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(new java.util.Date((long) date * 1000L));
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), resourcesProvider);
        builder.setTitle("Дата вступления");
        builder.setMessage("Ты " + (channel ? "подписался на этот канал: " : "вступил в эту группу: ") + formatted);
        builder.setPositiveButton(LocaleController.getString(R.string.OK), null);
        showDialog(builder.create());
    }

    private void updateTelegyouJoinDateVisibility() {
        if (telegyouJoinDateIcon != null) {
            telegyouJoinDateIcon.setVisibility(currentChat != null ? View.VISIBLE : View.GONE);
        }
    }

'''+decl
    if s.count(decl)!=1: raise SystemExit('101 profile method anchor missing')
    s=s.replace(decl,helper,1)
    # Refresh icon visibility when the channel title is refreshed.
    anchor='''                profileStatusText = appendCommunityHiddenRow(profileStatusString);'''
    if s.count(anchor)!=1: raise SystemExit('101 profile chat refresh anchor missing')
    s=s.replace(anchor,'                updateTelegyouJoinDateVisibility();\n'+anchor,1)
    # Name-adjacent textual badge is local to the account's own profile only.
    anchor='''                nameTextView.setText(newString);'''
    if s.count(anchor)!=1: raise SystemExit('101 profile self-name anchor missing')
    s=s.replace(anchor,'''                String visualGiftLabel = user.self ? TelegyouVisualGifts.profileLabel() : "";
                nameTextView.setText(visualGiftLabel.length() == 0 ? newString : newString + "  ·  " + visualGiftLabel);''',1)
    # Draw a subtle outline on the owner's avatar only when the selected placement is avatar.
    anchor='''                super.dispatchDraw(canvas);
                if (animatedEmojiDrawable != null && animatedEmojiDrawable.getImageReceiver() != null) {'''
    if s.count(anchor)!=1: raise SystemExit('101 profile avatar draw anchor missing')
    s=s.replace(anchor,'''                super.dispatchDraw(canvas);
                if (userId == getUserConfig().clientUserId) {
                    TelegyouVisualGifts.drawAvatar(canvas, getWidth(), getHeight());
                }
                if (animatedEmojiDrawable != null && animatedEmojiDrawable.getImageReceiver() != null) {''',1)
    open(p,'w',encoding='utf-8').write(to_ascii(s))

print('101: features installed')
PY
