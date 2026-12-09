package com.tea.util;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Password hashing (PBKDF2-HMAC-SHA256, random salt). Stored format: pbkdf2$iterations$salt$hash.
 * Old plain-text passwords (from earlier versions / sample data) still work once and are upgraded to a hash at login.
 */
public final class PasswordUtil {
    private PasswordUtil() {}

    private static final String PREFIX = "pbkdf2$";
    private static final int ITERATIONS = 65536;
    private static final SecureRandom RANDOM = new SecureRandom();

    public static String hash(String plain) {
        if (plain == null) throw new IllegalArgumentException("Password cannot be null.");
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        byte[] h = derive(plain, salt, ITERATIONS);
        return PREFIX + ITERATIONS + "$" + Base64.getEncoder().encodeToString(salt) + "$" + Base64.getEncoder().encodeToString(h);
    }

    public static boolean isHashed(String stored) {
        return stored != null && stored.startsWith(PREFIX);
    }

    public static boolean verify(String plain, String stored) {
        if (stored == null || plain == null) return false;
        if (!isHashed(stored)) {   // legacy plain-text value
            return MessageDigest.isEqual(plain.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                                         stored.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        try {
            String[] p = stored.split("\\$");
            if (p.length != 4) return false;
            int iter = Integer.parseInt(p[1]);
            if (iter <= 0 || iter > 1_000_000) return false;
            byte[] salt = Base64.getDecoder().decode(p[2]);
            byte[] expected = Base64.getDecoder().decode(p[3]);
            if (salt.length == 0 || expected.length == 0) return false;
            return MessageDigest.isEqual(expected, derive(plain, salt, iter));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Replaces a legacy plain-text password with a hash. table/idColumn come from our own code, never from user input. */
    public static void upgradeLegacy(Connection con, String table, String idColumn, int id, String plain) throws SQLException {
        if (con == null || plain == null) return;
        try (PreparedStatement ps = con.prepareStatement("UPDATE " + table + " SET password = ? WHERE " + idColumn + " = ?")) {
            ps.setString(1, hash(plain));
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    private static byte[] derive(String plain, byte[] salt, int iterations) {
        try {
            PBEKeySpec spec = new PBEKeySpec(plain.toCharArray(), salt, iterations, 256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Password hashing is not available", e);
        }
    }
}
