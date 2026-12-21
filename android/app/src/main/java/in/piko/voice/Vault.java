package in.piko.voice;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

final class Vault {
  private final SharedPreferences prefs;
  private static final String ALIAS = "piko.groq.v1";

  Vault(Context c) {
    prefs = c.getSharedPreferences("private", Context.MODE_PRIVATE);
  }

  boolean has() {
    return prefs.contains("data");
  }

  private SecretKey key(boolean create) throws Exception {
    KeyStore store = KeyStore.getInstance("AndroidKeyStore");
    store.load(null);
    SecretKey k = (SecretKey) store.getKey(ALIAS, null);
    if (k != null || !create) return k;
    KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
    gen.init(
        new KeyGenParameterSpec.Builder(
                ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build());
    return gen.generateKey();
  }

  synchronized void put(String value) throws Exception {
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(Cipher.ENCRYPT_MODE, key(true));
    byte[] body = c.doFinal(value.getBytes(StandardCharsets.UTF_8));
    if (!prefs
        .edit()
        .putString("data", Base64.encodeToString(body, Base64.NO_WRAP))
        .putString("iv", Base64.encodeToString(c.getIV(), Base64.NO_WRAP))
        .commit()) throw new IllegalStateException();
  }

  synchronized String get() throws Exception {
    if (!has()) return "";
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(
        Cipher.DECRYPT_MODE,
        key(false),
        new GCMParameterSpec(128, Base64.decode(prefs.getString("iv", ""), Base64.NO_WRAP)));
    return new String(
        c.doFinal(Base64.decode(prefs.getString("data", ""), Base64.NO_WRAP)),
        StandardCharsets.UTF_8);
  }

  synchronized void forget() {
    prefs.edit().clear().apply();
    try {
      KeyStore s = KeyStore.getInstance("AndroidKeyStore");
      s.load(null);
      s.deleteEntry(ALIAS);
    } catch (Exception ignored) {
    }
  }
}
