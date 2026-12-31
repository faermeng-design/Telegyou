#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
import sys
sys.path.insert(0,'mod')
from _ascii import install
root=Path('TMessagesProj/src/main/java/org/telegram')
install('TelegyouSharePrivacy.java',str(root/'ui')+'/')
def edit(file,old,new):
 p=root/(file+'.java')
 s=p.read_text()
 if new in s:return
 assert s.count(old)==1,(file,old,s.count(old))
 p.write_text(s.replace(old,new))

launch='ui/LaunchActivity'
edit(launch,'() -> SharedConfig.passcodeHash.length() > 0 && !SharedConfig.allowScreenCapture','() -> TelegyouSharePrivacy.protectedWindow() || (SharedConfig.passcodeHash.length() > 0 && !SharedConfig.allowScreenCapture)')
edit(launch,'            SharedConfig.isWaitingForPasscodeEnter = false;', '''            SharedConfig.isWaitingForPasscodeEnter = false;
            AndroidUtilities.runOnUIThread(() -> TelegyouConnectPanel.resume(this));''')
edit(launch,'                        service.createCaptureDevice(true);','''                        TelegyouSharePrivacy.begin(service);
                        service.createCaptureDevice(true);''')
edit(launch,'                        FileLog.e(failure);\n                        VideoCapturerDevice.mediaProjectionPermissionResultData = null;', '''                        TelegyouSharePrivacy.end(service);
                        FileLog.e(failure);
                        VideoCapturerDevice.mediaProjectionPermissionResultData = null;''')
service='messenger/voip/VoIPService'
for signature in ['public void stopScreenCapture() {','public void onDestroy() {']:
 edit(service,signature,signature+'\n        org.telegram.ui.TelegyouSharePrivacy.end(this);')
edit(service,'public void setVideoState(boolean screencast, int state) {','''public void setVideoState(boolean screencast, int state) {
        if (state == Instance.VIDEO_STATE_INACTIVE && (screencast || (groupCall == null && isPrivateScreencast))) {
            org.telegram.ui.TelegyouSharePrivacy.end(this);
        }''')
edit('ui/GroupCallActivity','        menuItemsContainer.addView(screenShareItem,','''        menuItemsContainer.addView(TelegyouSharePrivacy.button(context,true), LayoutHelper.createLinear(44,44));
        menuItemsContainer.addView(screenShareItem,''')
# Keep the existing 8dp text inset on both sides. Only change the lower corner.
d='ui/ActionBar/MessageDrawable'
edit(d,'    public static final int TYPE_TEXT = 0;', '''    private static boolean tails() {
        return org.telegram.messenger.TelegyouExpressive.messageTails();
    }
    public static final int TYPE_TEXT = 0;''')
for name in ['currentBackgroundDrawableRadius[idx2][idx]','currentShadowDrawableRadius[idx]']:
 for op in ['!=','=']:
  edit(d,f'{name} {op} newRad',f'{name} {op} (tails() ? newRad : -2 - newRad)')
edit(d,'        public boolean invalidatePath(Rect bounds, boolean drawFullBottom, boolean drawFullTop) {','''        private boolean lastTails;
        public boolean invalidatePath(Rect bounds, boolean drawFullBottom, boolean drawFullTop) {
            if (lastTails != tails()) {
                lastTails = tails();
                lastRect.setEmpty();
            }''')
for side,sign,angle,sweep in [('right','-',0,90),('left','+',180,-90)]:
 edge=f'bounds.{side} {sign} dp(8)'
 old=f'path.moveTo(bounds.{side} {sign} dp(2.6f), bounds.bottom - padding);'
 edit(d,old,f'path.moveTo(tails() ? bounds.{side} {sign} dp(2.6f) : {edge} {sign} (isBottomNear ? nearRad : radToUse), bounds.bottom - padding);')
 old=f'                    path.lineTo({edge}, bounds.bottom - padding - smallRad - dp(3));'
 anchor='            } else {\n                if (drawFullBubble || currentType == TYPE_PREVIEW || customPaint || drawFullBottom) {\n'+old
 x1,x2=(edge+' - 2 * corner',edge) if side=='right' else (edge,edge+' + 2 * corner')
 edit(d,anchor,f'''            }} else if (!tails() && (drawFullBubble || currentType == TYPE_PREVIEW || customPaint || drawFullBottom)) {{
                int corner = isBottomNear || botButtonsBottom ? nearRad : rad;
                path.lineTo({edge}, bounds.bottom - padding - corner);
                rect.set({x1}, bounds.bottom - padding - 2 * corner, {x2}, bounds.bottom - padding);
                path.arcTo(rect, {angle}, {sweep}, false);
'''+anchor)
PY
