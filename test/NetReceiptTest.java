package dev.madusha.shangos;

import static org.junit.Assert.*;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import org.junit.Test;

public class NetReceiptTest {
    private static final Words W = TestStrings.words();
    @Test
    public void ringIsNewestFirstBoundedAndAggregatesContinue() {
        NetReceipt r = new NetReceipt();
        for (int i = 0; i < 40; i++)
            r.record("example.com", NetReceipt.Kind.IMAGE, NetReceipt.Outcome.SUCCESS, 1000L + i);
        assertEquals(NetReceipt.MAX_ENTRIES, r.size());
        List<NetReceipt.Entry> entries = r.entries();
        assertEquals(1039L, entries.get(0).time);
        assertEquals(1039 - NetReceipt.MAX_ENTRIES + 1, entries.get(entries.size() - 1).time);
        assertEquals(40, r.count("example.com", NetReceipt.Kind.IMAGE, NetReceipt.Outcome.SUCCESS));
        assertTrue(r.summary(W).contains("30"));
        r.clear();
        assertEquals(0, r.size());
        assertEquals(0, r.count("example.com", NetReceipt.Kind.IMAGE, NetReceipt.Outcome.SUCCESS));
        assertEquals("No activity yet", r.summary(W));
    }

    @Test
    public void hostOnlyStripsEverythingButTheHostnameAndCapsLength() {
        assertEquals(
                "example.com",
                NetReceipt.hostOnly(
                        "HTTPS://User:Pass" + "@" + "Example.COM:8443/secret/path?token=abc#x"));
        assertEquals("example.com", NetReceipt.hostOnly("example.com/a?b=c"));
        assertEquals("[2001:db8::1]", NetReceipt.hostOnly("[2001:db8::1]:443/x"));
        assertEquals("", NetReceipt.hostOnly("bad host\nview"));
        assertEquals("", NetReceipt.hostOnly(null));
        String longHost = "a".repeat(200);
        assertEquals(NetReceipt.MAX_HOST, NetReceipt.hostOnly(longHost).length());
    }

    @Test
    public void recordedUrlNeverStoresPathQueryOrTokens() {
        NetReceipt r = new NetReceipt();
        r.record(
                "https://user:password@example.com/secret?token=abcdef#frag",
                NetReceipt.Kind.JSON,
                NetReceipt.Outcome.ALLOWED,
                1234567890L);
        assertEquals("example.com", r.entries().get(0).host);
        String encoded = r.encode();
        assertFalse(encoded, encoded.contains("secret"));
        assertFalse(encoded, encoded.contains("token"));
        assertFalse(encoded, encoded.contains("password"));
        assertFalse(encoded, encoded.contains("abcdef"));
        assertFalse(encoded, encoded.contains("/"));
        assertFalse(encoded, encoded.contains("?"));
        NetReceipt parsed = NetReceipt.parse(encoded);
        assertEquals(1, parsed.size());
        assertEquals(r.entries().get(0), parsed.entries().get(0));
        assertEquals(
                1, parsed.count("example.com", NetReceipt.Kind.JSON, NetReceipt.Outcome.ALLOWED));
    }

    @Test
    public void outcomesKindsAndLabelsRoundTrip() {
        NetReceipt r = new NetReceipt();
        r.record("a.example", NetReceipt.Kind.IMAGE, NetReceipt.Outcome.ALLOWED, 10);
        r.record("a.example", NetReceipt.Kind.IMAGE, NetReceipt.Outcome.BLOCKED, 11);
        r.record("a.example", NetReceipt.Kind.JSON, NetReceipt.Outcome.SUCCESS, 12);
        r.record("a.example", NetReceipt.Kind.OTHER, NetReceipt.Outcome.FAILURE, 13);
        NetReceipt parsed = NetReceipt.parse(r.encode());
        assertEquals(4, parsed.size());
        assertEquals(1, parsed.count("a.example", NetReceipt.Kind.IMAGE, NetReceipt.Outcome.ALLOWED));
        assertEquals(1, parsed.count("a.example", NetReceipt.Kind.IMAGE, NetReceipt.Outcome.BLOCKED));
        assertEquals(1, parsed.count("a.example", NetReceipt.Kind.JSON, NetReceipt.Outcome.SUCCESS));
        assertEquals(1, parsed.count("a.example", NetReceipt.Kind.OTHER, NetReceipt.Outcome.FAILURE));
        assertEquals("Allowed", NetReceipt.outcomeLabel(W, NetReceipt.Outcome.ALLOWED));
        assertEquals("Blocked", NetReceipt.outcomeLabel(W, NetReceipt.Outcome.BLOCKED));
        assertEquals("Succeeded", NetReceipt.outcomeLabel(W, NetReceipt.Outcome.SUCCESS));
        assertEquals("Failed", NetReceipt.outcomeLabel(W, NetReceipt.Outcome.FAILURE));
    }

