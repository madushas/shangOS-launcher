package dev.madusha.shangos;

import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

/** The hero's button must stay inside the hero's own box, and the box must stay above the rows. */
public class HeroFitTest {
    private static final String[] SIZES = {Metrics.COMPACT, Metrics.COMFORTABLE, Metrics.COZY};

    @After
    public void reset() {
        Metrics.apply(Metrics.COMFORTABLE);
        Metrics.screenTextScale(1f);
    }

    @Test
    public void theButtonNeverReachesTheRowsInEitherState() {
        for (String size : SIZES)
            for (float scale : new float[] {1f, 1.12f, 1.25f, 1.4375f})
                for (boolean below : new boolean[] {false, true}) {
                    Metrics.apply(size);
                    Metrics.screenTextScale(scale);
                    for (boolean expanded : new boolean[] {true, false}) {
                        boolean shown = expanded && ContentLayout.fullHeroFits(below);
                        float top = ContentLayout.heroY(below, shown);
                        float button =
                                top + ContentLayout.actionsY(shown) + ContentLayout.buttonH();
                        String at = size + " " + scale + " below=" + below + " expanded=" + expanded;
                        assertTrue(
                                at + " box", button <= top + ContentLayout.heroH(below, shown) + .1f);
                        assertTrue(
                                at + " rows",
                                button <= ContentLayout.appsLabelY(below, expanded) + .1f);
                        assertTrue(at + " top", top >= ContentLayout.HERO_TOP_MIN);
                    }
                }
    }
}
