package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class StageMathTest {
    private static final int[][] COMMON = {
        {1280, 720},
        {1920, 1080},
        {3840, 2160},
        {2560, 1080},
        {3440, 1440},
        {1024, 768},
        {1280, 960},
        {1280, 1024},
        {1280, 800},
        {1920, 1200},
        {2400, 1080},
        {1366, 768},
        {1919, 1079},
        {1001, 999},
        {800, 600},
        {1080, 1920},
        {3840, 1080}
    };

    private static String label(int w, int h) {
        return w + "x" + h;
    }

    private static void assertSane(StageMath.Stage s, String label) {
        assertTrue(label, s.scale > 0 && !Float.isInfinite(s.scale) && !Float.isNaN(s.scale));
        assertTrue(label, !Float.isInfinite(s.density) && !Float.isNaN(s.density));
        assertTrue(label, s.density > 0);
        assertTrue(label, s.width >= StageMath.BASE_W - 1e-3f);
        assertTrue(label, s.height >= StageMath.BASE_H - 1e-3f);
        assertTrue(label, s.baseLeft >= 0 && !Float.isNaN(s.baseLeft));
        assertTrue(label, s.baseTop >= 0 && !Float.isNaN(s.baseTop));
        assertTrue(label, !Float.isNaN(s.density) && s.density > 0);
    }

    @Test
    public void sixteenByNineIsExactlyTodaysLayout() {
        for (int[] size : new int[][] {{640, 360}, {1280, 720}, {1920, 1080}, {3840, 2160}}) {
            int w = size[0], h = size[1];
            StageMath.Stage s = StageMath.compute(w, h, 1.33125f);
            String label = label(w, h);
            // The unit Screen/Ui have always used: the built screen width / 960.
            assertEquals(label, w / 960f, s.scale, 1e-4f);
            assertEquals(label, StageMath.BASE_W, s.width, 1e-3f);
            assertEquals(label, StageMath.BASE_H, s.height, 1e-3f);
            assertEquals(label, 0f, s.baseLeft, 1e-3f);
            assertEquals(label, 0f, s.baseTop, 1e-3f);
            assertFalse(label, s.isWide());
            assertFalse(label, s.isNarrow());
            assertTrue(label, s.safeInsets().isZero());
        }
    }

    @Test
    public void sixteenByNineFillsTheDisplayWithTheBaseRect() {
        for (int[] size : new int[][] {{1280, 720}, {1920, 1080}, {3840, 2160}}) {
            int w = size[0], h = size[1];
            StageMath.Stage s = StageMath.compute(w, h);
            String label = label(w, h);
            assertEquals(label, 0, s.baseLeftPx());
            assertEquals(label, 0, s.baseTopPx());
            assertEquals(label, w, s.baseWidthPx());
            assertEquals(label, h, s.baseHeightPx());
            assertEquals(label, 0, s.stageLeftPx());
            assertEquals(label, 0, s.stageTopPx());
            assertEquals(label, w, s.stageWidthPx());
            assertEquals(label, h, s.stageHeightPx());
        }
    }

    @Test
    public void widerDisplaysKeepFullHeightAndCentreTheBase() {
        StageMath.Stage s = StageMath.compute(2560, 1080);
        assertEquals(2f, s.scale, 1e-5f);
        assertEquals(1280f, s.width, 1e-3f);
        assertEquals(540f, s.height, 1e-3f);
        assertEquals(160f, s.baseLeft, 1e-3f);
        assertEquals(0f, s.baseTop, 1e-3f);
        assertTrue(s.isWide());
        assertFalse(s.isNarrow());
        StageMath.Insets in = s.safeInsets();
        assertEquals(160f, in.left, 1e-3f);
        assertEquals(160f, in.right, 1e-3f);
        assertEquals(0f, in.top, 1e-3f);
        assertEquals(0f, in.bottom, 1e-3f);
        // The full 960 x 540 base is on screen, centred: 320 px .. 2240 px of 2560.
        assertEquals(320, s.baseLeftPx());
        assertEquals(1920, s.baseWidthPx());
        assertEquals(2240, s.baseLeftPx() + s.baseWidthPx());

        StageMath.Stage ultra = StageMath.compute(3440, 1440);
        assertEquals(1440 / 540f, ultra.scale, 1e-4f);
        assertEquals(1290f, ultra.width, 1e-2f);
        assertEquals(165f, ultra.baseLeft, 1e-2f);
        assertEquals(540f, ultra.height, 1e-2f);
        assertTrue(ultra.isWide());
    }

    @Test
    public void narrowerDisplaysKeepFullWidthAndLetterboxTopAndBottom() {
        for (int[] size : new int[][] {{1024, 768}, {1280, 960}}) {
            int w = size[0], h = size[1];
            StageMath.Stage s = StageMath.compute(w, h);
            String label = label(w, h);
            assertEquals(label, 960f, s.width, 1e-3f);
            assertEquals(label, 720f, s.height, 1e-3f);
            assertEquals(label, 0f, s.baseLeft, 1e-3f);
            assertEquals(label, 90f, s.baseTop, 1e-2f);
            assertFalse(label, s.isWide());
            assertTrue(label, s.isNarrow());
            assertEquals(label, 90f, s.safeInsets().top, 1e-2f);
            assertEquals(label, 90f, s.safeInsets().bottom, 1e-2f);
        }
        StageMath.Stage ten = StageMath.compute(1280, 800);
        assertEquals(600f, ten.height, 1e-3f);
        assertEquals(30f, ten.baseTop, 1e-2f);
        assertTrue(ten.isNarrow());
        // 4:3: the base is 576 px tall, from 96 px to 672 px, inside 768.
        StageMath.Stage fourThree = StageMath.compute(1024, 768);
        assertEquals(96, fourThree.baseTopPx());
        assertEquals(576, fourThree.baseHeightPx());
        assertEquals(672, fourThree.baseTopPx() + fourThree.baseHeightPx());
    }

    @Test
    public void fiveByFourAndTwentyByNineGetTheirBands() {
        StageMath.Stage fiveFour = StageMath.compute(1280, 1024);
        assertEquals(960f, fiveFour.width, 1e-3f);
        assertEquals(768f, fiveFour.height, 1e-3f);
        assertEquals(114f, fiveFour.baseTop, 1e-2f);
        assertTrue(fiveFour.isNarrow());
        assertFalse(fiveFour.isWide());
        assertEquals(152, fiveFour.baseTopPx());

        StageMath.Stage twentyNine = StageMath.compute(2400, 1080);
        assertEquals(1200f, twentyNine.width, 1e-3f);
        assertEquals(540f, twentyNine.height, 1e-3f);
        assertEquals(120f, twentyNine.baseLeft, 1e-3f);
        assertTrue(twentyNine.isWide());
        assertFalse(twentyNine.isNarrow());
        assertEquals(240, twentyNine.baseLeftPx());
    }

    @Test
    public void baseAlwaysStaysCentredAndInsideTheStage() {
        for (int[] size : COMMON) {
            int w = size[0], h = size[1];
            StageMath.Stage s = StageMath.compute(w, h, 1.5f);
            String label = label(w, h);
            assertSane(s, label);
            assertTrue(label, s.baseLeft + StageMath.BASE_W <= s.width + 1e-3f);
            assertTrue(label, s.baseTop + StageMath.BASE_H <= s.height + 1e-3f);
            // Equal bands on opposite edges: the base is centred, not top-left anchored.
            assertEquals(label, s.baseLeft, s.width - StageMath.BASE_W - s.baseLeft, 1e-3f);
            assertEquals(label, s.baseTop, s.height - StageMath.BASE_H - s.baseTop, 1e-3f);
            // The base's pixel rect is inside the display.
            assertTrue(label, s.baseLeftPx() + s.baseWidthPx() <= s.screenWidth);
            assertTrue(label, s.baseTopPx() + s.baseHeightPx() <= s.screenHeight);
            // The stage covers exactly the display it was computed for.
            assertEquals(label, s.screenWidth, s.px(s.width), 0);
            assertEquals(label, s.screenHeight, s.px(s.height), 0);
        }
    }

    @Test
    public void oddSizesAreDeterministic() {
        for (int[] size :
                new int[][] {{1366, 768}, {1919, 1079}, {2559, 1081}, {1001, 999}, {769, 433}}) {
            int w = size[0], h = size[1];
            StageMath.Stage a = StageMath.compute(w, h, 2f);
            StageMath.Stage b = StageMath.compute(w, h, 2f);
            String label = label(w, h);
            assertSane(a, label);
            assertEquals(label, a.screenWidth, b.screenWidth);
            assertEquals(label, a.screenHeight, b.screenHeight);
            assertEquals(label, a.scale, b.scale, 0f);
            assertEquals(label, a.width, b.width, 0f);
            assertEquals(label, a.height, b.height, 0f);
            assertEquals(label, a.baseLeft, b.baseLeft, 0f);
            assertEquals(label, a.baseTop, b.baseTop, 0f);
            assertEquals(label, a.safeInsets().toString(), b.safeInsets().toString());
        }
    }

    @Test
    public void zeroAndNegativeSizesFallBackToAUsableStage() {
        StageMath.Stage none = StageMath.compute(0, 0);
        assertEquals(960, none.screenWidth);
        assertEquals(540, none.screenHeight);
        assertEquals(1f, none.scale, 0f);
        assertEquals(0f, none.baseLeft, 0f);
        assertEquals(0f, none.baseTop, 0f);

        StageMath.Stage tall = StageMath.compute(0, 720);
        assertEquals(1280, tall.screenWidth);
        assertEquals(720, tall.screenHeight);
        assertFalse(tall.isWide());
        assertFalse(tall.isNarrow());

        StageMath.Stage wide = StageMath.compute(1280, 0);
        assertEquals(1280, wide.screenWidth);
        assertEquals(720, wide.screenHeight);

        StageMath.Stage negative = StageMath.compute(-100, -50);
        assertEquals(960, negative.screenWidth);
        assertEquals(540, negative.screenHeight);

        StageMath.Stage oneInvalid = StageMath.compute(-100, 768);
        assertEquals(768, oneInvalid.screenHeight);
        assertTrue(oneInvalid.screenWidth > 0);
        assertSane(oneInvalid, "-100x768");
    }

    @Test
    public void hugeDisplaysStayFiniteAndClampConversions() {
        StageMath.Stage s =
                StageMath.compute(Integer.MAX_VALUE, Integer.MAX_VALUE, Float.MAX_VALUE);
        assertSane(s, "max");
        assertEquals(Float.MAX_VALUE, s.density, 0f);
        assertEquals(Integer.MAX_VALUE, s.px(Float.MAX_VALUE));
        assertEquals(0, s.px(-1));
        assertTrue(s.units(Float.MAX_VALUE) > 0);
        assertTrue(s.baseLeft + StageMath.BASE_W <= s.width + 1e-3f);
        assertTrue(s.baseTop + StageMath.BASE_H <= s.height + 1e-3f);
    }

    @Test
    public void densityIsCarriedForTextAndNeverChangesGeometry() {
        StageMath.Stage one = StageMath.compute(1920, 1080, 1f);
        StageMath.Stage two = StageMath.compute(1920, 1080, 2f);
        StageMath.Stage zero = StageMath.compute(1920, 1080, 0f);
        StageMath.Stage nan = StageMath.compute(1920, 1080, Float.NaN);
        StageMath.Stage infinite = StageMath.compute(1920, 1080, Float.POSITIVE_INFINITY);
        assertEquals(2f, two.density, 0f);
        assertEquals(1f, zero.density, 0f);
        assertEquals(1f, nan.density, 0f);
        assertEquals(1f, infinite.density, 0f);
        for (StageMath.Stage s : new StageMath.Stage[] {two, zero, nan, infinite}) {
            assertEquals(one.scale, s.scale, 0f);
            assertEquals(one.width, s.width, 0f);
            assertEquals(one.height, s.height, 0f);
            assertEquals(one.baseLeft, s.baseLeft, 0f);
            assertEquals(one.baseTop, s.baseTop, 0f);
        }
        // The app's text rule still reads the stage: 1080p at 320 dpi is unchanged, a phone grows
        // text only to its cap.
        assertEquals(1f, Metrics.textScale(one.scale, 2f), 0f);
        StageMath.Stage portrait = StageMath.compute(1080, 1920, 3f);
        assertEquals(Metrics.MAX_TEXT_SCALE, Metrics.textScale(portrait.scale, 3f), 0f);
    }

    @Test
    public void scaleGrowsWithTheDisplayAndFollowsTheTighterAxis() {
        float last = 0;
        for (int[] size :
                new int[][] {{640, 360}, {1280, 720}, {1920, 1080}, {2560, 1080}, {3840, 2160}}) {
            StageMath.Stage s = StageMath.compute(size[0], size[1]);
            String label = label(size[0], size[1]);
            assertTrue(label + " shrank", s.scale >= last);
            last = s.scale;
        }
        // Same height, wider display: content is not enlarged, the extra width is stage.
        assertEquals(
                StageMath.compute(1920, 1080).scale,
                StageMath.compute(2560, 1080).scale,
                0f);
        // Same width, taller display: the scale is the width's.
        assertEquals(
                StageMath.compute(1024, 768).scale,
                StageMath.compute(1024, 600).scale,
                1e-6f);
    }

    @Test
    public void conversionsAgreeWithTheStage() {
        StageMath.Stage s = StageMath.compute(1920, 1080);
        assertEquals(1920, s.px(960));
        assertEquals(1080, s.px(540));
        assertEquals(30, s.px(15));
        assertEquals(960f, s.units(1920), 1e-4f);
        assertEquals(0, s.px(0));
        assertEquals(0, s.px(-10));
        assertEquals(0f, s.units(-5), 0f);
        for (float u : new float[] {1, 27, 50, 480, 960, 1234}) {
            assertEquals(u, s.units(s.px(u)), .5f / s.scale + 1e-4f);
        }
    }

    @Test
    public void previewHeightsAreOneRuleForAspectAndResolution() {
        // 21:9 and 4:3 fix a 1080 height; the real screen and the resolution previews follow the
        // real display's aspect.
        assertEquals(0, StageMath.previewHeight(StageMath.PREVIEW_REAL));
        assertEquals(0, StageMath.previewHeight(StageMath.PREVIEW_1080));
        assertEquals(0, StageMath.previewHeight(StageMath.PREVIEW_4K));
        assertEquals(1080, StageMath.previewHeight(StageMath.PREVIEW_21_9));
        assertEquals(1080, StageMath.previewHeight(StageMath.PREVIEW_4_3));

        assertEquals(1080, StageMath.previewHeight(StageMath.PREVIEW_1080, 1280, 720));
        assertEquals(2160, StageMath.previewHeight(StageMath.PREVIEW_4K, 1280, 720));
        assertEquals(1080, StageMath.previewHeight(StageMath.PREVIEW_21_9, 1280, 720));
        assertEquals(1080, StageMath.previewHeight(StageMath.PREVIEW_4_3, 1280, 720));
        // Fixed aspect wins over the real display's shape.
        assertEquals(1080, StageMath.previewHeight(StageMath.PREVIEW_21_9, 1024, 768));
        // A resolution preview keeps a non-16:9 real display's shape.
        assertEquals(1440, StageMath.previewHeight(StageMath.PREVIEW_1080, 1024, 768));
        assertEquals(768, StageMath.previewHeight(StageMath.PREVIEW_REAL, 1024, 768));
    }

    @Test
    public void previewStagesAreContainedAndCentred() {
        StageMath.Stage hd = StageMath.preview(StageMath.PREVIEW_1080, 1280, 720, 1.33125f);
        assertEquals(1920, hd.screenWidth);
        assertEquals(1080, hd.screenHeight);
        assertEquals(2f, hd.scale, 0f);
        assertEquals(960f, hd.width, 1e-3f);

        // 21:9: the height sets the unit, the base is centred with side bands.
        StageMath.Stage ultrawide = StageMath.preview(StageMath.PREVIEW_21_9, 1280, 720);
        assertEquals(2560, ultrawide.screenWidth);
        assertEquals(1080, ultrawide.screenHeight);
        assertEquals(2f, ultrawide.scale, 0f);
        assertEquals(1280f, ultrawide.width, 1e-3f);
        assertEquals(160f, ultrawide.baseLeft, 1e-3f);
        StageMath.Fit wideFit = StageMath.fit(2560, 1080, 1280, 720);
        assertEquals(1280, wideFit.width);
        assertEquals(540, wideFit.height);
        assertEquals(90, wideFit.top);

        // 4:3: the width sets the unit, the base is centred with top/bottom bands.
        StageMath.Stage fourThree = StageMath.preview(StageMath.PREVIEW_4_3, 1280, 720);
        assertEquals(1440, fourThree.screenWidth);
        assertEquals(1080, fourThree.screenHeight);
        assertEquals(1.5f, fourThree.scale, 0f);
        assertEquals(90f, fourThree.baseTop, 1e-3f);
        StageMath.Fit narrowFit = StageMath.fit(1440, 1080, 1280, 720);
        assertEquals(960, narrowFit.width);
        assertEquals(720, narrowFit.height);
        assertEquals(160, narrowFit.left);

        // A non-16:9 real display keeps its aspect for a resolution preview: 4:3-ish 1280 x 800
        // becomes 1920 x 1200, a 16:10 stage.
        StageMath.Stage ten = StageMath.preview(StageMath.PREVIEW_1080, 1280, 800);
        assertEquals(1920, ten.screenWidth);
        assertEquals(1200, ten.screenHeight);
        assertEquals(600f, ten.height, 1e-3f);
        assertEquals(30f, ten.baseTop, 1e-2f);
        assertTrue(ten.isNarrow());

        StageMath.Stage real = StageMath.preview(0, 1920, 1080);
        assertEquals(1920, real.screenWidth);
        assertEquals(1080, real.screenHeight);
    }

    @Test
    public void fitContainsCentresAndNeverCrops() {
        StageMath.Fit exact = StageMath.fit(1920, 1080, 1280, 720);
        assertEquals(2 / 3f, exact.scale, 1e-6f);
        assertEquals(1280, exact.width);
        assertEquals(720, exact.height);
        assertEquals(0, exact.left);
        assertEquals(0, exact.top);

        // A 21:9 picture on a 16:9 display is letterboxed, not cropped.
        StageMath.Fit wide = StageMath.fit(2560, 1080, 1280, 720);
        assertEquals(.5f, wide.scale, 1e-6f);
        assertEquals(1280, wide.width);
        assertEquals(540, wide.height);
        assertEquals(0, wide.left);
        assertEquals(90, wide.top);

        // A 4:3 picture is pillarboxed.
        StageMath.Fit narrow = StageMath.fit(1440, 1080, 1280, 720);
        assertEquals(2 / 3f, narrow.scale, 1e-6f);
        assertEquals(960, narrow.width);
        assertEquals(720, narrow.height);
        assertEquals(160, narrow.left);
        assertEquals(0, narrow.top);

        StageMath.Fit tall = StageMath.fit(720, 1280, 1280, 720);
        assertEquals(405, tall.width);
        assertEquals(720, tall.height);
        assertEquals(437, tall.left);
        assertEquals(0, tall.top);
    }

    @Test
    public void fitFallsBackForDegenerateSizes() {
        StageMath.Fit noContent = StageMath.fit(0, 100, 1280, 720);
        assertEquals(1f, noContent.scale, 0f);
        assertEquals(0, noContent.width);
        assertEquals(100, noContent.height);
        assertEquals(0, noContent.left);

        StageMath.Fit noDisplay = StageMath.fit(960, 540, 0, 0);
        assertEquals(1f, noDisplay.scale, 0f);
        assertEquals(960, noDisplay.width);
        assertEquals(540, noDisplay.height);
        assertEquals(0, noDisplay.left);
        assertEquals(0, noDisplay.top);

        StageMath.Fit negative = StageMath.fit(-10, -10, -5, -5);
        assertEquals(1f, negative.scale, 0f);
        assertEquals(0, negative.width);
        assertEquals(0, negative.height);
    }

    @Test
    public void aspectPreviewSizesKeepTheBaseCentred() {
        StageMath.Stage wide = StageMath.compute(2560, 1080); // the 21:9 preview
        assertEquals(2f, wide.scale, 0f);
        assertEquals(1280f, wide.width, 1e-3f);
        assertEquals(540f, wide.height, 1e-3f);
        assertEquals(160f, wide.baseLeft, 1e-3f);
        assertEquals(320, wide.baseLeftPx());
        assertEquals(1920, wide.baseWidthPx());
        assertEquals(1080, wide.baseHeightPx());

        StageMath.Stage fourThree = StageMath.compute(1440, 1080); // the 4:3 preview
        assertEquals(1.5f, fourThree.scale, 0f);
        assertEquals(960f, fourThree.width, 1e-3f);
        assertEquals(720f, fourThree.height, 1e-3f);
        assertEquals(90f, fourThree.baseTop, 1e-3f);
        assertEquals(135, fourThree.baseTopPx());
        assertEquals(810, fourThree.baseHeightPx());
    }

    @Test
    public void sharesTheExistingDesignConstants() {
        assertEquals(540f, Metrics.SCREEN_H, 0f);
        assertEquals(Metrics.SCREEN_H, StageMath.BASE_H, 0f);
        assertEquals(960f, StageMath.BASE_W, 0f);
        for (int[] size : new int[][] {{1280, 720}, {1920, 1080}, {3840, 2160}}) {
            int w = size[0];
            StageMath.Stage s = StageMath.compute(w, size[1]);
            // On 16:9 the stage scale is exactly the unit Ui has always used.
            assertEquals(w / 960f, s.scale, 1e-4f);
            assertEquals(w, 960f * s.scale, .01f);
        }
    }
}