    @Test
    public void malformedOversizeAndUnknownInputFallsBackToEmptyWithoutThrowing() {
        for (String bad :
                new String[] {
                    "garbage",
                    "r1\n",
                    "r1\ne\tnope\tIMAGE\tALLOWED\texample.com",
                    "r1\ne\t10\tBOGUS\tALLOWED\texample.com",
                    "r1\ne\t10\tIMAGE\tBOGUS\texample.com",
                    "r1\ne\t10\tIMAGE\tALLOWED\t%ZZ",
                    "r1\ne\t10\tIMAGE\tALLOWED\t%3a",
                    "r1\ne\t10\tIMAGE\tALLOWED\t%3A",
                    "r1\ne\t10\tIMAGE\tALLOWED\texample%2Ecom",
                    "r1\ne\t10\tIMAGE\tALLOWED\tEXAMPLE.com",
                    "r1\ne\t010\tIMAGE\tALLOWED\texample.com",
                    "r1\ne\t-1\tIMAGE\tALLOWED\texample.com",
                    "r1\ne\t999999999999999999\tIMAGE\tALLOWED\texample.com",
                    "r1\nc\t0\tIMAGE\tALLOWED\texample.com",
                    "r1\nc\t1\tIMAGE\tALLOWED\texample.com\nc\t2\tIMAGE\tALLOWED\texample.com",
                    "r1\nx\t10\tIMAGE\tALLOWED\texample.com",
                    "r1" + "x".repeat(NetReceipt.MAX_ENCODED)
                }) {
            NetReceipt parsed = NetReceipt.parse(bad);
            assertEquals(bad.length() > 100 ? "oversize" : bad, 0, parsed.size());
            assertEquals("No activity yet", parsed.summary(W));
        }
        assertNotNull(NetReceipt.parse(null));
        assertNotNull(NetReceipt.parse(""));
        // More entries than the cap in stored text is rejected rather than truncated.
        StringBuilder many = new StringBuilder("r1");
        for (int i = 0; i < NetReceipt.MAX_ENTRIES + 1; i++)
            many.append("\ne\t").append(i).append("\tIMAGE\tALLOWED\texample.com");
        assertEquals(0, NetReceipt.parse(many.toString()).size());
    }

    @Test
    public void aggregateKeysAreBoundedAndEncodingStaysCanonical() {
        NetReceipt r = new NetReceipt();
        for (int i = 0; i < 100; i++)
            r.record("h" + i + ".example", NetReceipt.Kind.IMAGE, NetReceipt.Outcome.SUCCESS, i);
        String encoded = r.encode();
        int countLines = 0;
        for (String line : encoded.split("\n")) if (line.startsWith("c\t")) countLines++;
        assertTrue(countLines <= NetReceipt.MAX_AGGREGATES);
        NetReceipt parsed = NetReceipt.parse(encoded);
        assertEquals(NetReceipt.MAX_ENTRIES, parsed.size());
        assertEquals(
                countLines,
                parsed.encode().split("\n").length - 1 - NetReceipt.MAX_ENTRIES);
        assertEquals(encoded, parsed.encode());
        assertEquals(NetReceipt.MAX_HOST, NetReceipt.hostOnly("b".repeat(200)).length());
    }

