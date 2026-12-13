package com.kadaimind.next;

import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class KeyVault {
    private final SharedPreferences prefs;
    private final String prefix;
    private final String alias;

    KeyVault(SharedPreferences prefs, String prefix, String alias) {
        this.prefs = prefs;
        this.prefix = prefix;
        this.alias = alias;
    }

    static boolean valid(String key) { return key.matches("[!-~]{24,512}"); }

    boolean connected() { return prefs.contains(prefix + "_token") && prefs.contains(prefix + "_iv"); }

    void remove() { prefs.edit().remove(prefix + "_token").remove(prefix + "_iv").apply(); }

    boolean save(String token) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, secret());
            return prefs.edit().putString(prefix + "_token", encode(cipher.doFinal(token.getBytes(StandardCharsets.UTF_8))))
                    .putString(prefix + "_iv", encode(cipher.getIV())).commit();
        } catch (Exception unavailable) { return false; }
    }

    String read() {
        if (!connected()) return "";
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, secret(), new GCMParameterSpec(128, decode(prefs.getString(prefix + "_iv", ""))));
            return new String(cipher.doFinal(decode(prefs.getString(prefix + "_token", ""))), StandardCharsets.UTF_8);
        } catch (Exception unavailable) { return ""; }
    }

    private SecretKey secret() throws Exception {
        KeyStore keys = KeyStore.getInstance("AndroidKeyStore");
        keys.load(null);
        if (keys.containsAlias(alias)) return (SecretKey) keys.getKey(alias, null);
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }

    private String encode(byte[] value) { return Base64.encodeToString(value, Base64.NO_WRAP); }
    private byte[] decode(String value) { return Base64.decode(value, Base64.NO_WRAP); }
}
