package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import dev.madusha.shangos.Hardware.Tier;

import java.util.Locale;

import org.junit.Test;

public class HardwareTest {
    private static final long GB = 1L << 30;

    @Test
    public void theMeasuredStickIsLight() {
        // onn Full HD Streaming Device: MemTotal 1,483,088 kB, 32-bit userspace, 4 cores
        assertEquals(Tier.LIGHT, Hardware.classify(1_483_088L * 1024, 4, false, false));
    }

    @Test
    public void theSystemsLowRamFlagAlwaysWins() {
        assertEquals(Tier.LIGHT, Hardware.classify(8 * GB, 8, true, true));
    }

    @Test
    public void under1p5GbIsLightEvenIf64Bit() {
        assertEquals(Tier.LIGHT, Hardware.classify(GB, 4, true, false));
    }

    @Test
    public void twoGbIs64BitBalancedButThirtyTwoBitBalancedOnlyFrom2Gb() {
        assertEquals(Tier.BALANCED, Hardware.classify(2 * GB, 4, true, false));
        assertEquals(Tier.BALANCED, Hardware.classify(2 * GB, 4, false, false));
        assertEquals(Tier.LIGHT, Hardware.classify(2 * GB - 1, 4, false, false));
        assertEquals(Tier.BALANCED, Hardware.classify(2 * GB - 1, 4, true, false));
    }

    @Test
    public void threeGbFastEnoughAnd64BitIsQuality() {
        assertEquals(Tier.QUALITY, Hardware.classify(3 * GB, 4, true, false));
        assertEquals(
                "a 32-bit process never reaches Quality",
                Tier.BALANCED,
                Hardware.classify(4 * GB, 8, false, false));
        assertEquals("too few cores", Tier.BALANCED, Hardware.classify(4 * GB, 2, true, false));
    }

    @Test
    public void onlyLightStaysStill() {
        assertFalse(Tier.LIGHT.animates());
        assertTrue(Tier.BALANCED.animates() && Tier.QUALITY.animates());
        assertEquals(0, Tier.LIGHT.idleLimitMillis());
        assertTrue(Tier.QUALITY.idleLimitMillis() > Tier.BALANCED.idleLimitMillis());
    }

    @Test
    public void describeUsesDotDecimalRegardlessOfSystemLocaleAndLocalizedWords() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            assertEquals(
                    "1.4 GB memory, 32-bit, 2 cores",
                    Hardware.describe(TestStrings.words(), (long) (1.4 * GB), false, 2));
            assertEquals(
                    "1.4 GB memory, 64-bit, 4 cores",
                    Hardware.describe(TestStrings.words(), (long) (1.4 * GB), true, 4));
        } finally {
            Locale.setDefault(previous);
        }
        Words pseudo =
                new Words() {
                    @Override
                    public String stringName(String name, Object... args) {
                        if ("hardware_describe".equals(name))
                            return "["
                                    + args[0]
                                    + "] GB memory, "
                                    + args[1]
                                    + ", "
                                    + args[2]
                                    + " cores-pseudo";
                        if ("hardware_arch_64".equals(name)) return "64-bit-pseudo";
                        return TestStrings.words().stringName(name, args);
                    }

                    @Override
                    public String pluralName(String name, int quantity, Object... args) {
                        return TestStrings.words().pluralName(name, quantity, args);
                    }
                };
        assertEquals(
                "[1.4] GB memory, 64-bit-pseudo, 4 cores-pseudo",
                Hardware.describe(pseudo, (long) (1.4 * GB), true, 4));
    }
}
