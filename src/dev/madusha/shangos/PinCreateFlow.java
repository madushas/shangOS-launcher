package dev.madusha.shangos;

/**
 * Pure state machine for PinPad's create-then-confirm flow: the first valid PIN moves to
 * confirmation, the matching second entry produces MATCH and restarts, a mismatch produces
 * MISMATCH and restarts at the first entry, and invalid entries never advance. Kept free of
 * Android classes so the transitions are unit tested.
 */
final class PinCreateFlow {
    enum Result {
        INVALID,
        NEXT,
        MATCH,
        MISMATCH
    }

    private String first;
    private boolean confirming;

    boolean confirming() {
        return confirming;
    }

    void reset() {
        first = null;
        confirming = false;
    }

    Result submit(String entry) {
        if (!PinRules.validPin(entry)) return Result.INVALID;
        if (!confirming) {
            first = entry;
            confirming = true;
            return Result.NEXT;
        }
        String original = first;
        reset();
        return PinRules.confirmMatches(original, entry) ? Result.MATCH : Result.MISMATCH;
    }
}
