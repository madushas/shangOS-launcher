package dev.madusha.shangos;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.WorkerThread;

import java.io.PrintWriter;
import java.util.concurrent.Executor;

/**
 * The wallpaper: one picture in an ordinary hardware-accelerated view, with a slow drifting light
 * above it.
 *
 * <p>Why this shape (measured on a 1.4 GB stick): the previous engine redrew the whole picture ten
 * times a second into separate surface layers to move it about one pixel per second. That cost 4%
 * of a core while idle and slowed the focus animations. Here nothing is redrawn: the picture is a
 * texture, and every movement (parallax, the light's glides) is a RenderThread property animation
 * that needs no work on the UI thread. Glides come in bursts with pauses between them, and stop at
 * once on any key press, so they never compete with the UI.
 *
 * <p>Memory: the composed picture lives in graphics memory only (a HARDWARE bitmap, no CPU copy); a
 * replaced one is released after it has faded out; {@link #release()} drops everything when the
 * system is short of memory.
 */
final class Wallpaper extends FrameLayout {
    /**
     * What the wallpaper needs to know about the launcher around it. All calls come from the main
     * thread.
     */
    interface Host {
        /** The launcher is on screen and may animate (started, and not behind Settings). */
        boolean onScreen();

        /** Animation is allowed (the user's switch and the system's animation setting). */
        boolean motion();

        boolean ambientSetting();

        /** Settings, Room lighting: the focused app tints the light behind the tiles. */
        boolean stageSetting();

        /** How much the launcher may animate on its own on this TV. */
        Hardware.Tier tier();

        long sinceInteractionMillis();

        /** The saved wallpaper choice (an index into {@link #LOOKS}). */
        int savedLook();

        /** The look preset: OLED / Midnight replaces the picture with pure black. */
        LookPreset look();

        /**
         * After sunrise and before sunset where the TV is (see Daylight): picks Daybreak's picture.
         */
        boolean isDay();

        boolean destroyed();

        /** Movie night is on: ambient glides, room light and parallax stay off. */
        boolean dimmed();
    }

    /** One wallpaper choice. A look may have a second picture for after sunset. */
    static final class Look {
        final String nameKey, authorKey;
        final int day, night, thumb, glow;
        final boolean paleDay, paleNight;

        Look(
                String nameKey,
                String authorKey,
                int day,
                int night,
                int thumb,
                int glow,
                boolean paleDay,
                boolean paleNight) {
            this.nameKey = nameKey;
            this.authorKey = authorKey;
            this.day = day;
            this.night = night;
            this.thumb = thumb;
            this.glow = glow;
            this.paleDay = paleDay;
            this.paleNight = paleNight;
        }
    }

    /** {@link Look#day} and {@link Look#thumb} of the look made from the user's photo. */
    static final int PHOTO_PICTURE = -1, PHOTO_THUMB = -2;

    /** Internal variant while the OLED / Midnight look draws pure black without a picture. */
    private static final int OLED_VARIANT = -3;

