package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

public class PinRulesTest {
    @Test
    public void pinMustBeFourToEightDigits() {
        assertEquals(4, PinRules.MIN_PIN);
        assertEquals(8, PinRules.MAX_PIN);
        for (String pin : new String[] {"1234", "00000000", "48291630"}) assertTrue(pin, PinRules.validPin(pin));
        for (String pin : new String[] {null, "", "123", "123456789", "12a4", " 1234", "-1234", "１２３４"})
            assertFalse(String.valueOf(pin), PinRules.validPin(pin));
        assertFalse(PinRules.validLength(3));
        assertTrue(PinRules.validLength(4));
        assertTrue(PinRules.validLength(8));
        assertFalse(PinRules.validLength(9));
    }

    @Test
    public void confirmationMatchAndMaskAndThrottleMessage() {
        assertTrue(PinRules.confirmMatches("1234", "1234"));
        assertFalse(PinRules.confirmMatches("1234", "1235"));
        assertFalse(PinRules.confirmMatches("123", "123"));
        assertFalse(PinRules.confirmMatches(null, null));
        assertEquals("", PinRules.mask(0));
        assertEquals("\u2022", PinRules.mask(1));
        assertEquals("\u2022 \u2022 \u2022", PinRules.mask(3));
        assertFalse(PinRules.mask(4).contains("1"));
        assertEquals(
                "Too many tries. Wait 30s.",
                String.format(java.util.Locale.ROOT, TestStrings.get("pin_throttle_message"), 30));
        assertEquals(
                "Too many tries. Wait 1s.",
                String.format(java.util.Locale.ROOT, TestStrings.get("pin_throttle_message"), 1));
        assertEquals(1L, PinRules.throttleSeconds(0));
        assertEquals(1L, PinRules.throttleSeconds(-5));
        assertEquals(1L, PinRules.throttleSeconds(1));
        assertEquals(30L, PinRules.throttleSeconds(30));
    }
}
