package org.telegram.messenger;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.Locale;

/** Check the first SFNT face before passing a picked file to Android. */
public final class TelegyouFontFile {
    public static final int LIMIT = 32 * 1024 * 1024;

    public static boolean valid(File file, String name) throws IOException {
        String lower = name.toLowerCase(Locale.ROOT);
        if (!(lower.endsWith(".ttf") || lower.endsWith(".otf") || lower.endsWith(".ttc"))) return false;
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            long size = in.length();
            if (size < 12 || size > LIMIT) return false;
            int signature = in.readInt();
            if (signature == 0x74746366) { // ttcf
                int version = in.readInt();
                if (version != 0x10000 && version != 0x20000) return false;
                int count = in.readInt();
                if (count <= 0 || 12L + 4L * count > size) return false;
                int offset = in.readInt();
                if (offset < 12L + 4L * count || offset > size - 12) return false;
                in.seek(offset);
                signature = in.readInt();
            }
            if (signature != 0x10000 && signature != 0x4f54544f && signature != 0x74727565) return false;
            int count = in.readUnsignedShort();
            if (count == 0 || in.getFilePointer() + 6 + count * 16L > size) return false;
            in.skipBytes(6);
            boolean head = false, cmap = false, glyphs = false;
            for (int i = 0; i < count; i++) {
                int tag = in.readInt();
                in.readInt();
                int start = in.readInt(), length = in.readInt();
                if (start < 0 || length < 0 || length > size - start) return false;
                head |= tag == 0x68656164 && length >= 54;
                cmap |= tag == 0x636d6170 && length >= 4;
                glyphs |= tag == 0x6d617870 && length >= 6;
            }
            return head && cmap && glyphs;
        }
    }
}
