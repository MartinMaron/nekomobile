package de.eneko.nekomobile;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyStore;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Device-local credentials, shared by the FTP and Sontex clients. */
public final class CredentialStore {
    private static final String KEY = "nekomobile.transfer.credentials.v1";
    private static final String CIPHER = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;
    public final String user;
    public final String password;
    public final String token;

    public CredentialStore(String user, String password, String token) {
        this.user = user.trim();
        this.password = password;
        this.token = token.trim().replaceFirst("(?i)^Bearer(?:\\s+|$)", "").trim();
    }

    public boolean complete() {
        return !user.isEmpty() && !password.isEmpty() && !token.isEmpty();
    }

    public static synchronized CredentialStore read(Context context) throws IOException {
        AtomicFile file = file(context);
        try {
            // Optional one-time provisioning by the developer's local adb script.
            File seed = new File(context.getNoBackupFilesDir(), "credentials.import");
            if (seed.isFile() && BuildConfig.DEBUG) {
                CredentialStore values = decode(Files.readAllBytes(seed.toPath()));
                values.save(context);
                return values;
            }
            if (!file.getBaseFile().exists() && !new File(file.getBaseFile() + ".bak").exists()) {
                CredentialStore initial = new CredentialStore(env("NEKO_FTP_USER"), env("NEKO_FTP_PASSWORD"), env("NEKO_SONTEX_TOKEN"));
                initial.save(context);
                return initial;
            }
            byte[] data = file.readFully();
            if (data.length < IV_BYTES + 16) throw new IOException("Zugangsdaten sind beschädigt.");
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, Arrays.copyOf(data, IV_BYTES)));
            return decode(cipher.doFinal(data, IV_BYTES, data.length - IV_BYTES));
        } catch (Exception ex) {
            throw new IOException("Zugangsdaten nicht lesbar. Bitte über das Menü neu hinterlegen.", ex);
        }
    }

    public static CredentialStore ftp(Context context) throws IOException {
        CredentialStore values = read(context);
        if (values.user.isEmpty() || values.password.isEmpty()) {
            throw new IOException("FTP-Benutzer und Passwort unter Zugangsdaten hinterlegen.");
        }
        return values;
    }

    public void save(Context context) throws IOException {
        synchronized (CredentialStore.class) {
            AtomicFile file = file(context);
            FileOutputStream out = null;
            try {
                byte[] plain = new JSONObject().put("user", user).put("password", password)
                        .put("token", token).toString().getBytes(StandardCharsets.UTF_8);
                Cipher cipher = Cipher.getInstance(CIPHER);
                cipher.init(Cipher.ENCRYPT_MODE, key(true));
                byte[] encrypted = cipher.doFinal(plain);
                out = file.startWrite();
                out.write(cipher.getIV());
                out.write(encrypted);
                file.finishWrite(out);
                out = null;
                if (BuildConfig.DEBUG) Files.deleteIfExists(new File(context.getNoBackupFilesDir(), "credentials.import").toPath());
            } catch (Exception ex) {
                if (out != null) file.failWrite(out);
                throw new IOException("Zugangsdaten konnten nicht gespeichert werden.", ex);
            }
        }
    }

    private static AtomicFile file(Context context) {
        return new AtomicFile(new File(context.getNoBackupFilesDir(), "transfer-credentials"));
    }

    private static CredentialStore decode(byte[] plain) throws Exception {
        JSONObject json = new JSONObject(new String(plain, StandardCharsets.UTF_8));
        return new CredentialStore(json.getString("user"), json.getString("password"), json.getString("token"));
    }

    private static String env(String name) {
        String value = System.getenv(name);
        return value == null ? "" : value;
    }

    private static SecretKey key(boolean create) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey existing = (SecretKey) store.getKey(KEY, null);
        if (existing != null || !create) return existing;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
}
