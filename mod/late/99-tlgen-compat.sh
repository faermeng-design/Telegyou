#!/bin/bash
set -eu
# Only the Telegram 13.5 source uses generated TL classes.
[ -f TMessagesProj/src/main/java/org/telegram/utils/roundvideo/RoundVideoShapes.java ] || exit 0
python3 - <<'PY'
from pathlib import Path
import re
root = Path('TMessagesProj/src/main/java')
types = {
    'User': 'TLGen_User', 'UserFull': 'TLGen_UserFull',
    'Chat': 'TLGen_Chat', 'ChatFull': 'TLGen_ChatFull',
    'Dialog': 'TLGen_Dialog', 'InputPeer': 'TLGen_InputPeer',
    'SendMessageAction': 'TLGen_SendMessageAction',
    'TL_user': 'TLGen_User_user', 'TL_peerUser': 'TLGen_Peer_peerUser',
    'TL_contacts_resolvedPeer': 'TLGen_contacts_ResolvedPeer',
    'TL_langPackLanguage': 'TLGen_LangPackLanguage',
    'TL_outboxReadDate': 'TLGen_OutboxReadDate',
    'TL_webViewResultUrl': 'TLGen_WebViewResult',
    'TL_messages_translateResult': 'TLGen_messages_TranslatedText',
    'TL_messages_affectedMessages': 'TLGen_messages_AffectedMessages',
    'TL_channels_deleteMessages': 'TLMethod_channels_deleteMessages',
    'TL_messages_deleteMessages': 'TLMethod_messages_deleteMessages',
    'TL_contacts_resolveUsername': 'TLMethod_contacts_resolveUsername',
    'TL_messages_translateText': 'TLMethod_messages_translateText',
    'TL_messages_requestMainWebView': 'TLMethod_messages_requestMainWebView',
    'TL_messages_getOutboxReadDate': 'TLMethod_messages_getOutboxReadDate',
    'TL_langpack_getLanguage': 'TLMethod_langpack_getLanguage',
}
for action in ('Typing', 'RecordRound', 'RecordAudio'):
    types['TL_sendMessage' + action + 'Action'] = 'TLGen_SendMessageAction_sendMessage' + action + 'Action'
pattern = re.compile(r'(?<![\w.])(?:org\.telegram\.tgnet\.)?TLRPC\.(' + '|'.join(map(re.escape, sorted(types, key=len, reverse=True))) + r')\b')
for path in root.rglob('*.java'):
    content = path.read_text(encoding='utf-8')
    updated = pattern.sub(lambda m: 'org.telegram.tlgen.' + types[m.group(1)], content)
    updated = re.sub(r'(?<![\w.])(?:org\.telegram\.tgnet\.tl\.)?TL_stars\.SavedStarGift\b', 'org.telegram.tlgen.TLGen_SavedStarGift', updated)
    if updated != content:
        path.write_text(updated, encoding='utf-8')
PY
