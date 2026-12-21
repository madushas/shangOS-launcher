package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RecencyTest {
    private static final long M = 60_000L, H = 60 * M, D = 24 * H;
    private static final Words W = TestStrings.words();

    @Test
    public void describesEachRange() {
        long now = 100 * D;
        assertEquals("Opened just now", Recency.describe(W, now, now - 20_000));
        assertEquals("Opened 1 minute ago", Recency.describe(W, now, now - M));
        assertEquals("Opened 59 minutes ago", Recency.describe(W, now, now - 59 * M));
        assertEquals("Opened 1 hour ago", Recency.describe(W, now, now - H));
        assertEquals("Opened 5 hours ago", Recency.describe(W, now, now - 5 * H - 20 * M));
        assertEquals("Opened yesterday", Recency.describe(W, now, now - 30 * H));
        assertEquals("Opened 3 days ago", Recency.describe(W, now, now - 3 * D));
        assertEquals("Opened over a month ago", Recency.describe(W, now, now - 45 * D));
    }

    @Test
    public void neverOpenedAndClockSkew() {
        assertEquals("Not opened from shangOS yet", Recency.describe(W, 1000, 0));
        assertEquals("Opened just now", Recency.describe(W, 1000, 5000)); // the clock moved back
    }

    @Test
    public void readsTheSavedList() {
        String recent = "a.b:1000,c.d:2000,e.f:oops";
        assertEquals(2000, Recency.lastOpened(recent, "c.d"));
        assertEquals(1000, Recency.lastOpened(recent, "a.b"));
        assertEquals(0, Recency.lastOpened(recent, "e.f"));
        assertEquals(0, Recency.lastOpened(recent, "missing"));
        assertEquals(0, Recency.lastOpened("", "a.b"));
        assertEquals(0, Recency.lastOpened(null, "a.b"));
    }

    @Test
    public void aPackageIsNotMatchedByPrefix() {
        assertEquals(0, Recency.lastOpened("com.example.app:5000", "com.example"));
    }

    private static final class RecordingWords implements Words {
        final Words base = TestStrings.words();
        String pluralName;
        int quantity = -1;

        @Override
        public String stringName(String name, Object... args) {
            return base.stringName(name, args);
        }

        @Override
        public String pluralName(String name, int quantity, Object... args) {
            this.pluralName = name;
            this.quantity = quantity;
            return base.pluralName(name, quantity, args);
        }
    }

    @Test
    public void upNextHourPluralQuantityIsWholeHoursNotMinutes() {
        long now = 10 * D;
        RecordingWords w = new RecordingWords();
        assertEquals("2 h ago", Recency.upNextAgo(w, now, now - 125 * M));
        assertEquals("upnext_hour_ago", w.pluralName);
        assertEquals(2, w.quantity);
        assertEquals("1 h ago", Recency.upNextAgo(w, now, now - 60 * M));
        assertEquals(1, w.quantity);
        assertEquals("12 min ago", Recency.upNextAgo(w, now, now - 12 * M));
        assertEquals("upnext_min_ago", w.pluralName);
        assertEquals(12, w.quantity);
        assertEquals("5 days ago", Recency.upNextAgo(w, now, now - 5 * D - 5 * H));
        assertEquals("upnext_days_ago", w.pluralName);
        assertEquals(5, w.quantity);
        assertEquals("Yesterday", Recency.upNextAgo(w, now, now - 30 * H));
        assertEquals("Just now", Recency.upNextAgo(w, now, now - 20_000));
        assertEquals("Opened 2 h ago", Recency.upNextOpened(w, now, now - 125 * M));
        assertEquals("Opened just now", Recency.upNextOpened(w, now, now - 20_000));
        assertEquals("Opened yesterday", Recency.upNextOpened(w, now, now - 30 * H));
    }
}
