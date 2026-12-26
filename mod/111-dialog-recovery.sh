#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
def edit(file, changes):
    p = Path("TMessagesProj/src/main/java/org/telegram") / file
    s = p.read_text()
    if "// telegyou:dialog-recovery" in s: return
    for old,new in changes:
        if s.count(old) != 1:
            raise ValueError((file,old,s.count(old)))
        s = s.replace(old,new)
    p.write_text(s)

edit("messenger/MessagesController.java", [
("    private boolean resetingDialogs;", """    private volatile boolean resetingDialogs;
    // telegyou:dialog-recovery
    private volatile int resetGeneration;
    private int resetFailures;
    private final android.util.SparseIntArray pageFailures = new android.util.SparseIntArray();

    // Both requests complete on the Telegram stage queue. Discard the other
    // half on failure and never submit a partial list to storage.
    private void failDialogReset(int generation, long owner, boolean retryable) {
        if (generation != resetGeneration) return;
        resetDialogsPinned = null;
        resetDialogsAll = null;
        final int failed = ++resetGeneration;
        gettingDifference = false;
        getConnectionsManager().setIsUpdating(false);
        AndroidUtilities.runOnUIThread(() -> {
            if (resetGeneration != failed) return;
            resetingDialogs = false;
            getNotificationCenter().postNotificationName(NotificationCenter.dialogsNeedReload);
            if (!retryable || resetFailures >= 2) return;
            int delay = resetFailures++ == 0 ? 3000 : 12000;
            AndroidUtilities.runOnUIThread(() -> {
                if (resetGeneration == failed && !resetingDialogs && !gettingDifference
                        && owner != 0 && getUserConfig().getClientUserId() == owner) {
                    Utilities.stageQueue.postRunnable(() -> {
                        if (resetGeneration == failed && getUserConfig().getClientUserId() == owner) getDifference();
                    });
                }
            }, delay);
        });
    }"""),
("        loadingDialogs.clear();", """        loadingDialogs.clear();
        pageFailures.clear();
        resetGeneration++;
        resetFailures = 0;"""),
("            resetingDialogs = true;", """            resetingDialogs = true;
            final int generation = ++resetGeneration;
            final long owner = getUserConfig().getClientUserId();"""),
("                if (response != null) {\n                    resetDialogsPinned = (TLRPC.TL_messages_peerDialogs) response;", """                if (generation != resetGeneration) return;
                if (error != null || !(response instanceof TLRPC.TL_messages_peerDialogs)) {
                    failDialogReset(generation, owner, error == null || error.code < 0 || error.code >= 500);
                } else {
                    resetDialogsPinned = (TLRPC.TL_messages_peerDialogs) response;"""),
("                if (error == null) {\n                    resetDialogsAll = (TLRPC.messages_Dialogs) response;", """                if (generation != resetGeneration) return;
                if (error != null || !(response instanceof TLRPC.messages_Dialogs)) {
                    failDialogReset(generation, owner, error == null || error.code < 0 || error.code >= 500);
                } else {
                    resetDialogsAll = (TLRPC.messages_Dialogs) response;"""),
("                resetingDialogs = false;\n                applyDialogsNotificationsSettings", """                resetingDialogs = false;
                resetFailures = 0;
                pageFailures.clear();
                applyDialogsNotificationsSettings"""),
("            getConnectionsManager().sendRequest(req, (response, error) -> {\n                if (error == null) {\n                    TLRPC.messages_Dialogs dialogsRes = (TLRPC.messages_Dialogs) response;", """            final long pageOwner = getUserConfig().getClientUserId();
            final int pageGeneration = resetGeneration;
            getConnectionsManager().sendRequest(req, (response, error) -> {
                if (pageOwner != getUserConfig().getClientUserId()) return;
                if (error != null || !(response instanceof TLRPC.messages_Dialogs)) {
                    AndroidUtilities.runOnUIThread(() -> {
                        if (pageOwner != getUserConfig().getClientUserId()) return;
                        loadingDialogs.put(folderId, false);
                        int failures = pageFailures.get(folderId) + 1;
                        pageFailures.put(folderId, failures);
                        if (failures > 2 || (error != null && error.code >= 0 && error.code < 500)) return;
                        AndroidUtilities.runOnUIThread(() -> {
                            if (pageGeneration == resetGeneration && pageOwner != 0
                                    && getUserConfig().getClientUserId() == pageOwner
                                    && pageFailures.get(folderId) == failures && !loadingDialogs.get(folderId)
                                    && !serverDialogsEndReached.get(folderId)) {
                                loadDialogs(folderId, offset, count, false, onEmptyCallback);
                            }
                        }, failures == 1 ? 3000 : 12000);
                    });
                } else {
                    AndroidUtilities.runOnUIThread(() -> pageFailures.delete(folderId));
                    TLRPC.messages_Dialogs dialogsRes = (TLRPC.messages_Dialogs) response;""")
])

edit("ui/DialogsActivity.java", [
("    private boolean dialogsListFrozen;", """    private boolean dialogsListFrozen;
    private boolean reloadAfterUnfreeze; // telegyou:dialog-recovery"""),
("        if (id == NotificationCenter.dialogsNeedReload) {\n            if (viewPages == null || dialogsListFrozen) {", """        if (id == NotificationCenter.dialogsNeedReload) {
            if (dialogsListFrozen) reloadAfterUnfreeze = true;
            if (viewPages == null || dialogsListFrozen) {"""),
("        if (!frozen && notify) {", """        if (!frozen && reloadAfterUnfreeze) {
            reloadAfterUnfreeze = false;
            viewPages[0].listView.post(() -> {
                if (viewPages == null) return;
                if (dialogsListFrozen) {
                    reloadAfterUnfreeze = true;
                    return;
                }
                for (ViewPage page : viewPages) reloadViewPageDialogs(page, true);
                if (filterTabsView != null) filterTabsView.checkTabsCounter();
                updateUnreadOnlyBanner(true);
            });
        }
        if (!frozen && notify) {""")
])
PY
