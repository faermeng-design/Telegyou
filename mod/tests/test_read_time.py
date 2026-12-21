"""Run the real read-time lookup and suffix with a small in-memory Android substitute."""
from pathlib import Path
import subprocess
import tempfile
import unittest


class ReadTimeTest(unittest.TestCase):
    def test_compact_suffix_and_batch_receipts(self):
        source = (Path(__file__).resolve().parents[1] / "java/TelegyouReadTime.java").read_text()
        lookup = source[source.index("public static int get("):source.index("public static void prefetch(")]
        suffix = source[source.index("public static String formatSuffix("):source.rindex("}")]
        harness = """
import java.util.*;
class ReadTimeCheck {
    static final Map<String, Integer> MEM = new HashMap<>();
    static final SharedPreferences storage = new SharedPreferences();
    static SharedPreferences prefs() { return storage; }
    static class SharedPreferences extends HashMap<String,Integer> {
        int getInt(String key, int fallback) { return getOrDefault(key, fallback); }
        SharedPreferences edit() { return this; }
        SharedPreferences putInt(String key, int value) { put(key, value); return this; }
        void apply() {}
    }
    static class MessageObject {
        MessageObject messageOwner = this;
        int id, date = 1;
        MessageObject(int id) { this.id = id; }
        boolean isOutOwner() { return true; }
        boolean isUnread() { return false; }
        long getDialogId() { return 42; }
        int getId() { return id; }
    }
    static class TelegyouTheme {
        static boolean seconds;
        static boolean showSeconds() { return seconds; }
    }
    static class LocaleController {
        static LocaleController getInstance() { return new LocaleController(); }
        java.text.DateFormat getFormatterDay() { return new java.text.SimpleDateFormat("HH:mm"); }
    }
    public static void main(String[] args) {
        Locale.setDefault(Locale.ROOT);
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        storage.put("max_0_42", 12);
        storage.put("at_0_42", 3723);
        assert get(0, new MessageObject(11)) == 0;
        assert get(0, new MessageObject(12)) == 3723;
        assert get(1, new MessageObject(12)) == 0;
        assert formatSuffix(0).isEmpty();
        assert formatSuffix(3723).equals(" · 01:02");
        TelegyouTheme.seconds = true;
        assert formatSuffix(3723).equals(" · 01:02:03");
    }
"""
        with tempfile.TemporaryDirectory() as work:
            path = Path(work) / "ReadTimeCheck.java"
            path.write_text(harness + lookup + suffix + "}")
            subprocess.run(["java", "-ea", str(path)], check=True)
