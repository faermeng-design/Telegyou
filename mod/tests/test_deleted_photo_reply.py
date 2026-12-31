from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

from test_login_snow_410 import run_java

ROOT = Path(__file__).resolve().parents[2]
UI = Path('TMessagesProj/src/main/java/org/telegram/ui')
ARCHIVE = (ROOT/'mod/java/TelegyouDeletedArchive.java').read_text()


class DeletedPhotoReply(unittest.TestCase):
    def test_patches_and_quote(self):
        with tempfile.TemporaryDirectory() as tmp:
            base = Path(tmp)
            for path in [UI/'ChatActivity.java', UI/'PhotoViewer.java', UI/'Cells/ChatMessageCell.java',
                         UI/'Components/RadialProgress2.java', Path('mod/_ascii.py')]:
                (base/path.parent).mkdir(parents=True,exist_ok=True)
                shutil.copy(ROOT/path,base/path)
            for _ in range(2):
                subprocess.run(['bash',ROOT/'mod/122-chat-details.sh'],cwd=tmp,check=True)
            chat = (base/UI/'ChatActivity.java').read_text()
            self.assertEqual(chat.count('QuoteSpan.putQuoteToEditable(draft,0,excerpt.length(),false)'),1)
            self.assertIn('!getMessagesController().isPeerNoForwards(dialog_id)',chat)
            self.assertIn('!messageObjectToReply.isSecretMedia()',chat)
            self.assertEqual((base/UI/'PhotoViewer.java').read_text().count('TelegyouDeletedArchive.photoFor('),2)
            self.assertEqual((base/UI/'Cells/ChatMessageCell.java').read_text().count('TelegyouDeletedArchive.photoFor('),1)
            start = chat.index('String excerpt = source.toString().trim();')
            truncate = chat[start:chat.index('if (!excerpt.isEmpty())',start)]
            run_java('''class Test {
                static String quote(String source) {
            '''+truncate+'''
                    return excerpt;
                }
                public static void main(String[] args) {
                    String emoji = "😀".repeat(500);
                    assert quote(emoji+"x").equals(emoji+"…");
                    assert quote("  one\\ntwo  ").equals("one\\ntwo");
                    assert quote(emoji).equals(emoji);
                }
            }''')

    def test_archive_copy_integrity_and_isolation(self):
        name = ARCHIVE[ARCHIVE.index('    private static String photoName'):ARCHIVE.index('    /** Look up a private copy')]
        copy = ARCHIVE[ARCHIVE.index('    private static boolean copy'):ARCHIVE.index('    private static void trim')]
        run_java('''import java.io.*;
            import java.nio.file.*;
            class Test {
                static final long MAX_FILE=8;
                static class FileLog { static void e(Exception e) {throw new AssertionError(e);} }
            '''+name+copy+'''
                public static void main(String[] args) throws Exception {
                    String a=photoName(1,-2,3,4);
                    assert !a.equals(photoName(2,-2,3,4));
                    assert !a.equals(photoName(1,2,3,4));
                    assert !a.equals(photoName(1,-2,3,5));
                    Path tmp=Files.createTempDirectory("photo-test");
                    Path src=tmp.resolve("in.jpg"), dst=tmp.resolve(a);
                    Files.writeString(src,"saved");
                    assert copy(src.toFile(),dst.toFile());
                    Files.writeString(src,"");
                    assert !copy(src.toFile(),dst.toFile());
                    Files.writeString(src,"too large");
                    assert !copy(src.toFile(),dst.toFile());
                    assert Files.readString(dst).equals("saved");
                    assert !Files.exists(tmp.resolve(a+".part"));
                    Files.delete(dst); Files.delete(src); Files.delete(tmp);
                }
            }''')
