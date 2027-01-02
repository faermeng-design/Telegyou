#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
root=Path('TMessagesProj/src/main/java/org/telegram/ui')
def edit(name,old,new):
 p=root/(name+'.java');s=p.read_text()
 if new in s:return
 if s.count(old)!=1:raise ValueError((name,old[:80],s.count(old)))
 p.write_text(s.replace(old,new))
avatar='Components/ChatAvatarContainer'
edit(avatar,'final int availableWidth = width - dp((avatarImageView.getVisibility() == VISIBLE ? 54 : 0) + 16);',
'''final int availableWidth = Math.max(0,width - dp((avatarImageView.getVisibility() == VISIBLE ? 54 : 0) + 16));
        if(glassMode && parentFragment!=null){
            setClipChildren(true);
            setClipToPadding(true);
            titleTextView.setRightDrawableOutside(false);
        }''')
edit(avatar,'if (lastWidth != -1 && lastWidth != width && lastWidth > width) {',
            'if (!glassMode && lastWidth != -1 && lastWidth != width && lastWidth > width) {')
# Final radius is applied after every native/custom title layout.
edit(avatar,'        avatarImageView.layout(1 + leftPadding, 1 + viewTop, 1 + leftPadding + avatarImageView.getMeasuredWidth(), 1 + viewTop + avatarImageView.getMeasuredHeight());',
'''        avatarImageView.layout(1 + leftPadding, 1 + viewTop, 1 + leftPadding + avatarImageView.getMeasuredWidth(), 1 + viewTop + avatarImageView.getMeasuredHeight());
        if(glassMode && parentFragment!=null)avatarImageView.setRoundRadius(Math.max(1,avatarImageView.getMeasuredWidth()/2));''')
bar='ActionBar/ActionBar'
if 'boolean telegyouHeader;' in (root/(bar+'.java')).read_text():
 edit(bar,'            measureChildWithMargins(child, widthMeasureSpec, 0, MeasureSpec.makeMeasureSpec(getMeasuredHeight(), MeasureSpec.EXACTLY), 0);',
'''            if(telegyouHeader && !isSearchFieldVisible && child instanceof org.telegram.ui.Components.ChatAvatarContainer){
                int rightInset=menu!=null && menu.getVisibility()!=GONE ? menu.getMeasuredWidth()+dp(8) : dp(8);
                int headerWidth=Math.max(0,width-dp(64)-rightInset);
                child.measure(MeasureSpec.makeMeasureSpec(headerWidth,MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(getMeasuredHeight(),MeasureSpec.EXACTLY));
            }else measureChildWithMargins(child, widthMeasureSpec, 0, MeasureSpec.makeMeasureSpec(getMeasuredHeight(), MeasureSpec.EXACTLY), 0);''')
 edit(bar,'            child.layout(childLeft, childTop, childLeft + width, childTop + height);',
'''            if(telegyouHeader && !isSearchFieldVisible && child instanceof org.telegram.ui.Components.ChatAvatarContainer)childLeft=dp(64);
            child.layout(childLeft, childTop, childLeft + width, childTop + height);''')
edit('ChatActivity','        avatarContainer.setClipChildren(false);','        avatarContainer.setClipChildren(true);')
PY
