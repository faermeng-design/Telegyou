#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
import sys
sys.path.insert(0,'mod')
from _ascii import install
ui=Path('TMessagesProj/src/main/java/org/telegram/ui')
for name in ('TelegyouNick','TelegyouNickInventory','TelegyouPlacement','TelegyouProfileEditor'):
    install(name+'.java',str(ui)+'/')

def patch(file,old,new):
    path=ui/file
    src=path.read_text()
    if new in src: return
    if src.count(old)!=1: raise ValueError((file,old,src.count(old)))
    path.write_text(src.replace(old,new))

def styled(call,paint,uid):
    return f'''android.text.TextPaint nickPaint = {paint};
                android.text.TextPaint savedNick = org.telegram.ui.TelegyouNick.begin(this,nickPaint,{uid},currentAccount);
                try {{ {call} }} finally {{ org.telegram.ui.TelegyouNick.end(nickPaint,savedNick); }}'''

for file,call,uid in [
    ('Cells/DialogCell.java','SpoilerEffect.layoutDrawMaybe(nameLayout, canvas);','currentDialogId'),
    ('Cells/ChatMessageCell.java','nameLayout.draw(canvas);','currentUser == null ? 0L : currentUser.id')]:
    patch(file,call,styled(call,'nameLayout.getPaint()',uid))
anchor='private class SimpleTextConnectedView extends SimpleTextView {'
patch('Components/ChatAvatarContainer.java',anchor,anchor+'''
        @Override protected void onDraw(Canvas canvas) {
            if (this != titleTextView || parentFragment == null) {
                super.onDraw(canvas);
                return;
            }
            '''+styled('super.onDraw(canvas);','getTextPaint()','parentFragment.getDialogId()')+'''
        }''')
patch('../messenger/BadgeManager.java','private static Bitmap bitmapOf(String name)', 'public static Bitmap bitmapOf(String name)')

profile='ProfileActivity.java'
anchor='final int wasRightDrawableX = getRightDrawableX();'
patch(profile,anchor+'\n                super.onDraw(canvas);',anchor+'\n                '+styled('super.onDraw(canvas);','getTextPaint()','userId'))
anchor='private FrameLayout avatarContainer2;'
patch(profile,anchor,anchor+'''
    private TelegyouPlacement telegyouPlacement;
    private boolean editTelegyouOnReturn;
    private TelegyouProfileEditor telegyouEditor;

    boolean requestTelegyouEditor(long id) {
        if (userId!=id || id!=getUserConfig().getClientUserId()) return false;
        editTelegyouOnReturn=true;
        return true;
    }

    void closeTelegyouEditor(TelegyouProfileEditor editor) {
        if (telegyouEditor!=editor) return;
        telegyouEditor=null;
        telegyouPlacement.draft=null;
        ((FrameLayout)fragmentView).removeView(editor);
        refreshTelegyouPlacement();
    }

    void refreshTelegyouPlacement() {
        if (telegyouPlacement == null || avatarContainer2 == null || !avatarContainer2.isAttachedToWindow()) return;
        updateProfileData(false);
        needLayout(false);
        avatarContainer2.invalidate();
    }''')
anchor='avatarContainer2.addView(ratingView);'
patch(profile,anchor,anchor+'''
        if (userId > 0 && !isBot) {
            telegyouPlacement = new TelegyouPlacement(avatarContainer2,userId,this);
            TelegyouNick.profiles.put(this,Boolean.TRUE);
            TelegyouEdgeClient.ensureBadgesLoaded();
        }''')
# Telegram recomputes different subsets of the transforms in scroll and
# expansion callbacks. Neither may use our previous output as its input.
for method in ('private void needLayout(boolean animated) {',
               'private void setAvatarExpandProgress(float animatedFracture) {'):
    patch(profile,method,method+'''
        if (telegyouPlacement != null) telegyouPlacement.restoreNative();''')
applyPlacement='''        if (telegyouPlacement != null && avatarContainer != null && nameTextView != null && onlineTextView != null) {
            float telegyouPull=(extraHeight-getHeaderExtraHeight()) /
                    (float)Math.max(1,avatarContainer2.getMeasuredWidth()-newTop-getHeaderOnlyExtraHeight());
            telegyouPlacement.position(avatarContainer2.getMeasuredWidth(),newTop,getHeaderOnlyExtraHeight(),
                    avatarContainer,nameTextView,onlineTextView,ratingView,onlineTextView.getTextWidth(),
                    openAnimationInProgress ? 0f : TelegyouPlacement.weight(diff,
                            TelegyouPlacement.photoProgress(telegyouPull,currentExpandAnimatorValue),mediaHeaderAnimationProgress));
        }
'''
anchor='''        updateExtraViews(newTop);
        if (diff >= 1f) {'''
patch(profile,anchor,applyPlacement+anchor)
anchor='''        fixAvatarImageInCenter();
        avatarContainer.requestLayout();

        if (giftsView != null) {'''
patch(profile,anchor,anchor.replace('        if (giftsView',applyPlacement+'        if (giftsView'))
anchor='nameTextView.setText(myProfile || userId == getUserConfig().getClientUserId() ? newString : org.telegram.messenger.TelegyouStreak.profileName(userId, newString, nameTextView));'
patch(profile,anchor,'''if ((telegyouPlacement!=null && telegyouPlacement.draft!=null) || TelegyouPlacement.layout(userId) != null) {
                    nameTextView.setText(Emoji.replaceEmoji(UserObject.getUserName(user),nameTextView.getPaint().getFontMetricsInt(),false));
                } else {
                    '''+anchor+'''
                }''')
anchor='userId = arguments.getLong("user_id", 0);'
patch(profile,anchor,anchor+'\n        editTelegyouOnReturn=arguments.getBoolean("telegyou_edit",false);')
# Route the complete gesture to the editor before Telegram's photo/scroll handlers.
anchor = """public boolean dispatchTouchEvent(MotionEvent ev) {
                if (pinchToZoomHelper.isInOverlayMode()) {"""
patch(profile,anchor,anchor.replace("                if (pinch", """                if (telegyouEditor!=null && telegyouEditor.isAttachedToWindow()) {
                    return telegyouEditor.dispatchTouchEvent(ev);
                }
                if (pinch"""))
anchor='super.onBecomeFullyVisible();'
patch(profile,anchor,anchor+'''
        if (editTelegyouOnReturn && telegyouPlacement!=null && telegyouEditor==null &&
                userId==getUserConfig().getClientUserId()) {
            editTelegyouOnReturn=false;
            layoutManager.scrollToPositionWithOffset(0,getHeaderExtraHeight()-listView.getPaddingTop());
            telegyouEditor=new TelegyouProfileEditor(this,telegyouPlacement);
            ((FrameLayout)fragmentView).addView(telegyouEditor,new FrameLayout.LayoutParams(-1,-1));
            telegyouEditor.load();
        }''')
anchor='public boolean canBeginSlide() {'
patch(profile,anchor,anchor+'\n        if (telegyouEditor!=null) return false;')
anchor='public boolean onBackPressed(boolean invoked) {'
patch(profile,anchor,anchor+'\n        if (telegyouEditor!=null) { if (invoked) telegyouEditor.confirm(false); return false; }')
anchor='super.onFragmentDestroy();'
patch(profile,anchor,anchor+'''
        TelegyouNick.profiles.remove(this);
        if (telegyouEditor!=null) {
            telegyouEditor.disposed=true;
            telegyouEditor=null;
        }''')
PY
