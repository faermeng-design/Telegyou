#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
import sys
sys.path.insert(0, 'mod')
from _ascii import install
root = Path('TMessagesProj/src/main/java/org/telegram')
if not (root / 'utils/roundvideo/RoundVideoShapes.java').exists():
    raise SystemExit('Local pins require the Telegram 13.5 dialog implementation')
install('TelegyouLocalPins.java', str(root / 'messenger') + '/')
def patch(file, old, new):
    path = root / (file + '.java')
    source = path.read_text()
    if new in source:
        return
    if source.count(old) != 1:
        raise ValueError((file, old[:80], source.count(old)))
    path.write_text(source.replace(old, new, 1))
# Keep server-pinned chats first so Telegram's pin reordering never contains local pins.
path = root / 'messenger/MessagesController.java'
source = path.read_text()
start = source.index('    private Comparator<TLGen_Dialog> dialogComparator = ')
end = source.index('\n    };', start)
block = source[start:end]
old = '''        MediaDataController mediaDataController = getMediaDataController();
        long date1 = DialogObject.getLastMessageOrDraftDate(dialog1, mediaDataController.getDraft(dialog1.id, 0));'''
new = '''        long localPin1 = TelegyouLocalPins.order(currentAccount, dialog1.id);
        long localPin2 = TelegyouLocalPins.order(currentAccount, dialog2.id);
        if (localPin1 != localPin2) return Long.compare(localPin2, localPin1);
        MediaDataController mediaDataController = getMediaDataController();
        long date1 = DialogObject.getLastMessageOrDraftDate(dialog1, mediaDataController.getDraft(dialog1.id, 0));'''
if new not in block:
    if block.count(old) != 1: raise ValueError('dialog comparator changed')
    path.write_text(source[:start] + block.replace(old, new, 1) + source[end:])
patch('ui/DialogsActivity', '        return dialog.pinned;\n    }\n\n    private void performSelectedDialogsAction', '''        return dialog.pinned || (folderId == 0 && org.telegram.messenger.TelegyouLocalPins.contains(currentAccount, dialog.id));
    }

    private void performSelectedDialogsAction''')
patch('ui/DialogsActivity', '            if (newPinnedSecretCount + pinnedSecretCount > maxPinnedCount || newPinnedCount + pinnedCount - alreadyAdded > maxPinnedCount) {', '            if ((filter != null || folderId != 0) && (newPinnedSecretCount + pinnedSecretCount > maxPinnedCount || newPinnedCount + pinnedCount - alreadyAdded > maxPinnedCount)) {')
patch('ui/DialogsActivity', '''        } else {
            updated = getMessagesController().pinDialog(selectedDialog, pin, null, -1);
        }


        if (updated) {''', '''        } else if (folderId == 0 && !pin && org.telegram.messenger.TelegyouLocalPins.contains(currentAccount, selectedDialog)) {
            org.telegram.messenger.TelegyouLocalPins.set(currentAccount, selectedDialog, pin);
            TLGen_Dialog selected = getMessagesController().dialogs_dict.get(selectedDialog);
            if (!pin && selected != null && selected.pinned) {
                getMessagesController().pinDialog(selectedDialog, false, null, -1);
            }
            getMessagesController().sortDialogs(null);
            getNotificationCenter().postNotificationName(NotificationCenter.dialogsNeedReload);
            updated = true;
        } else if (folderId == 0 && pin) {
            boolean secret = DialogObject.isEncryptedDialog(selectedDialog);
            int serverPinned = 0;
            for (TLGen_Dialog existing : getMessagesController().getDialogs(folderId)) {
                if (!(existing instanceof TLGen_Dialog_dialogFolder) && existing.pinned &&
                        DialogObject.isEncryptedDialog(existing.id) == secret) serverPinned++;
            }
            int limit = getUserConfig().isPremium() ? getMessagesController().config.dialogFiltersPinnedLimitPremium.get()
                    : getMessagesController().config.dialogFiltersPinnedLimitDefault.get();
            if (serverPinned < limit) {
                updated = getMessagesController().pinDialog(selectedDialog, true, null, -1);
            } else {
                org.telegram.messenger.TelegyouLocalPins.set(currentAccount, selectedDialog, true);
                getMessagesController().sortDialogs(null);
                getNotificationCenter().postNotificationName(NotificationCenter.dialogsNeedReload);
                updated = true;
            }
        } else {
            updated = getMessagesController().pinDialog(selectedDialog, pin, null, -1);
        }


        if (updated) {''')
patch('ui/Cells/DialogCell', '                            drawPin = currentDialogFolderId == 0 && dialog.pinned;', '                            drawPin = currentDialogFolderId == 0 && (dialog.pinned || org.telegram.messenger.TelegyouLocalPins.contains(currentAccount, dialog.id));')
patch('ui/Adapters/DialogsAdapter', '                    pinned = dialog.pinned;', '''                    pinned = dialog.pinned || (dialogsType == DialogsActivity.DIALOGS_TYPE_DEFAULT && dialog.folder_id == 0 &&
                            org.telegram.messenger.TelegyouLocalPins.contains(currentAccount, dialog.id));''')
patch('ui/DialogsActivity', '''            int fromIndex = source.getAdapterPosition();
            int toIndex = target.getAdapterPosition();''', '''            if (folderId == 0 && viewPages[0].dialogsType == DialogsActivity.DIALOGS_TYPE_DEFAULT && source.itemView instanceof DialogCell) {
                long sourceId = ((DialogCell) source.itemView).getDialogId();
                TLGen_Dialog sourceDialog = getMessagesController().dialogs_dict.get(sourceId);
                boolean localSource = sourceDialog != null && !sourceDialog.pinned && org.telegram.messenger.TelegyouLocalPins.contains(currentAccount, sourceId);
                boolean localTarget = !dialog.pinned && org.telegram.messenger.TelegyouLocalPins.contains(currentAccount, dialogId);
                if (localSource != localTarget) return false;
            }
            int fromIndex = source.getAdapterPosition();
            int toIndex = target.getAdapterPosition();''')
patch('ui/Adapters/DialogsAdapter', '''        } else {
            int oldNum = fromDialog.pinnedNum;
            fromDialog.pinnedNum = toDialog.pinnedNum;
            toDialog.pinnedNum = oldNum;
        }
        Collections.swap(dialogs, fromIndex, toIndex);''', '''        } else if (!fromDialog.pinned && !toDialog.pinned &&
                org.telegram.messenger.TelegyouLocalPins.contains(currentAccount, fromDialog.id) &&
                org.telegram.messenger.TelegyouLocalPins.contains(currentAccount, toDialog.id)) {
            org.telegram.messenger.TelegyouLocalPins.swap(currentAccount, fromDialog.id, toDialog.id);
        } else {
            int oldNum = fromDialog.pinnedNum;
            fromDialog.pinnedNum = toDialog.pinnedNum;
            toDialog.pinnedNum = oldNum;
        }
        Collections.swap(dialogs, fromIndex, toIndex);''')
PY
