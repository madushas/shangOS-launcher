package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TileShapeTest {
    @Test
    public void idsLabelsAndDefaultAreStable() {
        assertEquals("soft", TileShape.SOFT.id);
        assertEquals("standard", TileShape.STANDARD.id);
        assertEquals("squircle", TileShape.SQUIRCLE.id);
        assertEquals("Soft", TileShape.SOFT.label);
        assertEquals("Standard", TileShape.STANDARD.label);
        assertEquals("Squircle", TileShape.SQUIRCLE.label);
        assertEquals(TileShape.STANDARD, TileShape.from(null));
        assertEquals(TileShape.STANDARD, TileShape.from("nonsense"));
        assertEquals("standard", TileShape.normalize("nonsense"));
        assertEquals(TileShape.SQUIRCLE, TileShape.from("squircle"));
        assertEquals(2, TileShape.index("squircle"));
        assertEquals("squircle", TileShape.key(2));
        assertEquals("standard", TileShape.key(9));
        assertEquals("Standard", TileShape.label("bogus"));
        String[] labels = TileShape.labels();
        assertEquals(3, labels.length);
        assertEquals("Soft", labels[0]);
        assertEquals("Standard", labels[1]);
        assertEquals("Squircle", labels[2]);
        // A fresh process uses the original Standard geometry.
        assertEquals(TileShape.STANDARD, TileShape.current());
    }

    @Test
    public void standardKeepsTheOriginalRadiusExactly() {
        assertEquals(1f, TileShape.STANDARD.factor, 0f);
        assertEquals(24, TileShape.STANDARD.radius(24));
        assertEquals(12, TileShape.STANDARD.radius(12));
        assertEquals(24f, TileShape.STANDARD.radius(Metrics.RADIUS), 0f);
        assertEquals(12f, TileShape.STANDARD.radius(Metrics.CONTENT_RADIUS), 0f);
        assertEquals(24f, TileShape.STANDARD.radius(Metrics.RADIUS, 63f), 0f);
    }

    @Test
    public void softAndSquircleAreRounderAndRoundToWholeUnits() {
        assertTrue(TileShape.SOFT.factor > 1f);
        assertTrue(TileShape.SQUIRCLE.factor > TileShape.SOFT.factor);
        assertEquals(30, TileShape.SOFT.radius(24));
        assertEquals(15, TileShape.SOFT.radius(12));
        assertEquals(33, TileShape.SQUIRCLE.radius(24));
        assertEquals(17, TileShape.SQUIRCLE.radius(12));
        assertEquals(0, TileShape.SOFT.radius(0));
        assertEquals(0, TileShape.SQUIRCLE.radius(-5));
    }

    @Test
    public void radiusNeverExceedsHalfTheShorterTileSide() {
        String[] sizes = {Metrics.COMPACT, Metrics.COMFORTABLE, Metrics.COZY};
        try {
            for (String size : sizes) {
                Metrics.apply(size);
                float minSide = Math.min(Metrics.tileW, Metrics.tileH);
                for (TileShape shape : TileShape.values()) {
                    for (float base : new float[] {Metrics.RADIUS, Metrics.CONTENT_RADIUS}) {
                        float r = shape.radius(base);
                        assertTrue(shape + " " + r + " wider than " + minSide / 2f, r <= minSide / 2f);
                        float clamped = shape.radius(base, minSide);
                        assertTrue(clamped >= 0f);
                        assertTrue(clamped <= minSide / 2f);
                    }
                    assertEquals(
                            shape.radius(Metrics.RADIUS) <= minSide / 2f
                                    ? shape.radius(Metrics.RADIUS)
                                    : minSide / 2f,
                            shape.radius(Metrics.RADIUS, minSide),
                            0f);
                }
            }
        } finally {
            Metrics.apply(Metrics.COMFORTABLE);
        }
    }

    @Test
    public void radiusIsClampedToHalfTheShorterSide() {
        assertEquals(20f, TileShape.SQUIRCLE.radius(Metrics.RADIUS, 40f), 0f);
        assertEquals(10f, TileShape.SQUIRCLE.radius(Metrics.RADIUS, 20f), 0f);
        assertEquals(8f, TileShape.SQUIRCLE.radius(Metrics.CONTENT_RADIUS, 16f), 0f);
        assertEquals(25f, TileShape.SOFT.radius(Metrics.RADIUS, 50f), 0f);
        assertEquals(20f, TileShape.STANDARD.radius(Metrics.RADIUS, 40f), 0f);
        assertEquals(24f, TileShape.STANDARD.radius(Metrics.RADIUS, 0f), 0f);
    }

    @Test
    public void applyUpdatesTheCurrentShapeAndFallsBackSafely() {
        try {
            TileShape.apply("squircle");
            assertEquals(TileShape.SQUIRCLE, TileShape.current());
            assertEquals(33f, TileShape.current().radius(Metrics.RADIUS), 0f);
            TileShape.apply("soft");
            assertEquals(TileShape.SOFT, TileShape.current());
            TileShape.apply("bogus");
            assertEquals(TileShape.STANDARD, TileShape.current());
            TileShape.apply(null);
            assertEquals(TileShape.STANDARD, TileShape.current());
        } finally {
            TileShape.apply(TileShape.STANDARD.id);
        }
    }
}
