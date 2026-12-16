package com.yize.ardenai;

import android.content.Context;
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

/** Stores the user's own API key encrypted with an Android Keystore AES-GCM key. */
public final class SecureStore {
    private static final String ALIAS = "ardenai_api_key";
    private static final String PREF = "ardenai_secure";
    private SecureStore() {}

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(ALIAS)) {
            return ((KeyStore.SecretKeyEntry) ks.getEntry(ALIAS, null)).getSecretKey();
        }
        KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return gen.generateKey();
    }

    public static void putApiKey(Context ctx, String plain) {
        SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        if (plain == null || plain.isEmpty()) {
            sp.edit().remove("k").remove("iv").apply();
            return;
        }
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = cipher.getIV();
            byte[] enc = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            sp.edit()
                    .putString("k", Base64.encodeToString(enc, Base64.NO_WRAP))
                    .putString("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                    .apply();
        } catch (Exception e) {
            sp.edit().remove("k").remove("iv").apply();
        }
    }

    /** Generic encrypted secret (e.g. user's own search API key). */
    public static void putSecret(Context ctx, String name, String plain) {
        SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        if (plain == null || plain.isEmpty()) {
            sp.edit().remove(name + "_k").remove(name + "_iv").apply();
            return;
        }
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key());
            sp.edit()
                    .putString(name + "_k", Base64.encodeToString(
                            cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8)),
                            Base64.NO_WRAP))
                    .putString(name + "_iv", Base64.encodeToString(
                            cipher.getIV(), Base64.NO_WRAP))
                    .apply();
        } catch (Exception e) {
            sp.edit().remove(name + "_k").remove(name + "_iv").apply();
        }
    }

    public static String getSecret(Context ctx, String name) {
        SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String k = sp.getString(name + "_k", "");
        String iv = sp.getString(name + "_iv", "");
        if (k == null || k.isEmpty() || iv == null || iv.isEmpty()) return "";
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(),
                    new GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)));
            return new String(cipher.doFinal(Base64.decode(k, Base64.NO_WRAP)),
                    StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    /** Remove every encrypted secret: API key, search key, auth tokens. */
    public static void clearAllSecrets(Context ctx) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().clear().apply();
    }

    /** Remove only API/search keys (account session untouched). */
    public static void clearAllKeys(Context ctx) {
        putApiKey(ctx, "");
        putSecret(ctx, "search", "");
    }

    public static String getApiKey(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String k = sp.getString("k", "");
        String iv = sp.getString("iv", "");
        if (k == null || k.isEmpty() || iv == null || iv.isEmpty()) return "";
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(),
                    new GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)));
            return new String(cipher.doFinal(Base64.decode(k, Base64.NO_WRAP)), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }
}
