# Telegyou: разбор HTML и Markdown в текст + TLRPC.MessageEntity.
# Совместимо с extera_utils.text_formatting из SDK плагинов exteraGram (exteraSquad, GPL-3.0).
import re
from enum import Enum
from html.parser import HTMLParser


class TLEntityType(Enum):
    CODE = "code"
    PRE = "pre"
    STRIKETHROUGH = "strikethrough"
    TEXT_LINK = "text_link"
    BOLD = "bold"
    ITALIC = "italic"
    UNDERLINE = "underline"
    SPOILER = "spoiler"
    CUSTOM_EMOJI = "custom_emoji"
    BLOCKQUOTE = "blockquote"


class RawEntity(object):
    def __init__(self, type, offset, length, url=None, language=None, document_id=None, collapsed=False):
        self.type = type
        self.offset = offset
        self.length = length
        self.url = url
        self.language = language
        self.document_id = document_id
        self.collapsed = collapsed

    def to_tlrpc_object(self):
        return _to_tl(self)


def _u16(s):
    """Длина строки в UTF-16 (так считает Telegram)."""
    return len(s.encode("utf-16-le")) // 2


_TL = {
    TLEntityType.CODE: "TL_messageEntityCode",
    TLEntityType.PRE: "TL_messageEntityPre",
    TLEntityType.STRIKETHROUGH: "TL_messageEntityStrike",
    TLEntityType.TEXT_LINK: "TL_messageEntityTextUrl",
    TLEntityType.BOLD: "TL_messageEntityBold",
    TLEntityType.ITALIC: "TL_messageEntityItalic",
    TLEntityType.UNDERLINE: "TL_messageEntityUnderline",
    TLEntityType.SPOILER: "TL_messageEntitySpoiler",
    TLEntityType.CUSTOM_EMOJI: "TL_messageEntityCustomEmoji",
    TLEntityType.BLOCKQUOTE: "TL_messageEntityBlockquote",
}


def _to_tl(e):
    try:
        from java import jclass
        o = jclass("org.telegram.tgnet.TLRPC$" + _TL[e.type])()
    except Exception:
        return None
    o.offset = int(e.offset)
    o.length = int(e.length)
    try:
        if e.type == TLEntityType.TEXT_LINK:
            o.url = str(e.url or "")
        elif e.type == TLEntityType.PRE:
            o.language = str(e.language or "")
        elif e.type == TLEntityType.CUSTOM_EMOJI:
            o.document_id = int(e.document_id or 0)
        elif e.type == TLEntityType.BLOCKQUOTE:
            o.collapsed = bool(e.collapsed)
    except Exception:
        pass
    return o


_TAGS = {
    "b": TLEntityType.BOLD, "strong": TLEntityType.BOLD,
    "i": TLEntityType.ITALIC, "em": TLEntityType.ITALIC,
    "u": TLEntityType.UNDERLINE, "ins": TLEntityType.UNDERLINE,
    "s": TLEntityType.STRIKETHROUGH, "del": TLEntityType.STRIKETHROUGH, "strike": TLEntityType.STRIKETHROUGH,
    "a": TLEntityType.TEXT_LINK, "code": TLEntityType.CODE, "pre": TLEntityType.PRE,
    "spoiler": TLEntityType.SPOILER, "tg-spoiler": TLEntityType.SPOILER,
    "blockquote": TLEntityType.BLOCKQUOTE, "emoji": TLEntityType.CUSTOM_EMOJI, "tg-emoji": TLEntityType.CUSTOM_EMOJI,
}


class _Html(HTMLParser):
    def __init__(self):
        HTMLParser.__init__(self, convert_charrefs=True)
        self.out = []
        self.pos = 0
        self.stack = []
        self.entities = []

    def handle_starttag(self, tag, attrs):
        a = dict(attrs)
        if tag == "br":
            self.handle_data("\n")
            return
        if tag == "span" and a.get("class") == "tg-spoiler":
            tag = "spoiler"
        t = _TAGS.get(tag)
        if t is None:
            return
        if t == TLEntityType.CODE and self.stack and self.stack[-1][0] == TLEntityType.PRE:
            lang = (a.get("class") or "").replace("language-", "")
            if lang and not self.stack[-1][2].get("language"):
                self.stack[-1][2]["language"] = lang
            self.stack.append((None, self.pos, {}))
            return
        self.stack.append((t, self.pos, a))

    def handle_endtag(self, tag):
        if tag == "span":
            tag = "spoiler"
        t = _TAGS.get(tag)
        if t is None:
            return
        for i in range(len(self.stack) - 1, -1, -1):
            st, start, a = self.stack[i]
            if st == t or (st is None and t == TLEntityType.CODE):
                del self.stack[i]
                if st is None:
                    return
                length = self.pos - start
                if length > 0:
                    self.entities.append(RawEntity(
                        t, start, length, url=a.get("href"), language=a.get("language"),
                        document_id=a.get("id") or a.get("emoji-id"),
                        collapsed=("expandable" in a or "collapsed" in a)))
                return

    def handle_data(self, data):
        self.out.append(data)
        self.pos += _u16(data)


