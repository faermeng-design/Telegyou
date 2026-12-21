# Telegyou: часть совместимого слоя для плагинов exteraGram
# (система плагинов - функция exteraGram, exteraSquad, GPL-3.0-or-later).
import traceback

_LOG = []


def log(*args):
    msg = " ".join(str(a) for a in args)
    _LOG.append(msg)
    del _LOG[:-300]
    try:
        from android.util import Log
        Log.i("TelegyouPlugins", msg)
    except Exception:
        print(msg)


def run_on_ui_thread(func, delay=0):
    try:
        from org.telegram.messenger import AndroidUtilities
        from java.lang import Runnable
        from java import dynamic_proxy

        class _R(dynamic_proxy(Runnable)):
            def run(self):
                try:
                    func()
                except Exception:
                    log(traceback.format_exc())

        AndroidUtilities.runOnUIThread(_R(), int(delay))
    except Exception:
        log(traceback.format_exc())


def get_logs():
    return "\n".join(_LOG)


def R(fn):
    from java.lang import Runnable
    from java import dynamic_proxy
    if not callable(fn):
        raise TypeError("fn must be callable")

    class Callback(dynamic_proxy(Runnable)):
        def run(self):
            fn()

    return Callback()


def copy_to_clipboard(text):
    from org.telegram.messenger import AndroidUtilities
    return AndroidUtilities.addToClipboard(str(text))


def OnClickListener(callback):
    from android.view import View
    from java import dynamic_proxy

    class Click(dynamic_proxy(View.OnClickListener)):
        def onClick(self, view):
            try:
                callback(view)
            except Exception:
                log(traceback.format_exc())

    return Click()
