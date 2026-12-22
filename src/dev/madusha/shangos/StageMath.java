package dev.madusha.shangos;

/**
 * The responsive design stage: where the launcher's 960 x 540 design sits on any display.
 *
 * <p>The app is drawn in design units on a 960 x 540 base ({@link Metrics#SCREEN_H} is the
 * 540-unit design height). {@link #compute} fits that base into the display by containing it:
 * {@code scale = min(widthPx / 960, heightPx / 540)}, so the unit comes from the display's pixels.
 *
 * <ul>
 *   <li>On a 16:9 display this is exactly today's layout: the stage is 960 x 540 units and one unit
 *       is {@code widthPx / 960} pixels.
 *   <li>Wider than 16:9 (21:9, 20:9, 19.5:9): the height sets the unit ({@code heightPx / 540}), so
 *       the stage is wider than 960 units and the 960 base is centred with equal side bands.
 *       Nothing is cropped; the extra width is available to layouts that want it (a backdrop, a
 *       wider rail) while anything anchored to the base stays reachable.
 *   <li>Narrower than 16:9 (4:3, 5:4, 16:10): the width sets the unit ({@code widthPx / 960}), so
 *       the stage is taller than 540 units and the base is centred with equal top and bottom
 *       letterbox. Bottom rows, the all apps handle and overlays stay inside the visible screen.
 * </ul>
 *
 * <p>{@link Stage#safeInsets()} is the extra margin between the base and the display edge, in
 * design units; the base keeps its own {@link Metrics#SAFE} and {@link Metrics#INSET} margins
 * inside it. A non-positive display size falls back by aspect (both zero: the 960 x 540 base at
 * scale 1), so the result is always finite, centred and at least as large as the base. Density is
 * carried for text scaling ({@link Metrics#textScale}) and never changes the geometry, which is
 * derived from display pixels rather than dp. Pure Java (no Android classes), so it is unit
 * tested.
 */
final class StageMath {
    private StageMath() {}

    /** The base design space, in design units; the same 540 height as {@link Metrics#SCREEN_H}. */
    static final float BASE_W = 960, BASE_H = 540;

    /** Extra margins between the centred base stage and the display edge, in design units. */
    static final class Insets {
        final float left, top, right, bottom;

        Insets(float left, float top, float right, float bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        boolean isZero() {
            return left == 0 && top == 0 && right == 0 && bottom == 0;
        }

        @Override
        public String toString() {
            return "Insets(" + left + ", " + top + ", " + right + ", " + bottom + ")";
        }
    }

    /**
     * One display's stage, immutable: the display in pixels, the density it reported, the scale
     * (pixels per design unit), the stage in design units and where the 960 x 540 base sits inside
     * it. Every field is non-negative and finite.
     */
    static final class Stage {
        final int screenWidth, screenHeight;
        final float density, scale, width, height, baseLeft, baseTop;
        final Insets insets;

        Stage(
                int screenWidth,
                int screenHeight,
                float density,
                float scale,
                float width,
                float height,
                float baseLeft,
                float baseTop) {
            this.screenWidth = screenWidth;
            this.screenHeight = screenHeight;
            this.density = density;
            this.scale = scale;
            this.width = width;
            this.height = height;
            this.baseLeft = baseLeft;
            this.baseTop = baseTop;
            this.insets = new Insets(baseLeft, baseTop, baseLeft, baseTop);
        }

        /** Design units to whole pixels, never negative and never overflowing an int. */
        int px(float units) {
            if (!(units > 0)) return 0;
            double value = units * (double) scale;
            return value >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) Math.round(value);
        }

        /**
         * Pixels to design units, never negative. Non-finite or oversized pixels clamp to the
         * largest int a {@link #px} result can be, so the pair is consistent at the extremes.
         */
        float units(float pixels) {
            if (!(pixels > 0)) return 0;
            return Math.min(pixels, Integer.MAX_VALUE) / scale;
        }

        /** The base safe area on screen, in pixels. */
        int baseLeftPx() {
            return px(baseLeft);
        }

        int baseTopPx() {
            return px(baseTop);
        }

        int baseWidthPx() {
            return px(BASE_W);
        }

        int baseHeightPx() {
            return px(BASE_H);
        }

        /** The stage fills the display, so its pixel rect starts at 0, 0. */
        int stageLeftPx() {
            return 0;
        }

        int stageTopPx() {
            return 0;
        }

        int stageWidthPx() {
            return screenWidth;
        }

        int stageHeightPx() {
            return screenHeight;
        }

        /** True when the display is wider than 16:9, so there is a side band in pixels. */
        boolean isWide() {
            return baseLeftPx() > 0;
        }

        /** True when the display is narrower than 16:9, so there is a top/bottom band in pixels. */
        boolean isNarrow() {
            return baseTopPx() > 0;
        }

        /** The extra margins around the base, in design units (left = right, top = bottom). */
        Insets safeInsets() {
            return insets;
        }

        @Override
        public String toString() {
            return "Stage("
                    + screenWidth
                    + "x"
                    + screenHeight
                    + " px, scale "
                    + scale
                    + ", stage "
                    + width
                    + "x"
                    + height
                    + ", base at "
                    + baseLeft
                    + ", "
                    + baseTop
                    + ")";
        }
    }

