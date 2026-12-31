# Telegyou: доступ к клиенту Telegram для плагинов (совместимо с SDK exteraGram, exteraSquad, GPL-3.0).
import android_utils
from android_utils import run_on_ui_thread


def _cls(name):
    from java import jclass
    return jclass(name)


from contextlib import contextmanager
from contextvars import ContextVar, copy_context

_hook_account = ContextVar("telegyou_account", default=None)


def get_selected_account():
    return _cls("org.telegram.messenger.UserConfig").selectedAccount


def get_hook_account():
    return _hook_account.get()


@contextmanager
def account_scope(account):
    token = _hook_account.set(account)
    try:
        yield
    finally:
        _hook_account.reset(token)


def resolve_account(account=None):
    if account is None:
        account = get_hook_account()
    return int(get_selected_account() if account is None else account)


def get_account_instance(account=None):
    return _cls("org.telegram.messenger.AccountInstance").getInstance(resolve_account(account))


def _getter(method):
    def get(account=None):
        return getattr(get_account_instance(account), method)()
    return get


class AccountClient:
    def __init__(self, account):
        self.account = int(account)

    def get_account_instance(self):
        return get_account_instance(self.account)

    def send_document(self, peer, file_path, caption="", **kwargs):
        return send_document(peer, file_path, caption, account=self.account, **kwargs)

    def send_text(self, peer, text, **kwargs):
        return send_text(peer, text, account=self.account, **kwargs)

    def send_message(self, params, parse_mode=None):
        return send_message(params, parse_mode, account=self.account)

    def send_request(self, request, fn=None):
        return send_request(request, fn, account=self.account)

    def edit_message(self, message_object, text, **kwargs):
        return edit_message(message_object, text, account=self.account, **kwargs)


def _bind(getter):
    return lambda self: getter(self.account)


for _name in ("messages_controller", "contacts_controller", "media_data_controller",
              "connections_manager", "location_controller", "notifications_controller",
              "user_config", "send_messages_helper", "messages_storage", "file_loader",
              "notification_center", "secret_chat_helper", "download_controller", "notifications_settings"):
    _func = _getter("get" + "".join(part.title() for part in _name.split("_")))
    globals()["get_" + _name] = _func
    setattr(AccountClient, "get_" + _name, _bind(_func))


def get_last_fragment():
    act = _cls("org.telegram.ui.LaunchActivity").instance
    if act is None:
        return None
    try:
        return act.getActionBarLayout().getLastFragment()
    except Exception:
        return None


def run_on_queue(func, queue_name="pluginsQueue", delay=0):
    import threading
    t = threading.Timer(delay / 1000.0 if delay else 0, copy_context().run, args=(func,))
    t.daemon = True
    t.start()


def _entities_list(ents):
    from java import jclass
    AL = jclass("java.util.ArrayList")
    out = AL()
    for e in ents or []:
        if e is not None:
            out.add(e)
    return out


def send_text(peer_id=None, text="", replyToMsg=None, replyToTopMsg=None, parse_mode=None, **kwargs):
    """Отправить текст. parse_mode: None, 'HTML' или 'Markdown' (как в SDK exteraGram)."""
    account = kwargs.pop("account", None)
    params = {"peer": peer_id, "message": text, "replyToMsg": replyToMsg,
              "replyToTopMsg": replyToTopMsg, "parse_mode": parse_mode}
    params.update(kwargs)
    return send_message(params, account=account)


def send_message(params, parse_mode=None, *, account=None):
    account = resolve_account(account)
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
    android_utils.run_on_ui_thread(lambda: get_send_messages_helper(account).sendMessage(params))


def edit_message(message_object, text, parse_mode=None, **kwargs):
    """Изменить своё сообщение (MessageObject)."""
    entities = kwargs.get("entities")
    if parse_mode and not entities:
        from extera_utils.text_formatting import parse_text
        parsed = parse_text(text, parse_mode)
        text, entities = parsed["message"], parsed["entities"]
    TLRPC = "org.telegram.tgnet.TLRPC$"
    req = _cls(TLRPC + "TL_messages_editMessage")()
    account = resolve_account(kwargs.get("account"))
    req.peer = get_messages_controller(account).getInputPeer(message_object.getDialogId())
    req.id = message_object.getId()
    req.message = str(text)
    req.flags |= 2048
    if entities:
        req.entities = _entities_list(entities)
        req.flags |= 8
    return send_request(req, kwargs.get("callback"), account=account)


def send_request(request, callback=None, *, account=None, fn=None):
    account = resolve_account(account)
    callback = callback if callback is not None else fn
    from java import dynamic_proxy
    RD = _cls("org.telegram.tgnet.RequestDelegate")

    class D(dynamic_proxy(RD)):
        def run(self, response, error):
            if callback:
                try:
                    with account_scope(account):
                        callback(response, error)
                except Exception as e:
                    android_utils.log("send_request callback: %s" % e)

    return get_connections_manager(account).sendRequest(request, D())


class RequestCallback:
    def __init__(self, fn):
        self.fn = fn

    def __call__(self, response, error):
        return self.fn(response, error)


def get_client(account=None):
    return AccountClient(resolve_account(account))


def get_media_controller():
    return _cls("org.telegram.messenger.MediaController").getInstance()

def send_document(peer, file_path, caption="", *, account=None, parse_mode=None, **kwargs):
    """Use Telegram's standard local document upload and reply handling."""
    import os
    path = os.path.abspath(os.fspath(file_path))
    if not os.path.isfile(path):
        raise FileNotFoundError(path)
    account = resolve_account(account)
    helper = _cls("org.telegram.messenger.SendMessagesHelper")
    dialog = int(peer)

    def prepare():
        helper.prepareSendingDocument(
            get_account_instance(account), path, path, None, caption, kwargs.get("mime_type"),
            dialog, kwargs.get("replyToMsg"), kwargs.get("replyToTopMsg"), None, None, None,
            bool(kwargs.get("notify", True)), int(kwargs.get("scheduleDate", 0)), None, None, False)

    run_on_ui_thread(prepare)
