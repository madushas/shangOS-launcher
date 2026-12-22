package dev.madusha.shangos;

import android.content.Context;

/**
 * The size of the screen the layout is built for. Normally the real one; in a debug build the
 * preview setting pretends to be another one (1080p, 4K, 21:9 or 4:3): the page is laid out and
 * drawn at that size and contained onto the real screen, so a 720p TV shows what another TV would
 * render. {@link #stage} turns that size into the design stage {@link Ui} lays out in.
 */
final class Screen {
    private Screen() {}

    /** Edge to edge, under any system bar (the default from API 35; needed on API 31-34). */
    @SuppressWarnings("deprecation")
    static void edgeToEdge(android.app.Activity activity) {
        if (android.os.Build.VERSION.SDK_INT < 35)
            activity.getWindow().setDecorFitsSystemWindows(false);
    }

    /**
     * Full screen: hide the system bars, and let a swipe from the edge show them for a moment (API
     * 30+).
     */
    static void hideSystemBars(android.app.Activity activity) {
        android.view.WindowInsetsController controller = activity.getWindow().getInsetsController();
        if (controller == null) return;
        controller.hide(android.view.WindowInsets.Type.systemBars());
        controller.setSystemBarsBehavior(
                android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    }

    /** Width in pixels of the screen to pretend to be; 0 for the real one. Debug builds only. */
    static int preview;

    /**
     * Height in pixels of the screen to pretend to be; 0 follows the real display's aspect (a
     * resolution preview), a set value is an aspect preview such as 21:9 or 4:3. Debug builds only.
     */
    static int previewHeight;

    static int width(Context context) {
        return preview > 0 ? preview : context.getResources().getDisplayMetrics().widthPixels;
    }

    static int height(Context context) {
        android.util.DisplayMetrics dm = context.getResources().getDisplayMetrics();
        if (preview <= 0) return dm.heightPixels;
        if (previewHeight > 0) return previewHeight;
        return Math.round(dm.heightPixels * (preview / (float) dm.widthPixels));
    }

    private static StageMath.Stage stage;
    private static int stageWidth = -1, stageHeight = -1;
    private static float stageDensity = -1;

    /**
     * The design stage for the current display or preview, cached so laying out never allocates
     * one per call. {@link Ui} and the layout derive their unit, base offset and bounds from it.
     */
    static StageMath.Stage stage(Context context) {
        int w = width(context), h = height(context);
        float density = context.getResources().getDisplayMetrics().density;
        if (stage == null || stageWidth != w || stageHeight != h || stageDensity != density) {
            stage = StageMath.compute(w, h, density);
            stageWidth = w;
            stageHeight = h;
            stageDensity = density;
        }
        return stage;
    }

    /**
     * Puts {@code root} on screen. When previewing, it is laid out at the pretend size and
     * contained (never cropped) onto the real screen, centred: a resolution preview fills it, a
     * 21:9 or 4:3 preview shows its bands around it.
     */
    static void show(android.app.Activity activity, android.view.View root) {
        Layers.atStart(activity, root); // debug builds only: QA switches given on a cold start
        if (preview <= 0) {
            activity.setContentView(root);
            return;
        }
        android.util.DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        int w = width(activity), h = height(activity);
        StageMath.Fit fit = StageMath.fit(w, h, dm.widthPixels, dm.heightPixels);
        root.setPivotX(0);
        root.setPivotY(0);
        root.setScaleX(fit.scale);
        root.setScaleY(fit.scale);
        android.widget.FrameLayout.LayoutParams lp =
                new android.widget.FrameLayout.LayoutParams(w, h);
        lp.leftMargin = fit.left;
        lp.topMargin = fit.top;
        activity.setContentView(root, lp);
    }
}
