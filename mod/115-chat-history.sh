#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
import sys
sys.path.insert(0, 'mod')
from _ascii import to_ascii

def once(src, old, new):
    if src.count(old) != 1:
        raise RuntimeError('chat history anchor: ' + old[:80])
    return src.replace(old, new)

root = Path('TMessagesProj/src/main/java/org/telegram')
network = root/'tgnet/ConnectionsManager.java'
source = network.read_text()
anchor = '            getInstance(currentAccount).connectionState = state;'
if 'TelegyouNetworkRecovery.transportChanged' not in source:
    network.write_text(once(source, anchor, anchor + '\n            org.telegram.messenger.TelegyouNetworkRecovery.transportChanged(state);'))
mc = root/'messenger/MessagesController.java'
chat = root/'ui/ChatActivity.java'
s = mc.read_text()
c = chat.read_text()
if 'telegyouHistoryIndex' in c and 'telegyou:history' in s:
    sys.exit()
method_prefix = 'TLMethod_messages_' if 'TLMethod_messages_getPeerDialogs req' in s else 'TLRPC.TL_messages_'
start = s.index(method_prefix+'getPeerDialogs req',s.index('final boolean skipPeerDialog ='))
end = s.index('getConnectionsManager().bindRequestToGuid(reqId, classGuid);',start)
block = s[start:end]
# An empty peer list is valid for a new/cleared conversation. Continue without
# another peer lookup so getHistory still completes the original load index.
block = once(block, '                    getConnectionsManager().sendRequest(req,', '                    int peerRequest = getConnectionsManager().sendRequest(req,')
block = once(block, '                    });\n                    return;', '''                    });
                    getConnectionsManager().bindRequestToGuid(peerRequest, classGuid);
                    return;''')
anchor = next(line for line in block.splitlines() if 'loadMessagesInternal(' in line and 'dialog.top_message' in line)
block = once(block, anchor, anchor + '''
                            } else { // telegyou:history
                                loadMessagesInternal(dialogId, mergeDialogId, loadInfo, count, max_id, offset_date,
                                        false, minDate, classGuid, load_type, 0, mode, threadMessageId, loadIndex,
                                        first_unread, unread_count, last_date, queryFromServer, mentionsCount,
                                        false, processMessages, isTopic, null, 0L);''')
fail = 'NotificationCenter.loadingMessagesFailed, classGuid, req, error)'
assert block.count(fail) == 2
s = s[:start] + block.replace(fail,fail[:-1]+', loadIndex)') + s[end:]

# Replies and monoforum requests also need a load index.
a=s.index(method_prefix+'getSavedHistory req',s.index('private void loadMessagesInternal('))
b=s.index(method_prefix+'getScheduledHistory req',a)
assert s[a:b].count(fail)==2
s=s[:a]+s[a:b].replace(fail,fail[:-1]+', loadIndex)')+s[b:]

