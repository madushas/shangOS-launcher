package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

public class HomePickTest {
    private static final List<String> ORDER = Arrays.asList("a", "b", "c", "d", "e");
    private static final Set<String> INSTALLED = new HashSet<>(ORDER);

    private static HomePick pick(String... pkgs) {
        HomePick p = new HomePick();
        for (String s : pkgs) p.toggle(s);
        return p;
    }

    @Test
    public void toggleChoosesAndTakesBack() {
        HomePick p = new HomePick();
        assertTrue(p.toggle("a"));
        assertTrue(p.has("a"));
        assertEquals(1, p.count());
        assertFalse(p.toggle("a"));
        assertFalse(p.has("a"));
        assertEquals(0, p.count());
    }

    @Test
    public void picksKeepTheOrderTheyWereChosenIn() {
        assertEquals(Arrays.asList("c", "a", "e"), pick("c", "a", "e").picks());
    }

    @Test
    public void takingOneBackKeepsTheRestInOrder() {
        HomePick p = pick("c", "a", "e");
        p.toggle("a");
        assertEquals(Arrays.asList("c", "e"), p.picks());
    }

    @Test
    public void nothingChosenChangesNothing() {
        AppList.Edit e =
                new HomePick().apply(ORDER, Collections.singleton("d"), INSTALLED, true);
        assertEquals(ORDER, e.order);
        assertEquals(Collections.singleton("d"), e.hidden);
    }

    @Test
    public void chosenAppsComeFirstInTheOrderChosen() {
        AppList.Edit e = pick("d", "b").apply(ORDER, Collections.emptySet(), INSTALLED, false);
        assertEquals(Arrays.asList("d", "b", "a", "c", "e"), e.order);
        assertTrue(e.hidden.isEmpty());
    }

    @Test
    public void aChosenAppThatWasHiddenIsShownAgain() {
        AppList.Edit e = pick("c").apply(ORDER, new HashSet<>(Arrays.asList("c", "e")), INSTALLED, false);
        assertFalse(e.hidden.contains("c"));
        assertTrue(e.hidden.contains("e"));
    }

    @Test
    public void hideRestHidesEveryOtherInstalledApp() {
        AppList.Edit e = pick("b", "a").apply(ORDER, Collections.emptySet(), INSTALLED, true);
        assertEquals(new HashSet<>(Arrays.asList("c", "d", "e")), e.hidden);
        assertEquals(Arrays.asList("b", "a", "c", "d", "e"), e.order);
    }

    @Test
    public void hideRestKeepsEarlierHiddenAppsHidden() {
        AppList.Edit e = pick("a").apply(ORDER, Collections.singleton("zz"), INSTALLED, true);
        assertTrue(e.hidden.contains("zz"));
    }

    @Test
    public void anAppThatIsNotInstalledIsIgnored() {
        AppList.Edit e = pick("gone", "b").apply(ORDER, Collections.emptySet(), INSTALLED, true);
        assertEquals(Arrays.asList("b", "a", "c", "d", "e"), e.order);
        assertFalse(e.order.contains("gone"));
        assertFalse(e.hidden.contains("gone"));
    }

    @Test
    public void theInputsAreNotChanged() {
        Set<String> hidden = new HashSet<>(Arrays.asList("e"));
        List<String> order = new java.util.ArrayList<>(ORDER);
        pick("d").apply(order, hidden, INSTALLED, true);
        assertEquals(ORDER, order);
        assertEquals(Collections.singleton("e"), hidden);
    }

    @Test
    public void everyAppChosenKeepsNothingHidden() {
        AppList.Edit e =
                pick("e", "d", "c", "b", "a").apply(ORDER, Collections.emptySet(), INSTALLED, true);
        assertTrue(e.hidden.isEmpty());
        assertEquals(Arrays.asList("e", "d", "c", "b", "a"), e.order);
    }
}
