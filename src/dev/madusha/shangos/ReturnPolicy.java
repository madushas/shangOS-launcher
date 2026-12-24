package dev.madusha.shangos;

/**
 * Whether a Home press can reuse the page already on screen or has to build it again. Coming back
 * from another app to a Home that was never torn down is the common case: the whole view
 * hierarchy, its widgets and their listeners are still there, so only focus and the hero need to
 * catch up. Home pressed on Home is not that case: it parks the widgets and returns to the first
 * app, which the page does by being built again.
 *
 * <p>Pure, so it is unit tested ({@code ReturnPolicyTest}).
 */
final class ReturnPolicy {
    private ReturnPolicy() {}

    /**
     * True when {@link Navigator#homePressed} may just show the page it left: the launcher was not
     * in front (so this is a return, not Home on Home), the page is Home, and its views are built.
     */
    static boolean reuse(boolean inFront, String page, boolean built) {
        return !inFront && built && "home".equals(page);
    }
}
