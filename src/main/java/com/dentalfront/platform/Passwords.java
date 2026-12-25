package com.dentalfront.platform;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Hashes passwords slowly on purpose, so that a stolen database does not give the passwords away. */
public final class Passwords {
    private static final int ROUNDS = 600_000;
    private static final String NOBODY = hash("nobody has this password");

    private Passwords() {
    }

    public static String hash(String password) {
        return hash(password, ROUNDS);
    }

    /** The rounds are saved with the hash, so they can be raised later without breaking old passwords. */
    public static String hash(String password, int rounds) {
        byte[] salt = Secrets.randomBytes(16);
        Base64.Encoder base64 = Base64.getEncoder();
        return rounds + ":" + base64.encodeToString(salt) + ":" + base64.encodeToString(derive(password, salt, rounds));
    }

    /** With no saved hash it does the same work and says no, so the time taken does not reveal which emails exist. */
    public static boolean matches(String password, String savedHash) {
        String[] parts = (savedHash == null ? NOBODY : savedHash).split(":");
        byte[] given = derive(password, Base64.getDecoder().decode(parts[1]), Integer.parseInt(parts[0]));
        return MessageDigest.isEqual(given, Base64.getDecoder().decode(parts[2])) && savedHash != null;
    }

    private static byte[] derive(String password, byte[] salt, int rounds) {
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(new PBEKeySpec(password.toCharArray(), salt, rounds, 256)).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
