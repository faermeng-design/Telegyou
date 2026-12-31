"""Route SDK loggers to the existing Telegyou log viewer."""
import logging
import reprlib
from enum import IntEnum

import android_utils


class LogLevel(IntEnum):
    DEBUG = logging.DEBUG
    INFO = logging.INFO
    WARNING = logging.WARNING
    ERROR = logging.ERROR
    CRITICAL = logging.CRITICAL


class _LogHandler(logging.Handler):
    def emit(self, record):
        android_utils.log(self.format(record))


class Logger(logging.Logger):
    def __init__(self, name):
        super().__init__(name, logging.DEBUG)
        handler = _LogHandler()
        handler.setFormatter(logging.Formatter("[%(name)s] %(levelname)s %(message)s"))
        self.addHandler(handler)
        self.propagate = False


def get_logger(name=None):
    return Logger(name or "plugins")


def dump(obj, depth=2, max_items=20):
    formatter = reprlib.Repr()
    formatter.maxlevel = depth
    formatter.maxlist = formatter.maxdict = formatter.maxset = formatter.maxtuple = max_items
    return formatter.repr(obj)
