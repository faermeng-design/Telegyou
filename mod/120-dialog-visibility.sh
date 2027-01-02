#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
root=Path('TMessagesProj/src/main/java/org/telegram')
def patch(file,old,new):
 p=root/(file+'.java');s=p.read_text()
 if 'TLGen_help_PromoData_promoData res = ' in s:
  old=old.replace('TLRPC.TL_help_promoData', 'TLGen_help_PromoData_promoData')
  new=new.replace('TLRPC.TL_help_promoData', 'TLGen_help_PromoData_promoData')
 if new in s:return
 if s.count(old)!=1:raise ValueError((file,old[:80],s.count(old)))
 p.write_text(s.replace(old,new))
# A cached dialog remains useful while the next page is unavailable. Do not
# hide it based on the date of an unrelated, newer page.
patch('messenger/MessagesController', '''                        if (maxDate < dialogsLoadedTillDate) {
                            continue;
                        }''','''                        // telegyou:keep-cached-dialogs
                        // Pagination controls loading, not visibility of known dialogs.''')
# sortDialogs deliberately skips background work upstream. Rebuild the folder
# lists on returning to them, even if no new update happens to arrive.
patch('ui/DialogsActivity','''    public void onResume() {
        super.onResume();''','''    public void onResume() {
        super.onResume();
        getMessagesController().sortDialogs(null); // telegyou:resume-dialogs
        getMessagesController().recoverTelegyouDialogPages();''')
patch('messenger/MessagesController','''    public void loadDialogs(final int folderId, int offset, int count, boolean fromCache) {''','''    private long telegyouLastPageRecovery;

    // Main thread only. Retry exhausted transient page loads after a real
    // reconnection or foreground event, with a shared cooldown per account.
    public void recoverTelegyouDialogPages() {
        long now = android.os.SystemClock.elapsedRealtime();
        if (ApplicationLoader.mainInterfacePaused || resetingDialogs ||
                !getUserConfig().isClientActivated() ||
                getConnectionsManager().getConnectionState() != ConnectionsManager.ConnectionStateConnected ||
                (telegyouLastPageRecovery != 0 && now - telegyouLastPageRecovery < 30000)) return;
        boolean recovered = false;
        for (int folder = 0; folder <= 1; folder++) {
            if (pageFailures.get(folder) == 0 || loadingDialogs.get(folder) || serverDialogsEndReached.get(folder)) continue;
            pageFailures.delete(folder);
            loadDialogs(folder, 0, 100, false);
            recovered = true;
        }
        if (recovered) telegyouLastPageRecovery = now;
    }

    public void loadDialogs(final int folderId, int offset, int count, boolean fromCache) {''')
patch('tgnet/ConnectionsManager', '''            org.telegram.messenger.TelegyouNetworkRecovery.transportChanged(state);''','''            org.telegram.messenger.TelegyouNetworkRecovery.transportChanged(state);
            if (state == ConnectionStateConnected) {
                AccountInstance.getInstance(currentAccount).getMessagesController().recoverTelegyouDialogPages();
            }''')
patch('messenger/MessagesController','''                loadingDialogs.put(folderId, false);
                int failures = pageFailures.get(folderId) + 1;''','''                loadingDialogs.put(folderId, false);
                getNotificationCenter().postNotificationName(NotificationCenter.dialogsNeedReload);
                // Permanent RPC errors do not become automatic retry candidates.
                if (!retryable) { pageFailures.delete(folderId); return; }
                int failures = pageFailures.get(folderId) + 1;''')
# Drop persisted proxy promotion metadata at startup. This neither leaves a
# channel nor changes user/server pins. Normal chat membership rules then
# discard only cached, unjoined promo peers.
patch('messenger/MessagesController','''        proxyDialogAddress = mainPreferences.getString("proxyDialogAddress", null);''','''        proxyDialogAddress = mainPreferences.getString("proxyDialogAddress", null);
        if (promoDialogType == PROMO_TYPE_PROXY && promoDialogId != 0) {
            promoDialogId = 0;
            proxyDialogAddress = null;
            mainPreferences.edit().remove("proxy_dialog").remove("proxyDialogAddress").apply();
        } // telegyou:no-proxy-sponsor''')
# Preserve non-proxy announcements and server suggestions. Reject the sponsor
# before issuing getPeerDialogs or writing its messages to the local database.
patch('messenger/MessagesController','''                TLRPC.TL_help_promoData res = (TLRPC.TL_help_promoData) response;

                long did;''','''                TLRPC.TL_help_promoData res = (TLRPC.TL_help_promoData) response;
                if (res.proxy) {
                    nextPromoInfoCheckTime = Math.max(res.expires, getConnectionsManager().getCurrentTime() + 3600);
                    checkingPromoInfoRequestId = 0;
                    checkingPromoInfo = false;
                    final boolean clearProxy = promoDialogType == PROMO_TYPE_PROXY;
                    if (clearProxy) {
                        promoDialogId = 0;
                        proxyDialogAddress = null;
                        getGlobalMainSettings().edit().remove("proxy_dialog").remove("proxyDialogAddress")
                                .putInt("nextPromoInfoCheckTime", nextPromoInfoCheckTime).apply();
                    }
                    AndroidUtilities.runOnUIThread(() -> {
                        applyServerSuggestions(res.pending_suggestions, res.dismissed_suggestions, res.custom_pending_suggestion);
                        if (clearProxy) removePromoDialog();
                    });
                    return;
                }

                long did;''')
PY
