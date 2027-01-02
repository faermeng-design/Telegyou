#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
root = Path('TMessagesProj/src/main/java/org/telegram')
generated_tl = (root / 'utils/roundvideo/RoundVideoShapes.java').exists()
def patch(file, edits):
    path = root / (file + '.java')
    s = path.read_text()
    for old,new in edits:
        if generated_tl and file == 'tgnet/ConnectionsManager':
            old = old.replace('sendRequestInternal(TLObject object,', 'sendRequestInternal(TLMethod<?> object,')
            new = new.replace('sendRequestInternal(TLObject originalRequest,', 'sendRequestInternal(TLMethod<?> originalRequest,')
            new = new.replace('final TLObject object = withoutLogin', 'final TLMethod<?> object = withoutLogin')
            new = new.replace('originalRequest, TLObject.class)', 'originalRequest, TLMethod.class)')
        if generated_tl and file == 'messenger/MessagesController':
            for before, after in (('TLRPC.Updates', 'TLGen_Updates'), ('TLRPC.Update', 'TLGen_Update')):
                old, new = old.replace(before, after), new.replace(before, after)
        if new in s: continue
        if s.count(old)!=1: raise RuntimeError(f'{file}: unmatched hook {old}')
        s = s.replace(old,new)
    path.write_text(s)
patch('messenger/NotificationCenter', [
    ('    private static int totalEvents = 1;', '''    private static int totalEvents = 1;
    public static final int pluginsUpdated = totalEvents++;
    public static final int pluginIsNotResponding = totalEvents++;''')])
patch('tgnet/ConnectionsManager', [
    ('private void sendRequestInternal(TLObject object,','private void sendRequestInternal(TLObject originalRequest,'),
    ('        if (org.telegram.messenger.GhostMode.shouldBlock(object)) {',
     '''        final String pluginRequestName = originalRequest.getClass().getSimpleName();
        final boolean withoutLogin = (flags & RequestFlagWithoutLogin) != 0;
        final TLObject object = withoutLogin ? originalRequest : org.telegram.messenger.TelegyouPlugins.event("pre_request", pluginRequestName, currentAccount, originalRequest, TLObject.class);
        if (object == null) {
            Utilities.stageQueue.postRunnable(() -> {
                TLRPC.TL_error cancelled = new TLRPC.TL_error();
                cancelled.code = -1;
                cancelled.text = "PLUGIN_REQUEST_CANCELLED";
                if (onComplete != null) onComplete.run(null, cancelled);
                else if (onCompleteTimestamp != null) onCompleteTimestamp.run(null, cancelled, 0);
            });
            return;
        }
        if (org.telegram.messenger.GhostMode.shouldBlock(object)) {'''),
    ('final TLObject finalResponse = resp;','''Object[] pluginResult = withoutLogin ? new Object[]{resp, error} : org.telegram.messenger.TelegyouPlugins.response(pluginRequestName, currentAccount, resp, error);
                    final TLObject finalResponse = (TLObject) pluginResult[0];'''),
    ('final TLRPC.TL_error finalError = error;', 'final TLRPC.TL_error finalError = (TLRPC.TL_error) pluginResult[1];')])
patch('messenger/MessagesController',[
    ('public void processUpdates(final TLRPC.Updates updates, boolean fromQueue) {','''public void processUpdates(final TLRPC.Updates incoming, boolean fromQueue) {
        if (incoming == null) return;
        final TLRPC.Updates updates = TelegyouPlugins.event("on_updates", incoming.getClass().getSimpleName(), currentAccount, incoming, TLRPC.Updates.class);
        if (updates == null) return;'''),
    ('TLRPC.Update baseUpdate = updates.get(c);','''TLRPC.Update incomingUpdate = updates.get(c);
            if (incomingUpdate == null) continue;
            TLRPC.Update baseUpdate = TelegyouPlugins.event("on_update", incomingUpdate.getClass().getSimpleName(), currentAccount, incomingUpdate, TLRPC.Update.class);
            if (baseUpdate == null) continue;''')])
PY

python3 - <<'PY'
from pathlib import Path
for fragment, button, kind in [('ChatActivity','headerItem','CHAT'), ('ProfileActivity','otherItem','PROFILE')]:
    path = Path('TMessagesProj/src/main/java/org/telegram/ui', fragment + '.java')
    s = path.read_text()
    if 'TelegyouPlugins.populateActions' in s: continue
    start = s.index(button + '.setSubMenuDelegate(new ActionBarMenuItem.ActionBarSubMenuItemDelegate() {')
    pos = s.index('public void onShowSubMenu() {', start)
    end = s.index('\n',pos)
    s = s[:s.rindex('@Override',start,pos)] + '''private final java.util.ArrayList<android.view.View> pluginRows = new java.util.ArrayList<>();
                @Override
                ''' + s[pos:end] + f'''
                    org.telegram.messenger.TelegyouPlugins.populateActions({fragment}.this, {button}, "{kind}_ACTION_MENU", {fragment}.this.getDialogId(), pluginRows);''' + s[end:]
    path.write_text(s)
path = Path('TMessagesProj/src/main/java/org/telegram/ui/DialogsActivity.java')
s = path.read_text()
anchor = '        final boolean isCurrentThemeDark;'
if 'TelegyouPlugins.populateMain' not in s:
    assert s.count(anchor)==1
    path.write_text(s.replace(anchor,'        org.telegram.messenger.TelegyouPlugins.populateMain(this, io);\n'+anchor))
PY
