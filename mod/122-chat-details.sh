#!/bin/bash
set -eu
python3 - <<'PYCODE'
from pathlib import Path
import sys
sys.path.insert(0,'mod')
from _ascii import to_ascii
def change(name,old,new):
    path=Path('TMessagesProj/src/main/java/org/telegram/ui',name+'.java')
    src=path.read_text()
    new=to_ascii(new)
    if new in src:return
    if src.count(old)!=1:raise ValueError((name,old,src.count(old)))
    path.write_text(src.replace(old,new))

anchor='        chatActivityEnterView.setSuggestionButtonVisible(!show && ChatObject.isMonoForum(currentChat), animated);'
change('ChatActivity',anchor,r'''        // The server cannot resolve a deleted reply target. Keep a visible, editable quote in the draft.
        if (show && messageObjectToReply != null && messageObjectToReply.messageOwner != null
                && messageObjectToReply.getDialogId() == dialog_id && !DialogObject.isEncryptedDialog(dialog_id)
                && !messageObjectToReply.messageOwner.noforwards && !getMessagesController().isPeerNoForwards(dialog_id)
                && org.telegram.messenger.GhostMode.isDeleted(messageObjectToReply.getChannelId(), messageObjectToReply.getId())
                && chatActivityEnterView.getEditField() != null && messageObjectToEdit == null && webPage == null) {
            CharSequence source = quote == null ? messageObjectToReply.messageOwner.message : quote.getText();
            if (!TextUtils.isEmpty(source)) {
                String excerpt = source.toString().replace('\n',' ').trim();
                if (excerpt.codePointCount(0,excerpt.length()) > 180) excerpt = excerpt.substring(0,excerpt.offsetByCodePoints(0,180)) + "…";
                String prefix = "«" + excerpt + "»\n";
                android.text.Editable draft = chatActivityEnterView.getEditField().getText();
                if (draft != null && !draft.toString().startsWith(prefix)) {
                    draft.insert(0, prefix);
                    chatActivityEnterView.getEditField().setSelection(draft.length());
                }
                chatActivityEnterView.openKeyboard();
                return;
            }
        }

'''+anchor)
change('Cells/ChatMessageCell','    public void drawInternal(Canvas canvas) {\n','''    public void drawInternal(Canvas canvas) {
        float opacity = telegyouShownDeleted ? org.telegram.messenger.TelegyouStyle.dim() : 1f;
        if (opacity >= 1f) {
            drawMessageContents(canvas);
            return;
        }
        int layer = canvas.saveLayerAlpha(0, 0, getWidth(), getHeight(), Math.round(255 * opacity));
        try { drawMessageContents(canvas); } finally { canvas.restoreToCount(layer); }
    }

    private void drawMessageContents(Canvas canvas) {
''')
anchor='    void measureTime(MessageObject messageObject) {'
change('Cells/ChatMessageCell',anchor,anchor+'''
        radialProgress.pluginTile = messageObject != null && messageObject.type == MessageObject.TYPE_FILE
                && org.telegram.messenger.TelegyouPluginOpen.isPlugin(FileLoader.getDocumentFileName(messageObject.getDocument()));''')
change('Components/RadialProgress2','public class RadialProgress2 {','public class RadialProgress2 {\n    public boolean pluginTile;')
circle='canvas.drawCircle(centerX, centerY, circleRadius, circlePaint);'
change('Components/RadialProgress2',circle,'''if (pluginTile) {
                            float corner = circleRadius * .55f;
                            canvas.drawRoundRect(centerX-circleRadius,centerY-circleRadius,centerX+circleRadius,centerY+circleRadius,corner,corner,circlePaint);
                        } else '''+circle)
PYCODE
