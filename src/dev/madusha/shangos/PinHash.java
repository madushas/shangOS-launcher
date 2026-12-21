package dev.madusha.shangos;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Pure salted PIN hashing for launcher profiles, using the JCA standard {@code
 * PBKDF2WithHmacSHA256}. Stored form is canonical: {@code
 * pbkdf2-sha256$iterations$saltHex$hashHex}. Salt and hash hex are lowercase and fixed length,
 * iterations are decimal within {@link #MIN_ITERATIONS}..{@link #MAX_ITERATIONS}, and comparison
 * uses {@link MessageDigest#isEqual}. Malformed stored values and invalid PINs fail closed; nothing
 * is ever logged. The PIN is a launcher convenience, not a system security boundary, and hashes are
 * never included in backups.
 */
final class PinHash {
    private PinHash() {}

    static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    static final String PREFIX = "pbkdf2-sha256";
    static final int SALT_BYTES = 16;
    static final int HASH_BYTES = 32;
    static final int DEFAULT_ITERATIONS = 100000;
    static final int MIN_ITERATIONS = 10000;
    static final int MAX_ITERATIONS = 600000;
    static final int MIN_PIN = 4;
    static final int MAX_PIN = 12;

    private static final SecureRandom RANDOM = new SecureRandom();

    /** Creates a canonical hash for a user-entered numeric PIN. */
    static String create(String pin) {
        if (!validPin(pin)) throw new IllegalArgumentException("invalid PIN");
        return createWithSalt(pin, randomSalt(), DEFAULT_ITERATIONS);
    }

    /** Creates a canonical hash for a random numeric PIN of {@code length} digits. */
    static String create(int length) {
        if (length < MIN_PIN || length > MAX_PIN)
            throw new IllegalArgumentException("PIN length out of range");
        StringBuilder pin = new StringBuilder(length);
        for (int i = 0; i < length; i++) pin.append((char) ('0' + RANDOM.nextInt(10)));
        return createWithSalt(pin.toString(), randomSalt(), DEFAULT_ITERATIONS);
    }

    static byte[] randomSalt() {
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        return salt;
    }

    /** Deterministic helper for tests: hashes {@code pin} with the supplied salt/iterations. */
    static String createWithSalt(String pin, byte[] salt, int iterations) {
        if (!validPin(pin)) throw new IllegalArgumentException("invalid PIN");
        if (salt == null || salt.length != SALT_BYTES)
            throw new IllegalArgumentException("invalid salt");
        checkIterations(iterations);
        return PREFIX
                + "$"
                + iterations
                + "$"
                + hex(salt)
                + "$"
                + hex(derive(pin, salt, iterations));
    }

    /** True only for a canonical stored hash with supported parameters and lengths. */
    static boolean isValid(String stored) {
        return parse(stored) != null;
    }

    /** Verifies a numeric PIN against a stored hash; malformed input fails closed. */
    static boolean verify(String pin, String stored) {
        if (!validPin(pin)) return false;
        Parsed parsed = parse(stored);
        if (parsed == null) return false;
        try {
            byte[] actual = derive(pin, parsed.salt, parsed.iterations);
            return MessageDigest.isEqual(actual, parsed.hash);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Constant-time byte comparison helper (the same path verify uses). */
    static boolean constantTimeEquals(byte[] a, byte[] b) {
        if (a == null || b == null) return false;
        return MessageDigest.isEqual(a, b);
    }

    static boolean validPin(String pin) {
        if (pin == null || pin.length() < MIN_PIN || pin.length() > MAX_PIN) return false;
        for (int i = 0; i < pin.length(); i++) {
            char c = pin.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    private static void checkIterations(int iterations) {
        if (iterations < MIN_ITERATIONS || iterations > MAX_ITERATIONS)
            throw new IllegalArgumentException("PBKDF2 iterations out of range");
    }

    private static byte[] derive(String pin, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(pin.toCharArray(), salt, iterations, HASH_BYTES * 8);
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 unavailable", e);
        } finally {
            spec.clearPassword();
        }
    }

    private static final class Parsed {
        final int iterations;
        final byte[] salt;
        final byte[] hash;

        Parsed(int iterations, byte[] salt, byte[] hash) {
            this.iterations = iterations;
            this.salt = salt;
            this.hash = hash;
        }
    }

    private static Parsed parse(String stored) {
        if (stored == null || stored.isEmpty() || stored.length() > 256) return null;
        String[] parts = stored.split("\\$", -1);
        if (parts.length != 4 || !PREFIX.equals(parts[0])) return null;
        String iterText = parts[1];
        if (iterText.isEmpty() || iterText.length() > 6) return null;
        for (int i = 0; i < iterText.length(); i++) {
            char c = iterText.charAt(i);
            if (c < '0' || c > '9') return null;
        }
        int iterations;
        try {
            iterations = Integer.parseInt(iterText);
        } catch (NumberFormatException e) {
            return null;
        }
        if (!Integer.toString(iterations).equals(iterText)) return null;
        if (iterations < MIN_ITERATIONS || iterations > MAX_ITERATIONS) return null;
        byte[] salt = fromHex(parts[2], SALT_BYTES);
        byte[] hash = fromHex(parts[3], HASH_BYTES);
        if (salt == null || hash == null) return null;
        return new Parsed(iterations, salt, hash);
    }

    private static byte[] fromHex(String text, int bytes) {
        if (text == null || text.length() != bytes * 2) return null;
        byte[] out = new byte[bytes];
        for (int i = 0; i < bytes; i++) {
            int hi = lowerHex(text.charAt(i * 2));
            int lo = lowerHex(text.charAt(i * 2 + 1));
            if (hi < 0 || lo < 0) return null;
            out[i] = (byte) ((hi << 4) | lo);
        }
        return out;
    }

    private static int lowerHex(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        return -1;
    }

    private static String hex(byte[] bytes) {
        char[] digits = "0123456789abcdef".toCharArray();
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            int v = b & 0xFF;
            out.append(digits[v >>> 4]).append(digits[v & 0xF]);
        }
        return out.toString();
    }
}
