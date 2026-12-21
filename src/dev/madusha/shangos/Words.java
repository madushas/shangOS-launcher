package dev.madusha.shangos;

/**
 * Resource lookup for pure-logic classes: stable string/plural resource names resolved through the
 * generated {@link StringTable}. Android code passes a {@link Ui} (or {@link Ui#words}); pure unit
 * tests pass a lookup backed by {@code TestStrings}.
 */
interface Words {
    String stringName(String name, Object... args);

    String pluralName(String name, int quantity, Object... args);
}
