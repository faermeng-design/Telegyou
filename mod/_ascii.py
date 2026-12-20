# Общие функции для скриптов Telegyou (to_ascii, установка Java-файлов).
import re

_SURROGATE = re.compile(r"\\U([0-9a-fA-F]{8})")
_LATIN1_JAVA = {n: "\\u%04x" % n for n in range(128, 256)}

def _java_surrogate(match):
    codepoint = int(match.group(1), 16)
    if codepoint > 0x10FFFF or codepoint < 0x10000:
        return match.group(0)
    codepoint -= 0x10000
    return "\\u%04x\\u%04x" % (0xD800 + (codepoint >> 10), 0xDC00 + (codepoint & 0x3FF))

def to_ascii(s):
    # Python emits \\xNN for Latin-1, which Java does not accept.
    encoded = s.translate(_LATIN1_JAVA).encode("ascii", "backslashreplace").decode("ascii")
    return _SURROGATE.sub(_java_surrogate, encoded)

def install(name, dst_dir):
    s = open("mod/java/" + name, encoding="utf-8").read()
    open(dst_dir + name, "w", encoding="ascii").write(to_ascii(s))
    print("  записан", dst_dir + name)
