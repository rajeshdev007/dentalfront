package com.dentalfront.platform;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** The 6-digit codes that authenticator apps show: RFC 6238 with SHA-1 and a new code every 30 seconds. */
public final class PhoneCodes {
    private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    private PhoneCodes() {
    }

    /** A new key of 160 bits, in the form that authenticator apps read. */
    public static String newKey() {
        StringBuilder key = new StringBuilder();
        for (byte b : Secrets.randomBytes(32)) {
            key.append(BASE32.charAt(b & 31));
        }
        return key.toString();
    }

    /** Also accepts the codes just before and after, because phone clocks are not exact. */
    public static boolean matches(String code, String key, Instant now) {
        boolean right = false;
        for (int step = -1; step <= 1; step++) {
            right |= MessageDigest.isEqual(codeAt(key, now.plusSeconds(30L * step)).getBytes(StandardCharsets.UTF_8),
                    code.getBytes(StandardCharsets.UTF_8));
        }
        return right;
    }

    public static String codeAt(String key, Instant time) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(decode(key), "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(Math.floorDiv(time.getEpochSecond(), 30L)).array());
            int number = ByteBuffer.wrap(hash, hash[hash.length - 1] & 15, 4).getInt() & Integer.MAX_VALUE;
            return String.format("%06d", number % 1_000_000);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] decode(String key) {
        ByteBuffer bytes = ByteBuffer.allocate(key.length() * 5 / 8);
        int bits = 0;
        int count = 0;
        for (char c : key.toCharArray()) {
            bits = bits << 5 | BASE32.indexOf(c);
            count += 5;
            if (count >= 8) {
                count -= 8;
                bytes.put((byte) (bits >> count));
                bits &= (1 << count) - 1;
            }
        }
        return bytes.array();
    }
}
