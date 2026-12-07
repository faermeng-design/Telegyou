# Telegyou: простая разметка для плагинов (совместимо с SDK exteraGram, exteraSquad, GPL-3.0).
import re


class ParsedMessage:
    def __init__(self, text, entities):
        self.text = text
        self.entities = entities


def parse_markdown(text):
    """Markdown -> чистый текст + TLRPC.MessageEntity (через extera_utils.text_formatting)."""
    try:
        from extera_utils.text_formatting import parse_text
        r = parse_text(str(text), "Markdown")
        return ParsedMessage(r["message"], r["entities"])
    except Exception:
        clean = re.sub(r"(\*\*|__|~~|`)", "", str(text))
        return ParsedMessage(clean, [])
