package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public class PinHashTest {
    private static final byte[] SALT = new byte[PinHash.SALT_BYTES];

    static {
        for (int i = 0; i < SALT.length; i++) SALT[i] = (byte) (i + 1);
    }

    @Test
    public void createFormatsCanonicalHashAndVerifies() {
        String stored = PinHash.createWithSalt("1234", SALT, PinHash.MIN_ITERATIONS);
        String[] parts = stored.split("\\$", -1);
        assertEquals(4, parts.length);
        assertEquals("pbkdf2-sha256", parts[0]);
        assertEquals(Integer.toString(PinHash.MIN_ITERATIONS), parts[1]);
        assertEquals(32, parts[2].length());
        assertEquals(64, parts[3].length());
        assertEquals(parts[2].toLowerCase(java.util.Locale.ROOT), parts[2]);
        assertEquals(parts[3].toLowerCase(java.util.Locale.ROOT), parts[3]);
        assertTrue(PinHash.isValid(stored));
        assertTrue(PinHash.verify("1234", stored));
        assertFalse(PinHash.verify("1235", stored));
        assertFalse(PinHash.verify("4321", stored));
        String again = PinHash.createWithSalt("1234", SALT, PinHash.MIN_ITERATIONS);
        assertEquals("deterministic with the same salt", stored, again);
        String random = PinHash.create("1234");
        assertTrue(PinHash.isValid(random));
        assertTrue(PinHash.verify("1234", random));
        assertNotEquals(stored, random);
        String generated = PinHash.create(4);
        assertTrue(PinHash.isValid(generated));
        assertTrue(PinHash.isValid(PinHash.create(PinHash.MAX_PIN)));
    }

    @Test
    public void wrongPinAndTamperedFieldsFailClosed() {
        String stored = PinHash.createWithSalt("1234", SALT, PinHash.MIN_ITERATIONS);
        String[] parts = stored.split("\\$");
        String tamperedSalt = parts[0] + "$" + parts[1] + "$" + flipHex(parts[2]) + "$" + parts[3];
        String tamperedHash = parts[0] + "$" + parts[1] + "$" + parts[2] + "$" + flipHex(parts[3]);
        assertTrue(PinHash.isValid(tamperedSalt));
        assertTrue(PinHash.isValid(tamperedHash));
        assertFalse(PinHash.verify("1234", tamperedSalt));
        assertFalse(PinHash.verify("1234", tamperedHash));
        assertFalse(PinHash.verify("1234", stored + "$extra"));
        assertFalse(PinHash.verify("1234", stored.substring(0, stored.length() - 2)));
        assertFalse(PinHash.verify("1234", "pbkdf2-sha256$010000$" + parts[2] + "$" + parts[3]));
        assertFalse(PinHash.verify("1234", "pbkdf2-sha256$999999999$" + parts[2] + "$" + parts[3]));
        assertFalse(
                PinHash.verify(
                        "1234",
                        "pbkdf2-sha256$"
                                + PinHash.MAX_ITERATIONS
                                + "0$"
                                + parts[2]
                                + "$"
                                + parts[3]));
        assertFalse(
                PinHash.verify(
                        "1234", "PBKDF2-SHA256$" + parts[1] + "$" + parts[2] + "$" + parts[3]));
        assertFalse(
                PinHash.verify(
                        "1234",
                        parts[0]
                                + "$"
                                + parts[1]
                                + "$"
                                + parts[2].toUpperCase(java.util.Locale.ROOT)
                                + "$"
                                + parts[3]));
        assertFalse(
                PinHash.verify(
                        "1234",
                        parts[0]
                                + "$"
                                + parts[1]
                                + "$"
                                + parts[2]
                                + "$"
                                + parts[3].toUpperCase(java.util.Locale.ROOT)));
        assertFalse(PinHash.isValid(null));
        assertFalse(PinHash.isValid(""));
        assertFalse(PinHash.isValid("pbkdf2-sha256$abc$this$this"));
        assertFalse(PinHash.isValid("pbkdf2-sha256$" + PinHash.MIN_ITERATIONS + "$zz$" + parts[3]));
    }

    @Test
    public void iterationCapAndPinRulesAreEnforced() {
        assertTrue(PinHash.isValid(PinHash.createWithSalt("1234", SALT, PinHash.MIN_ITERATIONS)));
        assertTrue(PinHash.isValid(PinHash.createWithSalt("1234", SALT, PinHash.MAX_ITERATIONS)));
        for (int bad : new int[] {0, PinHash.MIN_ITERATIONS - 1, PinHash.MAX_ITERATIONS + 1}) {
            try {
                PinHash.createWithSalt("1234", SALT, bad);
                fail("iterations should be capped: " + bad);
            } catch (IllegalArgumentException expected) {
            }
        }
        for (String pin : new String[] {"123", "1234567890123", "12a4", "", "-1234", " 1234"}) {
            assertFalse(pin, PinHash.validPin(pin));
            try {
                PinHash.create(pin);
                fail("invalid PIN accepted: " + pin);
            } catch (IllegalArgumentException expected) {
            }
        }
        for (int length : new int[] {PinHash.MIN_PIN - 1, PinHash.MAX_PIN + 1}) {
            try {
                PinHash.create(length);
                fail("PIN length accepted: " + length);
            } catch (IllegalArgumentException expected) {
            }
        }
        assertFalse(PinHash.verify("abcd", PinHash.create("1234")));
        assertFalse(PinHash.verify(null, PinHash.create("1234")));
        assertFalse(PinHash.verify("1234", null));
        try {
            PinHash.createWithSalt("1234", new byte[3], PinHash.MIN_ITERATIONS);
            fail("short salt accepted");
        } catch (IllegalArgumentException expected) {
        }
    }

    @Test
    public void constantTimeEqualityHelperChecksBytes() {
        byte[] a = "abc".getBytes(StandardCharsets.UTF_8);
        byte[] b = "abc".getBytes(StandardCharsets.UTF_8);
        byte[] c = "abd".getBytes(StandardCharsets.UTF_8);
        assertTrue(PinHash.constantTimeEquals(a, b));
        assertFalse(PinHash.constantTimeEquals(a, c));
        assertFalse(PinHash.constantTimeEquals(a, new byte[2]));
        assertFalse(PinHash.constantTimeEquals(null, a));
        assertFalse(PinHash.constantTimeEquals(a, null));
        assertTrue(PinHash.constantTimeEquals(new byte[0], new byte[0]));
        assertNotNull(Arrays.toString(new byte[0]));
    }

    private static String flipHex(String hex) {
        char c = hex.charAt(hex.length() - 1);
        char next = c == '0' ? '1' : '0';
        return hex.substring(0, hex.length() - 1) + next;
    }
}