    static final Look[] LOOKS = {
        new Look(
                "wallpaper_aurora",
                "wallpaper_aurora_credit",
                R.drawable.wp_aurora,
                0,
                R.drawable.thumb_0,
                0xFF38FFC9,
                false,
                false),
        new Look(
                "wallpaper_veil",
                "wallpaper_veil_credit",
                R.drawable.wp_veil,
                0,
                R.drawable.thumb_1,
                0xFFBC8F8F,
                false,
                false),
        new Look(
                "wallpaper_horizon",
                "wallpaper_horizon_credit",
                R.drawable.wp_horizon,
                0,
                R.drawable.thumb_2,
                0xFF63EEF0,
                false,
                false),
        new Look(
                "wallpaper_prism",
                "wallpaper_prism_credit",
                R.drawable.wp_prism,
                0,
                R.drawable.thumb_3,
                0xFFFF5CB0,
                false,
                false),
        new Look(
                "wallpaper_doha",
                "wallpaper_doha_credit",
                R.drawable.wp_doha,
                0,
                R.drawable.thumb_4,
                0xFFFFD08A,
                false,
                false),
        new Look(
                "wallpaper_mountain_lake",
                "wallpaper_mountain_lake_credit",
                R.drawable.wp_mountain_lake,
                0,
                R.drawable.thumb_5,
                0xFF60B8A0,
                false,
                false),
        new Look(
                "wallpaper_xinjiang",
                "wallpaper_xinjiang_credit",
                R.drawable.wp_xinjiang,
                0,
                R.drawable.thumb_6,
                0xFF78C898,
                false,
                false),
        new Look(
                "wallpaper_iceland",
                "wallpaper_iceland_credit",
                R.drawable.wp_iceland,
                0,
                R.drawable.thumb_7,
                0xFF80C8E8,
                false,
                false),
        new Look(
                "wallpaper_blue_sky_sea",
                "wallpaper_blue_sky_sea_credit",
                R.drawable.wp_blue_sky_sea,
                0,
                R.drawable.thumb_8,
                0xFF48B0E8,
                false,
                false),
        new Look(
                "wallpaper_namibia",
                "wallpaper_namibia_credit",
                R.drawable.wp_hardap_nambia,
                0,
                R.drawable.thumb_9,
                0xFFE8A060,
                false,
                false),
        new Look(
                "wallpaper_swiss_alps",
                "wallpaper_swiss_alps_credit",
                R.drawable.wp_swiss_alps,
                0,
                R.drawable.thumb_10,
                0xFF90D8C0,
                true,
                false),
        new Look(
                "wallpaper_calm_hush",
                "wallpaper_calm_hush_credit",
                R.drawable.wp_calm_hush,
                0,
                R.drawable.thumb_11,
                0xFF6E8FA3,
                false,
                false),
        new Look(
                "wallpaper_calm_slate",
                "wallpaper_calm_slate_credit",
                R.drawable.wp_calm_slate,
                0,
                R.drawable.thumb_12,
                0xFF8A8A8A,
                false,
                false),
        new Look(
                "wallpaper_calm_dusk",
                "wallpaper_calm_dusk_credit",
                R.drawable.wp_calm_dusk,
                0,
                R.drawable.thumb_13,
                0xFFA88FB0,
                false,
                false),
        new Look(
                "wallpaper_calm_moss",
                "wallpaper_calm_moss_credit",
                R.drawable.wp_calm_moss,
                0,
                R.drawable.thumb_14,
                0xFF7FA08A,
                false,
                false),
        new Look(
                "wallpaper_calm_drift",
                "wallpaper_calm_drift_credit",
                R.drawable.wp_calm_drift,
                0,
                R.drawable.thumb_15,
                0xFFB0A090,
                false,
                false),
        new Look(
                "wallpaper_your_photo",
                "wallpaper_your_photo_credit",
                PHOTO_PICTURE,
                0,
                PHOTO_THUMB,
                0xFFBFD4FF,
                false,
                false),
    };
    static final int[] THUMBS = new int[LOOKS.length];

    static {
        for (int i = 0; i < LOOKS.length; i++) THUMBS[i] = LOOKS[i].thumb;
    }

    static String name(Words words, int index) {
        return words.stringName(LOOKS[index].nameKey);
    }

    static String author(Words words, int index) {
        return words.stringName(LOOKS[index].authorKey);
    }

    /** The choice of "Your photo": the last look. */
    static final int PHOTO = LOOKS.length - 1;

    /** A saved wallpaper number, kept inside the list of looks. */
    static int clamp(int saved) {
        return Math.max(0, Math.min(LOOKS.length - 1, saved));
    }

    /** The wallpaper to show: the saved one, or the default when it is a photo that is gone. */
    static int choice(Prefs prefs) {
        int saved = clamp(prefs.wallpaper());
        return saved == PHOTO && !prefs.hasPhoto() ? Prefs.DEFAULT_WALLPAPER : saved;
    }

    /** How many looks the picker offers: all of them, "Your photo" only once there is one. */
    static int count(Prefs prefs) {
        return prefs.hasPhoto() ? LOOKS.length : LOOKS.length - 1;
    }

    /** The names of the looks the picker offers, in order. */
    static String[] names(Words words, Prefs prefs) {
        int n = count(prefs);
        String[] out = new String[n];
        for (int i = 0; i < n; i++) out[i] = name(words, i);
        return out;
    }

    /**
     * The picture to show for a choice: the choice itself, or {@code choice + LOOKS.length} for a
     * look's night picture (which only some looks have).
     */
    static int variant(int choice, boolean day) {
        return LOOKS[choice].night != 0 && !day ? choice + LOOKS.length : choice;
    }

    private static boolean isNight(int variant) {
        return variant >= LOOKS.length;
    }

    private static Look look(int variant) {
        return LOOKS[variant % LOOKS.length];
    }

    /** The picture resource shown for a variant (see {@link #variant}). */
    static int picture(int variant) {
        return isNight(variant) ? look(variant).night : look(variant).day;
    }

    /** The pale wallpaper: text and glass turn dark on it. */
    static boolean isPale(int variant) {
        return isNight(variant) ? look(variant).paleNight : look(variant).paleDay;
    }

    /** Fill behind the picture while it loads. */
    private static int base(int variant) {
        return isPale(variant) ? Theme.white(0xE9) : Theme.black(0xFF);
    }

    private final FrameProbe probe = new FrameProbe();
    private final Host host;
    private final Executor loader;
    private final Ui ui;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final PictureView picture;
    private final WallpaperEffects effects;
    private final WallpaperParallax parallax;
    private int requestedVariant = -1;
    private long photoStamp;
    private volatile Bitmap pendingFrost;
    private boolean released;
    private ValueAnimator fadeAnimator;

