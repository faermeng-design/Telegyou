import org.telegram.messenger.TelegyouFontFile;
import java.io.File;
import java.io.RandomAccessFile;
import java.nio.file.Files;

/** Run from the repository root, passing a TTC fixture as the first argument. */
public final class FontFileTest {
    private static void check(File file, String name, boolean expected) throws Exception {
        if (TelegyouFontFile.valid(file, name) != expected) throw new AssertionError(name);
        System.out.println("PASS " + name);
    }

    public static void main(String[] args) throws Exception {
        File fonts = new File("TMessagesProj/src/main/assets/fonts");
        File ttf = new File(fonts, "rmedium.ttf");
        check(ttf, "regular.TTF", true);
        check(new File(fonts, "num.otf"), "numbers.otf", true);
        check(new File(args[0]), "collection.ttc", true);
        check(ttf, "unsupported.zip", false);
        File invalid = File.createTempFile("bad-font-", ".tmp");
        try {
            try (RandomAccessFile data = new RandomAccessFile(invalid, "rw")) {
                data.writeInt(0x74746366);
                data.writeInt(0x10000);
                data.writeInt(1);
                data.writeInt(Integer.MAX_VALUE);
                check(invalid, "bad-offset.ttc", false);
                data.setLength(8);
                check(invalid, "truncated.otf", false);
                data.setLength(TelegyouFontFile.LIMIT + 1L);
                check(invalid, "oversize.ttf", false);
            }
        } finally {
            Files.deleteIfExists(invalid.toPath());
        }
    }
}
