package com.puestointeligente.app;

import java.security.MessageDigest;
import java.security.SecureRandom;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Utilidades del candado: hash PBKDF2 del PIN y códigos de recuperación. */
public final class LockUtil {
    private LockUtil() {}

    private static final int ITERATIONS = 120000;
    private static final int KEY_BITS = 256;
    private static final SecureRandom RNG = new SecureRandom();
    private static final char[] RECOVERY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();

    public static boolean validPin(String pin) {
        return pin != null && pin.matches("[0-9]{4,8}");
    }

    public static String newSaltHex() {
        byte[] salt = new byte[16];
        RNG.nextBytes(salt);
        return hex(salt);
    }

    public static String hashPin(String pin, String saltHex) {
        try {
            PBEKeySpec spec = new PBEKeySpec(pin.toCharArray(), hexToBytes(saltHex), ITERATIONS, KEY_BITS);
            SecretKeyFactory f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return hex(f.generateSecret(spec).getEncoded());
        } catch (Exception e) {
            // Respaldo improbable si el proveedor no tuviera SHA256
            try {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                byte[] s = hexToBytes(saltHex);
                md.update(s);
                byte[] h = md.digest(pin.getBytes("UTF-8"));
                for (int i = 1; i < 20000; i++) {
                    md.reset();
                    md.update(s);
                    h = md.digest(h);
                }
                return hex(h);
            } catch (Exception ex) {
                return "";
            }
        }
    }

    public static boolean verifyPin(String pin, String hash, String salt) {
        if (pin == null || hash == null || hash.isEmpty() || salt == null || salt.isEmpty()) return false;
        String computed = hashPin(pin, salt);
        return constantTimeEquals(computed, hash);
    }

    public static String newRecoveryCode() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            if (i == 5) sb.append('-');
            sb.append(RECOVERY_ALPHABET[RNG.nextInt(RECOVERY_ALPHABET.length)]);
        }
        return sb.toString();
    }

    public static String normalizeRecovery(String s) {
        if (s == null) return "";
        return s.toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    public static String hashRecovery(String code, String saltHex) {
        return hashPin(normalizeRecovery(code), saltHex);
    }

    public static boolean verifyRecovery(String code, String hash, String salt) {
        if (code == null || hash == null || hash.isEmpty() || salt == null || salt.isEmpty()) return false;
        String normalized = normalizeRecovery(code);
        if (normalized.length() < 8) return false;
        return constantTimeEquals(hashRecovery(code, salt), hash);
    }

    public static String hex(byte[] data) {
        StringBuilder sb = new StringBuilder(data.length * 2);
        for (byte b : data) sb.append(String.format(java.util.Locale.US, "%02x", b & 0xFF));
        return sb.toString();
    }

    public static byte[] hexToBytes(String hex) {
        if (hex == null) return new byte[0];
        int len = hex.length() / 2;
        byte[] out = new byte[len];
        for (int i = 0; i < len; i++) {
            out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    public static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        return MessageDigest.isEqual(a.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                b.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
