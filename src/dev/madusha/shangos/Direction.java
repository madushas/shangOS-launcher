package dev.madusha.shangos;

/**
 * Horizontal direction arithmetic for a layout that may be mirrored. Logical steps are -1
 * ("back"/previous item) and +1 ("forward"/next item); a physical step is -1 (left) and +1 (right).
 * In a right-to-left layout the two are opposite, so a grid or a rail keeps its logical order while
 * the D-pad keys follow what the viewer sees.
 */
final class Direction {
    private Direction() {}

    /** The physical direction of a logical step: unchanged left-to-right, flipped right-to-left. */
    static int mirror(int logical, boolean rtl) {
        return rtl ? -logical : logical;
    }

    /** The logical step of a physical direction (-1 left, +1 right). Up/Down are not involved. */
    static int logical(int physical, boolean rtl) {
        return rtl ? -physical : physical;
    }
}
