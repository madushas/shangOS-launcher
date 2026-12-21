package dev.madusha.shangos;

/**
 * Pure PIN-entry rules for the on-screen {@link PinPad}: a PIN is 4 to 8 numeric digits, the
 * confirmation must match, and the masked display never contains the digits entered. Kept free of
 * Android classes so it is unit tested.
 */
final class PinRules {
    private PinRules() {}

    static final int MIN_PIN = 4;
    static final int MAX_PIN = 8;

    static boolean validLength(int length) {
        return length >= MIN_PIN && length <= MAX_PIN;
    }

    /** True for a 4 to 8 digit numeric PIN; null, empty, short, long or non-digits fail. */
    static boolean validPin(String pin) {
        if (pin == null || !validLength(pin.length())) return false;
        for (int i = 0; i < pin.length(); i++) {
            char c = pin.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    /** True when both entries are valid PINs and equal. */
    static boolean confirmMatches(String first, String second) {
        return validPin(first) && first.equals(second);
    }

    /** Masked dots for {@code digits} entered digits; empty when none. */
    static String mask(int digits) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < Math.max(0, digits); i++) {
            if (i > 0) out.append(' ');
            out.append('\u2022');
        }
        return out.toString();
    }

    /** Honest cooldown message for {@code seconds} remaining (at least one). */
    static String throttleMessage(long seconds) {
        return "Too many tries. Wait " + Math.max(1L, seconds) + "s.";
    }
}
