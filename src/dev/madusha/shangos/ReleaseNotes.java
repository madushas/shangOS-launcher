package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure parser for the bundled {@code CHANGELOG.md} shape: {@code ## X.Y.Z} sections with optional
 * titles, dates and other text after the version. Notes are normalised into plain text with the
 * small amount of markdown the changelog uses stripped, so a TV notice can show them readably.
 */
final class ReleaseNotes {
    private ReleaseNotes() {}

    private static final Pattern HEADING =
            Pattern.compile(
                    "^(\\d+\\.\\d+\\.\\d+(?:-[0-9A-Za-z]+(?:\\.[0-9A-Za-z]+)*)?(?:\\+[0-9A-Za-z.-]+)?)"
                            + "(?=$|[\\s:—–(])");
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]+)\\]\\([^)]*\\)");

    /**
     * The normalised notes for {@code version}, or an empty string when the changelog has no
     * section for it (including an empty or malformed changelog). Never throws.
     */
    static String notesFor(String changelog, String version) {
        if (changelog == null || version == null) return "";
        String wanted = version.trim();
        if (wanted.isEmpty()) return "";
        String text = changelog.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = text.split("\n", -1);
        int start = -1;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (!isHeading(line)) continue;
            String rest = line.substring(2).trim();
            Matcher m = HEADING.matcher(rest);
            if (m.find() && wanted.equals(m.group(1))) {
                start = i + 1;
                break;
            }
        }
        if (start < 0) return "";
        List<String> out = new ArrayList<>();
        boolean lastBlank = true;
        for (int i = start; i < lines.length; i++) {
            String line = lines[i];
            if (isHeading(line)) break;
            String normal = normalise(line);
            if (normal.isEmpty()) {
                if (!lastBlank && !out.isEmpty()) out.add("");
                lastBlank = true;
            } else {
                if (!out.isEmpty() && lastBlank && !out.get(out.size() - 1).isEmpty()) out.add("");
                out.add(normal);
                lastBlank = false;
            }
        }
        while (!out.isEmpty() && out.get(out.size() - 1).isEmpty()) out.remove(out.size() - 1);
        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < out.size(); i++) {
            if (i > 0) joined.append('\n');
            joined.append(out.get(i));
        }
        return joined.toString();
    }

    /**
     * True when a known previous version differs from the current one: empty {@code lastSeen} and
     * an unchanged version are false; a different non-empty pair is true.
     */
    static boolean shouldShow(String lastSeen, String current) {
        if (lastSeen == null || current == null) return false;
        String seen = lastSeen.trim(), now = current.trim();
        return !seen.isEmpty() && !now.isEmpty() && !seen.equals(now);
    }

    static final int AUTO_NONE = 0, AUTO_RECORD = 1, AUTO_SHOW = 2;

    /**
     * Pure startup decision for What's new:
     * <ul>
     *   <li>No current version: nothing.
     *   <li>Empty {@code lastSeen} on a genuinely fresh install (no prior prefs state): record the
     *       current version silently, never show.
     *   <li>Empty {@code lastSeen} on an existing install (a version without the key upgrading): show
     *       once when Home is showing, setup is not auto-showing and no overlay is open.
     *   <li>Known {@code lastSeen}: show only when it differs from the current version and the same
     *       Home/setup/overlay conditions hold; otherwise nothing.
     * </ul>
     */
    static int autoAction(
            String lastSeen,
            String current,
            boolean hadPriorState,
            boolean setupShowing,
            boolean onHome,
            boolean overlayOpen) {
        if (current == null || current.trim().isEmpty()) return AUTO_NONE;
        String seen = lastSeen == null ? "" : lastSeen.trim();
        if (seen.isEmpty()) {
            if (!hadPriorState) return AUTO_RECORD;
        } else if (!shouldShow(seen, current)) {
            return AUTO_NONE;
        }
        return !setupShowing && onHome && !overlayOpen ? AUTO_SHOW : AUTO_NONE;
    }

    private static boolean isHeading(String line) {
        return line != null
                && line.startsWith("##")
                && line.length() > 2
                && Character.isWhitespace(line.charAt(2));
    }

    /** Strips markdown emphasis, links and heading/bullet marks enough to read on a TV. */
    private static String normalise(String raw) {
        String line = raw == null ? "" : raw.trim();
        if (line.isEmpty()) return "";
        if (line.startsWith("- ") || line.startsWith("* ") || line.startsWith("+ ")) {
            line = "• " + line.substring(2).trim();
        }
        if (line.startsWith("#")) {
            int i = 0;
            while (i < line.length() && line.charAt(i) == '#') i++;
            line = line.substring(i).trim();
        }
        if (line.equals("---") || line.equals("***") || line.equals("___")) return "";
        String previous;
        do {
            previous = line;
            line = LINK.matcher(line).replaceAll("$1");
        } while (!line.equals(previous));
        line = line.replace("**", "").replace("__", "").replace("`", "");
        line = line.replace("\t", " ").trim();
        return line;
    }
}
