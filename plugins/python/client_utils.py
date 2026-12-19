# Telegyou: доступ к клиенту Telegram для плагинов (совместимо с SDK exteraGram, exteraSquad, GPL-3.0).
import threading
import traceback

import android_utils


def _cls(name):
    from java import jclass
    return jclass(name)


def get_current_account():
    return _cls("org.telegram.messenger.UserConfig").selectedAccount


def get_account_instance(account=None):
    if account is None:
        account = get_current_account()
    return _cls("org.telegram.messenger.AccountInstance").getInstance(int(account))


def get_messages_controller(account=None):
    return get_account_instance(account).getMessagesController()


def get_contacts_controller(account=None):
    return get_account_instance(account).getContactsController()


def get_media_data_controller(account=None):
    return get_account_instance(account).getMediaDataController()


def get_connections_manager(account=None):
    return get_account_instance(account).getConnectionsManager()


def get_user_config(account=None):
    return get_account_instance(account).getUserConfig()


def get_send_messages_helper(account=None):
    return get_account_instance(account).getSendMessagesHelper()


def get_messages_storage(account=None):
    return get_account_instance(account).getMessagesStorage()


def get_file_loader(account=None):
    return get_account_instance(account).getFileLoader()


def get_notification_center(account=None):
    return get_account_instance(account).getNotificationCenter()


def get_notifications_controller(account=None):
    return get_account_instance(account).getNotificationsController()


def get_download_controller(account=None):
    return get_account_instance(account).getDownloadController()


def get_location_controller(account=None):
    return get_account_instance(account).getLocationController()


def get_last_fragment():
    return _cls("org.telegram.ui.LaunchActivity").getSafeLastFragment()


_QUEUES = {}
_queue_lock = threading.Lock()


def run_on_queue(func, queue_name="pluginsQueue", delay=0):
    """Run `func` on a named Telegram DispatchQueue (delay in milliseconds)."""
    from java import jclass, dynamic_proxy
    from java.lang import Runnable

    name = str(queue_name or "pluginsQueue")
    with _queue_lock:
        q = _QUEUES.get(name)
        if q is None:
            q = jclass("org.telegram.messenger.DispatchQueue")(name)
            _QUEUES[name] = q

    def _safe():
        try:
            func()
        except BaseException:
            android_utils.log(traceback.format_exc())

    class _R(dynamic_proxy(Runnable)):
        def run(self):
            _safe()

    ms = int(delay or 0)
    if ms > 0:
        q.postRunnable(_R(), ms)
    else:
        q.postRunnable(_R())


def _entities_list(ents):
    from java import jclass
    AL = jclass("java.util.ArrayList")
    out = AL()
    for e in ents or []:
        if e is not None:
            out.add(e)
    return out


def send_text(peer_id, text, replyToMsg=None, replyToTopMsg=None, parse_mode=None, **kwargs):
    """Отправить текст. parse_mode: None, 'HTML' или 'Markdown' (как в SDK exteraGram)."""
    params = {"peer": peer_id, "message": text, "replyToMsg": replyToMsg,
              "replyToTopMsg": replyToTopMsg, "parse_mode": parse_mode}
    params.update(kwargs)
    send_message(params)


def send_message(params, parse_mode=None):
    if isinstance(params, dict):
        SMH = _cls("org.telegram.messenger.SendMessagesHelper")
        text = params.get("message", params.get("caption", ""))
        text = "" if text is None else str(text)
        entities = params.get("entities")
        mode = params.get("parse_mode", parse_mode)
        if mode and not entities:
            from extera_utils.text_formatting import parse_text
            parsed = parse_text(text, mode)
            text, entities = parsed["message"], parsed["entities"]
        p = SMH.SendMessageParams.of(text, int(params.get("peer")))
        if entities:
            p.entities = _entities_list(entities)
        for k in ("replyToMsg", "replyToTopMsg"):
            if params.get(k) is not None:
                setattr(p, k, params.get(k))
        if params.get("notify") is not None:
            p.notify = bool(params.get("notify"))
        if params.get("scheduleDate"):
            p.scheduleDate = int(params.get("scheduleDate"))
        params = p
    helper = get_send_messages_helper()
    android_utils.run_on_ui_thread(lambda: helper.sendMessage(params))


def edit_message(message_object, text, parse_mode=None, **kwargs):
    """Изменить своё сообщение (MessageObject)."""
    entities = kwargs.get("entities")
    if parse_mode and not entities:
        from extera_utils.text_formatting import parse_text
        parsed = parse_text(text, parse_mode)
        text, entities = parsed["message"], parsed["entities"]
    TLRPC = "org.telegram.tgnet.TLRPC$"
    req = _cls(TLRPC + "TL_messages_editMessage")()
    req.peer = get_messages_controller().getInputPeer(message_object.getDialogId())
    req.id = message_object.getId()
    req.message = str(text)
    req.flags |= 2048
    if entities:
        req.entities = _entities_list(entities)
        req.flags |= 8
    return send_request(req, kwargs.get("callback"))


def send_request(request, callback=None):
    from java import dynamic_proxy
    RD = _cls("org.telegram.tgnet.RequestDelegate")

    class D(dynamic_proxy(RD)):
        def run(self, response, error):
            if callback:
                try:
                    callback(response, error)
                except Exception as e:
                    android_utils.log("send_request callback: %s" % e)

    return get_connections_manager().sendRequest(request, D())


class RequestCallback:
    def __init__(self, fn):
        self.fn = fn

    def __call__(self, response, error):
        return self.fn(response, error)