    private static String maxHost(int index) {
        String suffix = Integer.toString(index);
        StringBuilder host = new StringBuilder(NetReceipt.MAX_HOST);
        for (int i = 0; i < NetReceipt.MAX_HOST - suffix.length(); i++)
            host.append(i % 2 == 0 ? ':' : 'a');
        return host.append(suffix).toString();
    }

    @Test
    public void worstCaseEncodingFitsTheParseCapAndRoundTrips() {
        NetReceipt r = new NetReceipt();
        NetReceipt.Kind[] kinds = NetReceipt.Kind.values();
        NetReceipt.Outcome[] outcomes = NetReceipt.Outcome.values();
        for (int i = 0; i < 16; i++)
            for (int k = 0; k < kinds.length; k++)
                for (int o = 0; o < outcomes.length; o++)
                    if (k < 2 || i == 0) r.record(maxHost(i), kinds[k], outcomes[o],
                            NetReceipt.MAX_TIME);
        for (int i = 0; i < NetReceipt.MAX_ENTRIES; i++)
            r.record(maxHost(0), NetReceipt.Kind.IMAGE, NetReceipt.Outcome.FAILURE,
                    NetReceipt.MAX_TIME);
        String encoded = r.encode();
        assertTrue("encoded " + encoded.length(), encoded.length() <= NetReceipt.MAX_ENCODED);
        NetReceipt parsed = NetReceipt.parse(encoded);
        assertEquals(NetReceipt.MAX_ENTRIES, parsed.size());
        assertEquals(encoded, parsed.encode());
        assertEquals(NetReceipt.MAX_ENTRIES,
                parsed.count(maxHost(0), NetReceipt.Kind.IMAGE, NetReceipt.Outcome.FAILURE));
        int aggregates = 0;
        for (String line : encoded.split("\n")) if (line.startsWith("c\t")) aggregates++;
        assertTrue("aggregates " + aggregates, aggregates <= NetReceipt.MAX_AGGREGATES);
    }

    @Test
    public void colonHeavyUntrustedHostsNeverWipeExistingHistory() {
        NetReceipt r = new NetReceipt();
        r.record("example.com", NetReceipt.Kind.IMAGE, NetReceipt.Outcome.ALLOWED, 1);
        r.record(maxHost(99), NetReceipt.Kind.OTHER, NetReceipt.Outcome.BLOCKED, 2);
        String encoded = r.encode();
        assertTrue(encoded.length() <= NetReceipt.MAX_ENCODED);
        NetReceipt parsed = NetReceipt.parse(encoded);
        assertEquals(2, parsed.size());
        assertEquals(maxHost(99), parsed.entries().get(0).host);
        assertEquals("example.com", parsed.entries().get(1).host);
    }

    @Test
    public void recordingIsThreadSafe() throws Exception {
        final NetReceipt r = new NetReceipt();
        int threads = 8, each = 100;
        CountDownLatch start = new CountDownLatch(1), done = new CountDownLatch(threads);
        for (int t = 0; t < threads; t++) {
            new Thread(
                            () -> {
                                try {
                                    start.await();
                                    for (int i = 0; i < each; i++)
                                        r.record(
                                                "thread.example",
                                                NetReceipt.Kind.JSON,
                                                NetReceipt.Outcome.SUCCESS,
                                                i);
                                } catch (InterruptedException ignored) {
                                } finally {
                                    done.countDown();
                                }
                            })
                    .start();
        }
        start.countDown();
        done.await();
        assertEquals(NetReceipt.MAX_ENTRIES, r.size());
        assertEquals(
                threads * each,
                r.count("thread.example", NetReceipt.Kind.JSON, NetReceipt.Outcome.SUCCESS));
        NetReceipt parsed = NetReceipt.parse(r.encode());
        assertEquals(NetReceipt.MAX_ENTRIES, parsed.size());
        assertEquals(
                threads * each,
                parsed.count("thread.example", NetReceipt.Kind.JSON, NetReceipt.Outcome.SUCCESS));
    }
}