    /**
     * Where a {@code contentW x contentH} picture is drawn inside a {@code displayW x displayH}
     * one: contained (never cropped, the smaller axis decides) and centred. The debug preview uses
     * it to show a 21:9 or 4:3 stage on a 16:9 screen; a non-positive content size falls back to
     * 1:1 at the origin, so the result is always finite and non-negative.
     */
    static final class Fit {
        final float scale;
        final int left, top, width, height;

        Fit(float scale, int left, int top, int width, int height) {
            this.scale = scale;
            this.left = left;
            this.top = top;
            this.width = width;
            this.height = height;
        }

        @Override
        public String toString() {
            return "Fit(" + scale + ", " + left + ", " + top + ", " + width + "x" + height + ")";
        }
    }

    /** See {@link Fit}: a contained, centred placement of one rect inside another. */
    static Fit fit(int contentW, int contentH, int displayW, int displayH) {
        if (contentW <= 0 || contentH <= 0)
            return new Fit(1f, 0, 0, Math.max(0, contentW), Math.max(0, contentH));
        float s = Math.min(displayW / (float) contentW, displayH / (float) contentH);
        if (!(s > 0) || Float.isInfinite(s)) s = 1f;
        int w = Math.max(0, Math.round(contentW * s));
        int h = Math.max(0, Math.round(contentH * s));
        return new Fit(s, Math.max(0, (displayW - w) / 2), Math.max(0, (displayH - h) / 2), w, h);
    }

    /** The stage for a display, with no density information. */
    static Stage compute(int widthPx, int heightPx) {
        return compute(widthPx, heightPx, 1f);
    }

    /**
     * The stage for a display of {@code widthPx} x {@code heightPx} at {@code density} (pixels per
     * dp, as the system reports it; only carried for text scaling). A non-positive dimension is
     * replaced by the 16:9 size of the other one; both zero falls back to 960 x 540.
     */
    static Stage compute(int widthPx, int heightPx, float density) {
        int w = widthPx, h = heightPx;
        if (w <= 0 && h <= 0) {
            w = (int) BASE_W;
            h = (int) BASE_H;
        } else if (w <= 0) {
            w = Math.max(1, Math.round(h * BASE_W / BASE_H));
        } else if (h <= 0) {
            h = Math.max(1, Math.round(w * BASE_H / BASE_W));
        }
        double scale = Math.min(w / (double) BASE_W, h / (double) BASE_H);
        float s = (float) scale;
        // w and h are at least 1, so the scale is positive and finite; the max only absorbs the
        // float rounding on the fitted axis so the base can never poke out of the stage.
        float stageW = Math.max(BASE_W, (float) (w / scale));
        float stageH = Math.max(BASE_H, (float) (h / scale));
        float left = Math.max(0, (stageW - BASE_W) / 2);
        float top = Math.max(0, (stageH - BASE_H) / 2);
        return new Stage(w, h, saneDensity(density), s, stageW, stageH, left, top);
    }

    /** The debug preview widths (Settings, Appearance, Preview size): real, 1080p, 4K, 21:9, 4:3. */
    static final int PREVIEW_REAL = 0, PREVIEW_1080 = 1920, PREVIEW_4K = 3840,
            PREVIEW_21_9 = 2560, PREVIEW_4_3 = 1440;

    /**
     * The fixed height of a debug preview width: 1080 for the aspect previews (21:9, 4:3), 0 for
     * the real screen and the resolution previews (1080p, 4K), which follow the real display's
     * aspect. One rule, shared by {@link Screen}, the Settings menu and {@link #preview}.
     */
    static int previewHeight(int previewWidthPx) {
        return previewWidthPx == PREVIEW_21_9 || previewWidthPx == PREVIEW_4_3 ? 1080 : 0;
    }

    /**
     * The height a preview display has: its fixed aspect height, else the real display's aspect
     * ({@code previewWidthPx / realWidthPx}); 0 when there is nothing to derive it from.
     */
    static int previewHeight(int previewWidthPx, int realWidthPx, int realHeightPx) {
        if (previewWidthPx <= 0) return Math.max(0, realHeightPx);
        int fixed = previewHeight(previewWidthPx);
        if (fixed > 0) return fixed;
        if (realWidthPx <= 0) return 0;
        return Math.max(0, Math.round(realHeightPx * (previewWidthPx / (float) realWidthPx)));
    }

    /** The stage for a debug preview: the real display pretending to be {@code previewWidthPx}. */
    static Stage preview(int previewWidthPx, int realWidthPx, int realHeightPx) {
        return preview(previewWidthPx, realWidthPx, realHeightPx, 1f);
    }

    /**
     * As {@link #preview(int, int, int)} with a density: {@link #previewHeight(int, int, int)}
     * gives the pretend height, the same rule {@link Screen#height} uses. A preview width that is
     * not positive falls back to the real display.
     */
    static Stage preview(
            int previewWidthPx, int realWidthPx, int realHeightPx, float density) {
        if (previewWidthPx <= 0 || realWidthPx <= 0)
            return compute(realWidthPx, realHeightPx, density);
        return compute(
                previewWidthPx,
                previewHeight(previewWidthPx, realWidthPx, realHeightPx),
                density);
    }

    /** A density for stored use: non-positive, NaN and infinite all read as 1. */
    private static float saneDensity(float density) {
        return density > 0 && !Float.isInfinite(density) ? density : 1f;
    }
}
