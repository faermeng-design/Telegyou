package org.telegram.messenger;

import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;

import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.AnimatedEmojiSpan;

/** Telegyou-only transport for premium sticker/custom-emoji documents inside plain text. */
public final class TelegyouPremiumShare {
    private static final String SEP = "\u2063\u2063";
    private static final int MAX_DOCUMENT_BYTES = 1500;
    private TelegyouPremiumShare() { }

    public static boolean isPremium(TLRPC.Document doc) {
        if (doc == null || doc.attributes == null) return false;
        if (MessageObject.isPremiumSticker(doc)) return true;
        for (TLRPC.DocumentAttribute a : doc.attributes) {
            if (a instanceof TLRPC.TL_documentAttributeCustomEmoji && !((TLRPC.TL_documentAttributeCustomEmoji) a).free) return true;
        }
        return false;
    }

    private static String fallback(TLRPC.Document doc) {
        if (doc != null && doc.attributes != null) {
            for (TLRPC.DocumentAttribute a : doc.attributes) {
                if ((a instanceof TLRPC.TL_documentAttributeCustomEmoji || a instanceof TLRPC.TL_documentAttributeSticker)
                        && a.alt != null && a.alt.length() > 0) return a.alt;
            }
        }
        return "✨";
    }

    /** Return ordinary emoji fallback followed by variation-selector-only binary payload. */
    public static String encode(TLRPC.Document document) {
        NativeByteBuffer data = null;
        try {
            int size = document.getObjectSize();
            if (size <= 0 || size > MAX_DOCUMENT_BYTES) return null;
            data = new NativeByteBuffer(size);
            document.serializeToStream(data);
            int length = data.position();
            if (length <= 0 || length > MAX_DOCUMENT_BYTES) return null;
            byte[] bytes = new byte[length];
            data.buffer.position(0);
            data.buffer.get(bytes);
            StringBuilder out = new StringBuilder(fallback(document).length() + length * 2 + 4);
            out.append(fallback(document)).append(SEP);
            for (byte b : bytes) {
                int v = b & 255;
                out.append((char) (0xFE00 + (v >>> 4)));
                out.append((char) (0xFE00 + (v & 15)));
            }
            out.append(SEP);
            return out.toString();
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (data != null) data.reuse();
        }
    }

    /** Locally turn the private envelope into a big animated document span. Other clients retain only fallback. */
    public static CharSequence render(CharSequence text, TextPaint paint) {
        if (text == null) return text;
        try {
            String raw = text.toString();
            int start = raw.indexOf(SEP);
            int end = start < 0 ? -1 : raw.indexOf(SEP, start + SEP.length());
            if (start <= 0 || end < 0 || end - start > MAX_DOCUMENT_BYTES * 2) return text;
            String payload = raw.substring(start + SEP.length(), end);
            if (payload.length() < 8 || (payload.length() & 1) != 0) return text;
            byte[] bytes = new byte[payload.length() / 2];
            for (int i = 0; i < bytes.length; i++) {
                int hi = payload.charAt(i * 2) - 0xFE00;
                int lo = payload.charAt(i * 2 + 1) - 0xFE00;
                if (hi < 0 || hi > 15 || lo < 0 || lo > 15) return text;
                bytes[i] = (byte) ((hi << 4) | lo);
            }
            NativeByteBuffer data = new NativeByteBuffer(bytes.length);
            data.buffer.put(bytes);
            data.buffer.position(0);
            TLRPC.Document document = TLRPC.Document.TLdeserialize(data, data.readInt32(false), false);
            data.reuse();
            if (document == null || start == 0 || document.attributes == null) return text;
            boolean supported = false;
            for (TLRPC.DocumentAttribute a : document.attributes) {
                if (a instanceof TLRPC.TL_documentAttributeSticker || a instanceof TLRPC.TL_documentAttributeCustomEmoji) {
                    supported = true;
                    break;
                }
            }
            if (!supported) return text;
            String visible = raw.substring(0, start);
            SpannableString rendered = new SpannableString(visible);
            int cp = visible.codePointAt(0);
            int spanEnd = Math.min(visible.length(), Character.charCount(cp));
            rendered.setSpan(new AnimatedEmojiSpan(document, 3.2f, paint.getFontMetricsInt()), 0, spanEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return rendered;
        } catch (Throwable ignored) {
            return text;
        }
    }
}