    /** What the effects ask of the picture layer. */
    private final WallpaperEffects.Scene scene =
            new WallpaperEffects.Scene() {
                public boolean pictureShown() {
                    return picture.scene != null;
                }

                public boolean windowFocused() {
                    return hasWindowFocus();
                }

                public boolean pale() {
                    return !host.look().isOled() && isPale(Math.max(0, requestedVariant));
                }

                public int width() {
                    return getWidth();
                }

                public int height() {
                    return getHeight();
                }
            };

    Wallpaper(Context context, Host host, Executor loader, Ui ui) {
        super(context);
        this.host = host;
        this.loader = loader;
        this.ui = ui;
        setClipChildren(false);
        setClipToPadding(false);
        int margin = ui.px(30);
        int width = Screen.width(getContext()) + margin * 2;
        int height = Screen.height(getContext()) + margin * 2;
        picture = new PictureView(context);
        FrameLayout.LayoutParams full = new FrameLayout.LayoutParams(width, height);
        full.leftMargin = -margin;
        full.topMargin = -margin;
        addView(picture, full);
        effects = new WallpaperEffects(context, host, scene, width, height, margin);
        addView(effects.stageView(), new FrameLayout.LayoutParams(-1, -1));
        addView(effects.glowHolder(), new FrameLayout.LayoutParams(width, height));
        parallax = new WallpaperParallax(picture, effects.glowHolder(), ui, host);
        update();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (Flavor.DEBUG && getContext() instanceof Activity) {
            Display display = getDisplay();
            probe.attach(
                    ((Activity) getContext()).getWindow(),
                    display == null ? 60f : display.getRefreshRate());
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        probe.detach();
        super.onDetachedFromWindow();
    }

    // ---- Movement and light: see WallpaperParallax and WallpaperEffects ----

    /** The picture and the light shift a little as focus moves along the row. */
    void follow(int index, int columns) {
        parallax.follow(index, columns);
    }

    void rest() {
        parallax.rest();
    }

    /** The focused app lights the room: see {@link WallpaperEffects#stage}. */
    void stage(int accent) {
        effects.stage(accent);
    }

    /** Focus left the apps: the room light fades out unless another app takes it over. */
    void stageOff() {
        effects.stageOff();
    }

    /** Starts or stops the glides to match the situation. */
    void syncAmbient() {
        effects.syncAmbient();
    }

    void pauseAmbient() {
        effects.pauseAmbient();
    }

    /** The activity is going away: no callback may run afterwards. */
    void shutdown() {
        effects.shutdown();
        main.removeCallbacksAndMessages(null);
    }

    /** Any key press: the light stops where it is and restarts after a quiet moment. */
    void onInteraction() {
        effects.onInteraction();
    }

    // ---- Pictures ----
    void update() {
        show(host.savedLook());
    }

    /** Shows a wallpaper without saving it (the picker previews live). */
    void show(int choice) {
        if (host.look().isOled()) {
            showOled();
            return;
        }
        final int variant = variant(Math.max(0, Math.min(LOOKS.length - 1, choice)), host.isDay());
        // A newer photo replaces the shown one even though it is the same look.
        long stamp = variant == PHOTO ? PhotoStore.stamp(getContext()) : 0;
        if (requestedVariant == variant && stamp == photoStamp) return;
        requestedVariant = variant;
        photoStamp = stamp;
        released = false;
        // The light scheme follows the new variant at once, so a pale wallpaper's plain fill
        // behind the loading picture is pale too (no dark text on black while decoding).
        picture.base = base(variant);
        picture.invalidate();
        final int width = picture.getLayoutParams().width,
                height = picture.getLayoutParams().height;
        loader.execute(
                () -> {
                    // Moving through the picker queues one job per thumbnail passed: only the last
                    // is worth decoding.
                    if (host.destroyed() || requestedVariant != variant) return;
                    Bitmap scene = load(variant, width, height);
                    final Bitmap blurred = pendingFrost;
                    main.post(
                            () -> {
                                apply(variant, scene);
                                if (!host.destroyed() && requestedVariant == variant)
                                    ui.frost.set(blurred);
                            });
                });
    }

    /**
     * OLED / Midnight: pure black with no photo read or drawn. The saved wallpaper choice and the
     * photo file stay untouched, so switching back to Original shows them again. The frosted glass
     * source is cleared so no old picture can show through panels, and the room light/glides stop.
     */
    private void showOled() {
        if (requestedVariant == OLED_VARIANT && picture.scene == null && !released) {
            ui.frost.set(null);
            return;
        }
        requestedVariant = OLED_VARIANT;
        photoStamp = 0;
        released = false;
        if (fadeAnimator != null) {
            fadeAnimator.cancel();
            fadeAnimator = null;
        }
        Bitmap current = picture.scene;
        picture.scene = null;
        finishFade();
        letGo(current);
        picture.base = Theme.BLACK;
        picture.fade = 1;
        picture.invalidate();
        effects.tint(Theme.BLACK);
        effects.clearStage();
        effects.pauseAmbient();
        ui.frost.set(null);
    }

    @WorkerThread
    private Bitmap load(int variant, int width, int height) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap source =
                picture(variant) == PHOTO_PICTURE
                        ? PhotoStore.decode(getContext(), width)
                        : BitmapFactory.decodeResource(getResources(), picture(variant), options);
        if (source == null) // the photo is gone or unreadable: the default look instead
        source = BitmapFactory.decodeResource(getResources(), LOOKS[0].day, options);
        Bitmap composed = WallpaperArt.compose(source, isPale(variant), width, height);
        source.recycle();
        pendingFrost = Frost.blurred(composed); // the glass panels' picture, a few KB
        // A HARDWARE bitmap lives in graphics memory only: no second copy in the app's own memory.
        Bitmap gpu = composed.copy(Bitmap.Config.HARDWARE, false);
        if (gpu == null) return composed;
        composed.recycle();
        return gpu;
    }

