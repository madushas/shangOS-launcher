package dev.madusha.shangos;

import static org.junit.Assert.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.Test;

public class ReleaseNotesTest {
    private static final String SAMPLE =
            "# Changelog\n"
                    + "\n"
                    + "## 0.9.1: Keep & Shine\n"
                    + "Short opening \u2014 verified `off-device` **today**.\n"
                    + "- **Look.** A new thing with `code` and a [link](https://example.com/x).\n"
                    + "  continued on the next line.\n"
                    + "\n"
                    + "- Fixed a bug.\n"
                    + "\n"
                    + "## 0.8.4: a second Home, Content first\n"
                    + "Verified off-device: `test/run.sh` (271 tests).\n"
                    + "- **Home style.** Two ways.\n"
                    + "\n"
                    + "## 1.2.3 \u2014 2026-12-20 (build): dated heading\n"
                    + "Dated body.\n"
                    + "## NotAVersion: ignored heading\n"
                    + "This is not in any version.\n"
                    + "## 2.0.0-rc.1: pre-release\n"
                    + "RC body.\n";

    @Test
    public void parsesCurrentAndOldSectionsAndNormalisesMarkdown() {
        String current = ReleaseNotes.notesFor(SAMPLE, "0.9.1");
        assertEquals(
                "Short opening \u2014 verified off-device today.\n"
                        + "\u2022 Look. A new thing with code and a link.\n"
                        + "continued on the next line.\n\n"
                        + "\u2022 Fixed a bug.",
                current);
        assertFalse(current.contains("**"));
        assertFalse(current.contains("`"));
        assertFalse(current.contains("https://"));
        String old = ReleaseNotes.notesFor(SAMPLE, "0.8.4");
        assertTrue(old.contains("Two ways."));
        assertFalse("must stop at the next heading", old.contains("Dated body"));
        assertEquals("Dated body.", ReleaseNotes.notesFor(SAMPLE, "1.2.3"));
        assertEquals("RC body.", ReleaseNotes.notesFor(SAMPLE, "2.0.0-rc.1"));
    }

    @Test
    public void handlesCrlfEmptyMalformedAndMissingSectionsWithoutThrowing() {
        String crlf =
                "## 0.8.4: title\r\n"
                        + "line one\r\n"
                        + "- **bullet** `x`\r\n"
                        + "\r\n"
                        + "## 0.8.3\r\n"
                        + "older\r\n";
        assertEquals(
                "line one\n\u2022 bullet x",
                ReleaseNotes.notesFor(crlf, "0.8.4"));
        assertEquals("older", ReleaseNotes.notesFor(crlf, "0.8.3"));
        assertEquals("", ReleaseNotes.notesFor(crlf, "9.9.9"));
        assertEquals("", ReleaseNotes.notesFor("", "0.8.4"));
        assertEquals("", ReleaseNotes.notesFor(null, "0.8.4"));
        assertEquals("", ReleaseNotes.notesFor(crlf, null));
        assertEquals("", ReleaseNotes.notesFor(crlf, ""));
        assertEquals("", ReleaseNotes.notesFor("## 0.8.4\n", "0.8.4"));
        assertEquals("", ReleaseNotes.notesFor("garbage\n## not a version\nbody\n", "0.8.4"));
        assertEquals("", ReleaseNotes.notesFor("## 0.8\ntext\n", "0.8"));
        assertEquals("", ReleaseNotes.notesFor("## 0.8.41\nwrong\n", "0.8.4"));
    }

    @Test
    public void shouldShowOnlyOnAChangedKnownVersion() {
        assertFalse(ReleaseNotes.shouldShow("", "0.8.4"));
        assertFalse(ReleaseNotes.shouldShow(null, "0.8.4"));
        assertFalse(ReleaseNotes.shouldShow("0.8.4", ""));
        assertFalse(ReleaseNotes.shouldShow("0.8.4", null));
        assertFalse(ReleaseNotes.shouldShow("0.8.4", "0.8.4"));
        assertFalse(ReleaseNotes.shouldShow(" 0.8.4 ", "0.8.4"));
        assertTrue(ReleaseNotes.shouldShow("0.8.3", "0.8.4"));
        assertTrue(ReleaseNotes.shouldShow("0.8.4", "0.9.1"));
    }

    @Test
    public void realChangelogParsesCurrentVersion() throws Exception {
        String changelog =
                new String(Files.readAllBytes(Paths.get("CHANGELOG.md")), StandardCharsets.UTF_8);
        String notes = ReleaseNotes.notesFor(changelog, "0.8.4");
        assertFalse(notes.isEmpty());
        assertTrue(notes.contains("Home style."));
        assertFalse(notes.contains("**"));
        assertFalse(notes.contains("`"));
        assertEquals("", ReleaseNotes.notesFor(changelog, "99.99.99"));
    }
}