# On a stalled peer lookup, retry history directly with the original unread mode.
anchor='    private void loadMessagesInternal(long dialogId,'
s=once(s,anchor,'''    public void retryTelegyouHistory(long dialogId, long mergeId, boolean info, int count,
                                      int guid, int index, boolean topic, long thread, int readId, int anchor) {
        loadMessagesInternal(dialogId,mergeId,info,count,anchor,0,false,0,guid,
                anchor == 0 ? LOAD_FROM_UNREAD : LOAD_AROUND_MESSAGE,
                0,0,thread,index,thread == 0 ? 0 : readId,0,0,false,0,topic,true,topic,null,0L);
    }

'''+anchor)
anchor = '    public void firstLoadMessages() {'
c = once(c,anchor,to_ascii('''    private int telegyouHistoryIndex = -1, telegyouHistoryAttempts;
    private long telegyouHistoryDialog, telegyouHistoryThread;
    private int telegyouHistoryAnchor;
    private boolean telegyouHistoryOffline, telegyouHistoryPaused, telegyouHistoryPrompt;
    private final Runnable telegyouHistoryTimeout = this::telegyouExpired;

    private void telegyouArmHistory() {
        AndroidUtilities.cancelRunOnUIThread(telegyouHistoryTimeout);
        AndroidUtilities.runOnUIThread(telegyouHistoryTimeout, 15000);
    }

    private void telegyouExpired() {
        if (telegyouWaitingHistory()) telegyouHistoryFailed(telegyouHistoryIndex,null);
    }

    private final Runnable telegyouHistoryRetry = this::telegyouRetryHistory;

    private boolean telegyouWaitingHistory() {
        return telegyouHistoryIndex >= 0 && dialog_id == telegyouHistoryDialog &&
                firstLoading && messages.isEmpty() && waitingForLoad.contains(telegyouHistoryIndex)
                && chatMode == MODE_DEFAULT && threadMessageId == telegyouHistoryThread && currentEncryptedChat == null;
    }

    private void telegyouStopHistory() {
        AndroidUtilities.cancelRunOnUIThread(telegyouHistoryRetry);
        AndroidUtilities.cancelRunOnUIThread(telegyouHistoryTimeout);
        telegyouHistoryPaused = telegyouHistoryPrompt = false;
        telegyouHistoryIndex = -1;
        telegyouHistoryOffline = false;
        telegyouHistoryAttempts = 0;
    }

    private void telegyouRetryHistory() {
        if (!telegyouWaitingHistory()) return;
        if (isPaused) { telegyouHistoryPaused=true; return; }
        telegyouHistoryPaused=false;
        int state = getConnectionsManager().getConnectionState();
        telegyouHistoryOffline = state != ConnectionsManager.ConnectionStateConnected
                && state != ConnectionsManager.ConnectionStateUpdating;
        if (telegyouHistoryOffline) return;
        AndroidUtilities.cancelRunOnUIThread(telegyouHistoryRetry);
        waitingForLoad.remove(Integer.valueOf(telegyouHistoryIndex));
        telegyouHistoryIndex = lastLoadIndex++;
        waitingForLoad.add(telegyouHistoryIndex);
        telegyouArmHistory();
        getMessagesController().retryTelegyouHistory(dialog_id,mergeDialogId,loadInfo,
                initialMessagesSize,classGuid,telegyouHistoryIndex,isTopic,telegyouHistoryThread,replyMaxReadId,telegyouHistoryAnchor);
    }

    private void telegyouHistoryFailed(int index, TLRPC.TL_error error) {
        if (index != telegyouHistoryIndex || !telegyouWaitingHistory()) return;
        AndroidUtilities.cancelRunOnUIThread(telegyouHistoryTimeout);
        boolean temporary = error==null || error.code < 0 || error.code >= 500 || error.code == 408;
        if (!temporary) { telegyouStopHistory(); return; }
        AndroidUtilities.cancelRunOnUIThread(telegyouHistoryRetry);
        if (telegyouHistoryAttempts < 2) {
            AndroidUtilities.runOnUIThread(telegyouHistoryRetry, ++telegyouHistoryAttempts == 1 ? 1500 : 4500);
        } else if (isPaused) {
            telegyouHistoryPaused=telegyouHistoryPrompt=true;
        } else if (getParentActivity() != null && !isPaused) {
            AlertDialog.Builder retry = new AlertDialog.Builder(getParentActivity(), themeDelegate);
            retry.setMessage(org.telegram.messenger.TelegyouLang.t("Не удалось загрузить историю чата. Проверь подключение и попробуй снова."));
            retry.setPositiveButton(getString(R.string.Retry), (d, i) -> {
                if (index != telegyouHistoryIndex) return;
                telegyouHistoryAttempts = 0;
                telegyouRetryHistory();
            });
            retry.setNegativeButton(getString(R.string.Cancel), (d, i) -> {
                if (index == telegyouHistoryIndex && telegyouWaitingHistory()) finishFragment();
            });
            showDialog(retry.create());
        }
    }

''')+anchor)
anchor='        firstMessagesLoaded = true;\n        final Runnable load = () -> {'
c=once(c,anchor,anchor+'''
            telegyouStopHistory();
            if (chatMode == MODE_DEFAULT && !historyPreloaded && startLoadFromDate == 0 &&
                    migrated_to == 0 && (isTopic || (threadMessageId == 0 && !isThreadChat())) && currentEncryptedChat == null) {
                telegyouHistoryThread = threadMessageId;
                telegyouHistoryAnchor = startLoadFromMessageId;
                telegyouHistoryIndex = lastLoadIndex;
                telegyouHistoryDialog = dialog_id;
                telegyouArmHistory();
            }''')
anchor='    public void onFragmentDestroy() {'
c=once(c,anchor,anchor+'\n        telegyouStopHistory();')
anchor='            waitingForLoad.remove(index);'
c=once(c,anchor,anchor+'\n            if (queryLoadIndex == telegyouHistoryIndex) telegyouStopHistory();')
anchor='                if ("FROZEN_METHOD_INVALID".equals(e.text)) {'
pos=c.index(anchor,c.index('} else if (id == NotificationCenter.loadingMessagesFailed)'))
c=c[:pos]+'''                if (args.length > 3 && args[3] instanceof Integer && !"FROZEN_METHOD_INVALID".equals(e.text)) {
                    telegyouHistoryFailed((Integer) args[3], e);
                }
'''+c[pos:]
anchor='        } else if (id == NotificationCenter.didUpdateConnectionState) {\n            int state = ConnectionsManager.getInstance(account).getConnectionState();'
c=once(c,anchor,anchor+'''
            if (account == currentAccount && telegyouHistoryOffline &&
                    (state == ConnectionsManager.ConnectionStateConnected || state == ConnectionsManager.ConnectionStateUpdating)) {
                telegyouRetryHistory();
            }''')
anchor='        activityResumeTime = System.currentTimeMillis();'
c=once(c,anchor,anchor+'''
        if ((telegyouHistoryPaused || telegyouHistoryOffline) && telegyouWaitingHistory()) {
            AndroidUtilities.cancelRunOnUIThread(telegyouHistoryRetry);
            if (telegyouHistoryPrompt) {
                telegyouHistoryPaused=telegyouHistoryPrompt=false;
                telegyouExpired();
            } else {
                AndroidUtilities.runOnUIThread(telegyouHistoryRetry, 250);
            }
        }''')
mc.write_text(s)
chat.write_text(c)
PY
