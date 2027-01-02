package org.telegram.ui;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;

/** Reads only bounded, non-personal native frames from Android tombstone protobufs. */
final class TelegyouTombstone {
    private static final int LIMIT = 4 * 1024 * 1024;
    private static final int MAX_FRAMES = 12;
    private final byte[] data;
    private int pos;
    private final int end;
    private TelegyouTombstone(byte[] data, int start, int end) { this.data = data; this.pos = start; this.end = end; }
    private long varint() {
        long value = 0;
        for (int shift = 0; shift < 64 && pos < end; shift += 7) {
            int b = data[pos++] & 255;
            value |= (long) (b & 127) << shift;
            if ((b & 128) == 0) return value;
        }
        throw new IllegalArgumentException("invalid varint");
    }
    private TelegyouTombstone message() {
        long size = varint();
        if (size < 0 || size > end - pos) throw new IllegalArgumentException("invalid length");
        int start = pos;
        pos += (int) size;
        return new TelegyouTombstone(data, start, pos);
    }
    private void skip(int wire) {
        switch (wire) {
            case 0: varint(); return;
            case 1: advance(8); return;
            case 2: message(); return;
            case 5: advance(4); return;
            default: throw new IllegalArgumentException("invalid wire type");
        }
    }
    private void advance(int size) {
        if (size > end - pos) throw new IllegalArgumentException("truncated field");
        pos += size;
    }
    private String string() {
        TelegyouTombstone bytes = message();
        if (bytes.end - bytes.pos > 2048) return "";
        return new String(data, bytes.pos, bytes.end - bytes.pos, StandardCharsets.UTF_8);
    }
    private static String library(String path) {
        int last = path.lastIndexOf('/');
        String name = path.substring(last + 1);
        return name.matches("[A-Za-z0-9_.+\\-]{1,120}") ? name : "unknown";
    }
    private static String frame(TelegyouTombstone p, int index) {
        long pc = 0; String file = "", build = "";
        while (p.pos < p.end) {
            long tag = p.varint(); int field = (int)(tag >>> 3), wire = (int)(tag & 7);
            if (field == 1 && wire == 0) pc = p.varint();
            else if (field == 6 && wire == 2) file = p.string();
            else if (field == 8 && wire == 2) build = p.string();
            else p.skip(wire);
        }
        if (file.isEmpty()) return null;
        String suffix = build.matches("[A-Fa-f0-9]{8,128}") ? " (BuildId: " + build + ")" : "";
        return String.format(Locale.US, "#%02d pc %x %s%s", index, pc, library(file), suffix);
    }
    private static ArrayList<String> thread(TelegyouTombstone p) {
        ArrayList<String> frames = new ArrayList<>();
        while (p.pos < p.end) {
            long tag = p.varint(); int field = (int)(tag >>> 3), wire = (int)(tag & 7);
            if (field == 4 && wire == 2) {
                TelegyouTombstone child = p.message();
                if (frames.size() < MAX_FRAMES) {
                    String line = frame(child, frames.size());
                    if (line != null) frames.add(line);
                }
            } else p.skip(wire);
        }
        return frames;
    }
    static String read(InputStream stream) {
        if (stream == null) return "";
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192]; int n;
            while (buffer.size() < LIMIT && (n = stream.read(chunk, 0, Math.min(chunk.length, LIMIT - buffer.size()))) != -1) buffer.write(chunk, 0, n);
            byte[] data = buffer.toByteArray();
            if (data.length > 0 && (data[0] == '*' || data[0] == '\n')) {
                StringBuilder out = new StringBuilder();
                String text = new String(data, StandardCharsets.UTF_8);
                java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(
                        "(?m)^\\s*#[0-9]{2}\\s+pc\\s+([0-9a-fA-F]+)\\s+([^\\s]+)").matcher(text);
                int count = 0;
                while (count < MAX_FRAMES && matcher.find()) {
                    out.append(String.format(Locale.US, "\n#%02d pc %s %s", count++, matcher.group(1), library(matcher.group(2))));
                }
                return out.toString();
            }
            TelegyouTombstone p = new TelegyouTombstone(data, 0, data.length);
            long tid = -1; ArrayList<String> selected = null;
            while (p.pos < p.end) {
                try {
                long tag = p.varint(); int field = (int)(tag >>> 3), wire = (int)(tag & 7);
                if (field == 6 && wire == 0) tid = p.varint();
                else if (field == 16 && wire == 2) {
                    TelegyouTombstone entry = p.message(); long key = -1; TelegyouTombstone value = null;
                    while (entry.pos < entry.end) {
                        long t = entry.varint(); int f = (int)(t >>> 3), w = (int)(t & 7);
                        if (f == 1 && w == 0) key = entry.varint();
                        else if (f == 2 && w == 2) value = entry.message();
                        else entry.skip(w);
                    }
                    if (key == tid && value != null) selected = thread(value);
                } else p.skip(wire);
                } catch (IllegalArgumentException truncated) { break; }
            }
            if (selected == null || selected.isEmpty()) return "";
            StringBuilder out = new StringBuilder();
            for (String line : selected) out.append('\n').append(line);
            return out.toString();
        } catch (Exception ignored) { return ""; }
    }
}