    private void apply(int variant, Bitmap scene) {
        if (host.destroyed() || requestedVariant != variant) {
            scene.recycle();
            return;
        }
        Look look = look(variant);
        picture.base = base(variant);
        effects.tint(look.glow);
        if (fadeAnimator != null)
            fadeAnimator.cancel(); // its end listener releases the picture that was fading out
        picture.previous = picture.scene;
        picture.scene = scene;
        if (picture.previous != null && host.motion()) {
            fadeAnimator = ValueAnimator.ofFloat(0, 1);
            fadeAnimator.setDuration(420);
            fadeAnimator.setInterpolator(Motion.EASE);
            fadeAnimator.addUpdateListener(
                    a -> {
                        picture.fade = (float) a.getAnimatedValue();
                        picture.invalidate();
                    });
            fadeAnimator.addListener(
                    new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator a) {
                            finishFade();
                        }
                    });
            fadeAnimator.start();
        } else finishFade();
        syncAmbient();
    }

    /** The fade is over (or was cut short): show the new picture alone and let the old one go. */
    private void finishFade() {
        Bitmap old = picture.previous;
        picture.previous = null;
        picture.fade = 1;
        picture.invalidate();
        letGo(old);
    }

    /**
     * Frees a bitmap a moment later: the render thread may still be drawing the frame that used it.
     */
    private void letGo(Bitmap bitmap) {
        if (bitmap != null)
            main.postDelayed(
                    () -> {
                        if (!bitmap.isRecycled()) bitmap.recycle();
                    },
                    600);
    }

    /**
     * Frees every picture (the system wants memory back). {@link #restore} brings it back when Home
     * is shown again.
     */
    void release() {
        effects.clearStage();
        pauseAmbient();
        if (fadeAnimator != null) fadeAnimator.cancel();
        Bitmap current = picture.scene;
        picture.scene = null;
        finishFade();
        letGo(current);
        requestedVariant = -1;
        released = true;
    }

    /** Back in front: reload a released picture, or one whose photo changed while paused. */
    void restore() {
        update();
    }

    void dump(PrintWriter writer, String prefix, String page) {
        writer.println(
                prefix
                        + "shangOS wallpaper: variant="
                        + requestedVariant
                        + " tier="
                        + host.tier()
                        + " "
                        + effects.state()
                        + " page="
                        + page
                        + " released="
                        + released);
    }

    /**
     * The picture: a bitmap scaled to cover the view, with the previous one fading out beneath it.
     */
    private static final class PictureView extends View {
        volatile Bitmap scene, previous;
        float fade = 1;
        int base = Theme.BLACK;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final RectF bounds = new RectF();

        PictureView(Context context) {
            super(context);
        }

        @Override
        public boolean hasOverlappingRendering() {
            return false;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(base);
            // A GPU-only bitmap cannot be drawn on a software canvas (an in-process snapshot): show
            // the plain fill instead of crashing.
            if (!canvas.isHardwareAccelerated()) return;
            bounds.set(0, 0, getWidth(), getHeight());
            Bitmap now = scene, before = previous;
            if (before != null && !before.isRecycled() && fade < 1) {
                paint.setAlpha(255);
                canvas.drawBitmap(before, null, bounds, paint);
            }
            if (now != null && !now.isRecycled()) {
                paint.setAlpha(before != null && fade < 1 ? Math.round(255 * fade) : 255);
                canvas.drawBitmap(now, null, bounds, paint);
            }
        }
    }
}
