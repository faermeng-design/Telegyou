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
change('ChatActivity',anchor,r'''        // A deleted message ID cannot be resolved on the server. Send a standard blockquote.
        if (show && messageObjectToReply != null && messageObjectToReply.messageOwner != null
                && messageObjectToReply.getDialogId() == dialog_id && !DialogObject.isEncryptedDialog(dialog_id)
                && !messageObjectToReply.messageOwner.noforwards && !getMessagesController().isPeerNoForwards(dialog_id)
                && !messageObjectToReply.isSecretMedia() && !messageObjectToReply.isHiddenSensitive()
                && org.telegram.messenger.GhostMode.isDeleted(messageObjectToReply.getChannelId(), messageObjectToReply.getId())
                && chatActivityEnterView.getEditField() != null && messageObjectToEdit == null && editingMessageObject == null
                && webPage == null && messageObjectsToForward == null && suggestionParams == null) {
            CharSequence source = quote == null ? messageObjectToReply.messageOwner.message : quote.getText();
            if (TextUtils.isEmpty(source) && messageObjectToReply.isPhoto()) source = "Фото";
            if (TextUtils.isEmpty(source)) source = messageObjectToReply.messageText;
            android.text.Editable draft = chatActivityEnterView.getEditField().getText();
            if (!TextUtils.isEmpty(source) && draft != null) {
                String excerpt = source.toString().trim();
                if (excerpt.codePointCount(0,excerpt.length()) > 500)
                    excerpt = excerpt.substring(0,excerpt.offsetByCodePoints(0,500)) + "…";
                if (!excerpt.isEmpty()) {
                    if (replyingMessageObject != null && replyingMessageObject != threadMessageObject) hideFieldPanel(false);
                    String prefix = excerpt + "\n";
                    if (!draft.toString().startsWith(prefix)) draft.insert(0,prefix);
                    if (draft.toString().startsWith(prefix) &&
                            draft.getSpans(0,excerpt.length(),org.telegram.ui.Components.QuoteSpan.class).length == 0) {
                        org.telegram.ui.Components.QuoteSpan.putQuoteToEditable(draft,0,excerpt.length(),false);
                    }
                    chatActivityEnterView.getEditField().setSelection(draft.length());
                    chatActivityEnterView.openKeyboard();
                    return;
                }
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
anchor='''                                if (photoExist || !currentMessageObject.loadingCancelled && DownloadController.getInstance(currentAccount).canDownloadMedia(currentMessageObject) || FileLoader.getInstance(currentAccount).isLoadingFile(fileName)) {'''
change('Cells/ChatMessageCell',anchor,'''                                java.io.File archivedPhoto = org.telegram.messenger.TelegyouDeletedArchive.photoFor(messageObject);
                                if (archivedPhoto != null) {
                                    messageObject.mediaExists = true;
                                    photoNotSet = false;
                                    DownloadController.getInstance(currentAccount).removeLoadingFileObserver(this);
                                    photoImage.setImage(archivedPhoto.getAbsolutePath(), currentPhotoFilter, currentPhotoObjectThumbStripped, "jpg", archivedPhoto.length());
                                } else ''' + anchor.strip())
anchor='''                if (!TextUtils.isEmpty(messageObject.messageOwner.attachPath)) {
                    f1 = new File(messageObject.messageOwner.attachPath);'''
change('PhotoViewer',anchor,'''                java.io.File archivedPhoto = org.telegram.messenger.TelegyouDeletedArchive.photoFor(messageObject);
                if (archivedPhoto != null) {
                    f1 = archivedPhoto;
                } else if (!TextUtils.isEmpty(messageObject.messageOwner.attachPath)) {
                    f1 = new File(messageObject.messageOwner.attachPath);''')
anchor='''                } else if (messageObject.isVideo()) {
                    if (messageObject.photoThumbs != null && !messageObject.photoThumbs.isEmpty()) {'''
change('PhotoViewer',anchor,'''                }
                java.io.File savedPhoto = org.telegram.messenger.TelegyouDeletedArchive.photoFor(messageObject);
                if (savedPhoto != null) {
                    imageReceiver.setImage(savedPhoto.getAbsolutePath(), null, null, "jpg", savedPhoto.length());
                    imageReceiver.setMark(null);
                    return;
                }
                if (messageObject.isVideo()) {
                    if (messageObject.photoThumbs != null && !messageObject.photoThumbs.isEmpty()) {''')
PYCODE
