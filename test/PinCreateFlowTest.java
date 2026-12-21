package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

public class PinCreateFlowTest {
    @Test
    public void createThenConfirmTransitionsAndRestartsOnMismatch() {
        PinCreateFlow flow = new PinCreateFlow();
        assertFalse(flow.confirming());
        assertEquals(PinCreateFlow.Result.INVALID, flow.submit("123"));
        assertEquals(PinCreateFlow.Result.INVALID, flow.submit("abcd"));
        assertFalse(flow.confirming());
        assertEquals(PinCreateFlow.Result.NEXT, flow.submit("1234"));
        assertTrue(flow.confirming());
        assertEquals(PinCreateFlow.Result.MISMATCH, flow.submit("1235"));
        assertFalse(flow.confirming());
        // A mismatch restarts at the first entry; the old first PIN is not reused.
        assertEquals(PinCreateFlow.Result.NEXT, flow.submit("5678"));
        assertTrue(flow.confirming());
        assertEquals(PinCreateFlow.Result.MATCH, flow.submit("5678"));
        assertFalse(flow.confirming());
        // After MATCH another create cycle starts cleanly.
        assertEquals(PinCreateFlow.Result.NEXT, flow.submit("00000000"));
        assertTrue(flow.confirming());
        assertEquals(PinCreateFlow.Result.MATCH, flow.submit("00000000"));
    }

    @Test
    public void resetDropsHalfEnteredConfirmation() {
        PinCreateFlow flow = new PinCreateFlow();
        assertEquals(PinCreateFlow.Result.NEXT, flow.submit("2468"));
        assertTrue(flow.confirming());
        flow.reset();
        assertFalse(flow.confirming());
        assertEquals(PinCreateFlow.Result.NEXT, flow.submit("1357"));
        assertTrue(flow.confirming());
        assertEquals(PinCreateFlow.Result.MATCH, flow.submit("1357"));
    }
}
