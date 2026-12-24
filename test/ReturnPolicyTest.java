package dev.madusha.shangos;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** {@link ReturnPolicy}: when a Home press may reuse the built page. */
public class ReturnPolicyTest {
    @Test
    public void returningToABuiltHomeReusesIt() {
        assertTrue(ReturnPolicy.reuse(false, "home", true));
    }

    @Test
    public void homeOnHomeRebuildsToParkTheWidgets() {
        assertFalse(ReturnPolicy.reuse(true, "home", true));
    }

    @Test
    public void anotherPageIsBuiltWhenHomeIsAsked() {
        assertFalse(ReturnPolicy.reuse(false, "apps", true));
        assertFalse(ReturnPolicy.reuse(false, "settings", true));
    }

    @Test
    public void nothingBuiltMeansABuild() {
        assertFalse(ReturnPolicy.reuse(false, "home", false));
    }
}
