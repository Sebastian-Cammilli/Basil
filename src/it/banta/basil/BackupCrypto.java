package it.banta.basil;

import org.json.JSONObject;

import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Optional passphrase protection for backup files, the same on Android and iPhone (core.js B.encryptBackup):
 * PBKDF2-HMAC-SHA256 (200 000 rounds, 16-byte salt) → AES-256-GCM (12-byte IV, 128-bit tag) over the UTF-8 backup.
 * The file stays JSON: {"app":"Basil","encrypted":1,"kdf":"PBKDF2-SHA256","iter":…,"salt":…,"iv":…,"data":…}.
 * Pure Java (java.util.Base64 is API 26+, Basil's minimum), so the JVM tests run it unchanged.
 */
final class BackupCrypto {
    private BackupCrypto() { }

    static final int ITER = 200000;

    static final class WrongPassphrase extends Exception { WrongPassphrase() { super("wrong passphrase"); } }

    static boolean isEncrypted(String text) {
        try { JSONObject o = new JSONObject(text.trim()); return o.optInt("encrypted", 0) == 1 && o.has("data"); } catch (Exception e) { return false; }
    }

    static byte[] key(String pass, byte[] salt, int iter) throws Exception {
        SecretKeyFactory f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        return f.generateSecret(new PBEKeySpec(pass.toCharArray(), salt, iter, 256)).getEncoded();
    }

    static String encrypt(String plain, String pass) throws Exception {
        SecureRandom r = new SecureRandom();
        byte[] salt = new byte[16], iv = new byte[12];
        r.nextBytes(salt);
        r.nextBytes(iv);
        return encrypt(plain, pass, salt, iv, ITER);
    }

    static String encrypt(String plain, String pass, byte[] salt, byte[] iv, int iter) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key(pass, salt, iter), "AES"), new GCMParameterSpec(128, iv));
        byte[] ct = c.doFinal(plain.getBytes("UTF-8"));
        JSONObject o = new JSONObject();
        o.put("app", "Basil");
        o.put("encrypted", 1);
        o.put("kdf", "PBKDF2-SHA256");
        o.put("iter", iter);
        o.put("salt", Base64.getEncoder().encodeToString(salt));
        o.put("iv", Base64.getEncoder().encodeToString(iv));
        o.put("data", Base64.getEncoder().encodeToString(ct));
        return o.toString();
    }

    static String decrypt(String text, String pass) throws Exception {
        JSONObject o = new JSONObject(text.trim());
        if (!"PBKDF2-SHA256".equals(o.optString("kdf"))) throw new Exception("unknown backup encryption");
        Base64.Decoder d = Base64.getDecoder();
        byte[] salt = d.decode(o.getString("salt")), iv = d.decode(o.getString("iv")), ct = d.decode(o.getString("data"));
        int iter = o.optInt("iter", ITER);
        if (iter < 10000 || iter > 5000000) throw new Exception("bad backup header");
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key(pass, salt, iter), "AES"), new GCMParameterSpec(128, iv));
        try { return new String(c.doFinal(ct), "UTF-8"); } catch (javax.crypto.AEADBadTagException e) { throw new WrongPassphrase(); }
    }
}
