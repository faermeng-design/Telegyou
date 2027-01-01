package org.telegram.ui;

import android.content.SharedPreferences;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Called under the account auth lock, off the UI thread. */
final class TelegyouSessionStore {
    private static final String BLOB = "session_gcm_v1";
    private static final String ALIAS = "telegyou.supabase.v1";
    private static final int IV_BYTES = 12;
    final String access;
    final String refresh;

    private TelegyouSessionStore(String access, String refresh) {
        this.access = access;
        this.refresh = refresh;
    }

    static boolean hasSession(SharedPreferences prefs) {
        return prefs.contains(BLOB) || !prefs.getString("refresh", "").isEmpty();
    }

    private static SecretKey key() throws Exception {
        synchronized (TelegyouSessionStore.class) {
            return loadOrCreateKey();
        }
    }

    private static SecretKey loadOrCreateKey() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey existing = (SecretKey) store.getKey(ALIAS, null);
        if (existing != null) return existing;
        KeyGenerator generator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return generator.generateKey();
    }

    private static byte[] aad(String account) {
        return (ALIAS + ":" + account).getBytes(StandardCharsets.UTF_8);
    }

    static SharedPreferences.Editor write(SharedPreferences prefs, String account,
            String access, String refresh) throws Exception {
        if (Build.VERSION.SDK_INT < 23) {
            return prefs.edit().putString("access", access).putString("refresh", refresh);
        }
        byte[] a = access.getBytes(StandardCharsets.UTF_8);
        byte[] r = refresh.getBytes(StandardCharsets.UTF_8);
        byte[] plain = ByteBuffer.allocate(4 + a.length + r.length).putInt(a.length).put(a).put(r).array();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key());
        cipher.updateAAD(aad(account));
        byte[] iv = cipher.getIV();
        if (iv.length != IV_BYTES) throw new IOException("Unexpected Keystore IV length");
        byte[] encrypted = cipher.doFinal(plain);
        byte[] blob = ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array();
        return prefs.edit().putString(BLOB, Base64.encodeToString(blob, Base64.NO_WRAP))
                .remove("access").remove("refresh");
    }

    static TelegyouSessionStore read(SharedPreferences prefs, String account) throws Exception {
        String encoded = prefs.getString(BLOB, null);
        if (encoded == null) {
            String a = prefs.getString("access", "");
            String r = prefs.getString("refresh", "");
            if (Build.VERSION.SDK_INT >= 23 && (!a.isEmpty() || !r.isEmpty())) {
                if (!write(prefs, account, a, r).commit()) throw new IOException("Session migration failed");
            }
            return new TelegyouSessionStore(a, r);
        }
        SecretKey secret = key();
        try {
            return decrypt(encoded, account, secret);
        } catch (javax.crypto.BadPaddingException | IllegalArgumentException | IOException e) {
            // Preserve the blob until explicit re-pairing. Never fall back to stale plaintext.
            prefs.edit().putBoolean("requires_pairing", true).remove("recovery_session_created").apply();
            throw new PairingRequired(e);
        }
    }

    static final class PairingRequired extends IOException {
        PairingRequired(Exception cause) { super("Session requires pairing", cause); }
    }

    private static TelegyouSessionStore decrypt(String encoded, String account, SecretKey secret) throws Exception {
        byte[] blob = Base64.decode(encoded, Base64.NO_WRAP);
        if (blob.length < IV_BYTES + 16 + 4) throw new IOException("Invalid session");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, secret, new GCMParameterSpec(128, blob, 0, IV_BYTES));
        cipher.updateAAD(aad(account));
        byte[] plain = cipher.doFinal(blob, IV_BYTES, blob.length - IV_BYTES);
        int n = ByteBuffer.wrap(plain).getInt();
        if (n < 0 || n > plain.length - 4) throw new IOException("Invalid session length");
        return new TelegyouSessionStore(new String(plain, 4, n, StandardCharsets.UTF_8),
                new String(plain, 4 + n, plain.length - 4 - n, StandardCharsets.UTF_8));
    }
}
