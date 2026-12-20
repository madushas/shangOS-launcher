package dev.madusha.shangos;

/**
 * Pure code-point limit arithmetic for text prompts: counts Unicode code points (astral pairs are
 * one) and trims a replacement source so the resulting text fits a maximum, honouring the
 * destination range being replaced. Used by the {@code TextPrompt} input filter and unit tested.
 */
final class TextLimit {
    private TextLimit() {}

    /** Visible Unicode code points in {@code text[from, to)}; clamped, null-safe. */
    static int count(CharSequence text, int from, int to) {
        if (text == null) return 0;
        int start = Math.max(0, Math.min(from, text.length()));
        int end = Math.max(start, Math.min(to, text.length()));
        int n = 0;
        for (int i = start; i < end; ) {
            int cp = Character.codePointAt(text, i);
            i += Character.charCount(cp);
            n++;
        }
        return n;
    }

    /**
     * Returns null when {@code source[start, end)}, inserted in place of {@code dest[dstart,
     * dend)}, already fits {@code max} code points (so the input filter keeps the original source);
     * returns a possibly shortened slice when it must be trimmed, or "" when no code points fit.
     */
    static CharSequence limit(
            CharSequence source,
            int start,
            int end,
            CharSequence dest,
            int dstart,
            int dend,
            int max) {
        if (source == null) source = "";
        int sStart = Math.max(0, Math.min(start, source.length()));
        int sEnd = Math.max(sStart, Math.min(end, source.length()));
        if (dest == null) dest = "";
        int dStart = Math.max(0, Math.min(dstart, dest.length()));
        int dEnd = Math.max(dStart, Math.min(dend, dest.length()));
        int before = count(dest, 0, dStart);
        int after = count(dest, dEnd, dest.length());
        int room = max - before - after;
        if (room <= 0) return "";
        if (count(source, sStart, sEnd) <= room) return null;
        int cut = sStart;
        int seen = 0;
        while (cut < sEnd && seen < room) {
            int cp = Character.codePointAt(source, cut);
            cut += Character.charCount(cp);
            seen++;
        }
        return source.subSequence(sStart, cut);
    }
}