def _parse_html(text):
    p = _Html()
    p.feed(text)
    p.close()
    return "".join(p.out), p.entities


_MD = [
    (re.compile(r"```(\w+)?\n?([\s\S]+?)```"), TLEntityType.PRE),
    (re.compile(r"`([^`\n]+)`"), TLEntityType.CODE),
    (re.compile(r"!\[([^\]]+)\]\(tg://emoji\?id=(\d+)\)"), TLEntityType.CUSTOM_EMOJI),
    (re.compile(r"\[([^\]]+)\]\(([^)\s]+)\)"), TLEntityType.TEXT_LINK),
    (re.compile(r"\|\|([\s\S]+?)\|\|"), TLEntityType.SPOILER),
    (re.compile(r"\*\*([\s\S]+?)\*\*"), TLEntityType.BOLD),
    (re.compile(r"__([\s\S]+?)__"), TLEntityType.UNDERLINE),
    (re.compile(r"(?<![\w*])\*([^*\n]+?)\*(?![\w*])"), TLEntityType.BOLD),
    (re.compile(r"(?<![\w_])_([^_\n]+?)_(?![\w_])"), TLEntityType.ITALIC),
    (re.compile(r"~~?([^~\n]+?)~~?"), TLEntityType.STRIKETHROUGH),
]


def _parse_md(text):
    """Markdown -> HTML по правилам SDK, затем общий разбор HTML."""
    import html as _h
    code_blocks = []

    def keep(m, t):
        code_blocks.append((t, m))
        return "\x00%d\x00" % (len(code_blocks) - 1)

    s = _MD[0][0].sub(lambda m: keep(m, TLEntityType.PRE), text)
    s = _MD[1][0].sub(lambda m: keep(m, TLEntityType.CODE), s)
    s = _h.escape(s, quote=False)
    s = _MD[2][0].sub(lambda m: '<emoji id="%s">%s</emoji>' % (m.group(2), m.group(1)), s)
    s = _MD[3][0].sub(lambda m: '<a href="%s">%s</a>' % (m.group(2).replace('"', "%22"), m.group(1)), s)
    s = _MD[4][0].sub(r"<spoiler>\1</spoiler>", s)
    s = _MD[5][0].sub(r"<b>\1</b>", s)
    s = _MD[6][0].sub(r"<u>\1</u>", s)
    s = _MD[7][0].sub(r"<b>\1</b>", s)
    s = _MD[8][0].sub(r"<i>\1</i>", s)
    s = _MD[9][0].sub(r"<s>\1</s>", s)
    lines, quote, expandable = [], [], False
    for line in s.split("\n"):
        m = re.match(r"^(\*\*)?&gt; ?(.*)$", line)
        if m:
            if m.group(1):
                expandable = True
            quote.append(m.group(2))
            continue
        if quote:
            lines.append("<blockquote%s>%s</blockquote>" % (" expandable" if expandable else "", "\n".join(quote)))
            quote, expandable = [], False
        lines.append(line)
    if quote:
        lines.append("<blockquote%s>%s</blockquote>" % (" expandable" if expandable else "", "\n".join(quote)))
    s = "\n".join(lines).replace("</blockquote>\n", "</blockquote>\n")

    def back(m):
        t, mm = code_blocks[int(m.group(1))]
        if t == TLEntityType.PRE:
            lang = mm.group(1) or ""
            return '<pre language="%s">%s</pre>' % (lang, _h.escape(mm.group(2), quote=False))
        return "<code>%s</code>" % _h.escape(mm.group(1), quote=False)

    s = re.sub(r"\x00(\d+)\x00", back, s)
    return _parse_html(s)


def parse_text(text, parse_mode="HTML", is_caption=False):
    text = "" if text is None else str(text)
    mode = (parse_mode or "").lower()
    if mode in ("html",):
        clean, raw = _parse_html(text)
    elif mode in ("markdown", "md", "markdownv2"):
        clean, raw = _parse_md(text)
    else:
        clean, raw = text, []
    ents = [e for e in (r.to_tlrpc_object() for r in raw) if e is not None]
    return {("caption" if is_caption else "message"): clean, "entities": ents}
