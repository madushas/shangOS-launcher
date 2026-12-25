package dev.madusha.shangos;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.animation.ValueAnimator;
import android.graphics.PorterDuff;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.service.dreams.DreamService;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The screen saver, in the manner of an Apple TV one: the wallpaper full screen and dimmed for a
 * dark room, drifting very slowly (a long pan and zoom, one GPU transform, nothing redrawn), with a
 * soft vignette, and a quiet info column (a large clock and, when Show details is on, the date and
 * the product's name). The column drifts a few units every minute and swaps sides every half hour,
 * so no pixel stays lit (burn-in).
 *
 * <p>Nothing is drawn per frame beyond that one transform. On the Light performance tier, or when
 * the TV has animations switched off, the picture is still and only the side swap moves (with no
 * fade). It uses no network and no permission: it shows the time, the date and the user's own
 * wallpaper. Chosen in the TV's screen saver settings, or by the setup script.
 */
public class AmbientDream extends DreamService {
    /** Minutes the info column keeps one side before swapping (and alternating top/bottom). */
    private static final int MINUTES_PER_SIDE = 30;

    /** Small offsets, in design units, that the column cycles through every minute. */
    private static final float[][] DRIFT = {
        {0, 0}, {22, 14}, {-22, 14}, {22, -14}, {-22, -14}, {-10, 24}, {10, -24}
    };

    /** Over-scan so the drift never shows an edge; the picture only ever pans within it. */
    private static final float SCALE_FROM = 1.12f, SCALE_TO = 1.20f, PAN = .03f;

    private static final long DRIFT_MILLIS = 90_000, FADE_IN = 1_600;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::update;
    private FrameLayout root;
    private ImageView background;
    private LinearLayout block;
    private TextView time, date, weather, brand;
    private Prefs prefs;
    private Ui words;
    private Bitmap picture;
    private boolean animate, drifting, forward = true, details;
    private int placement = -1, minutes, driftIndex;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false); // any key press ends the screen saver
        setFullscreen(true);
        setScreenBright(false); // a screen saver should not be at full brightness
        build();
        setContentView(root);
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        if (background != null && animate) {
            background.setAlpha(0f);
            background.animate().alpha(1f).setDuration(FADE_IN).setInterpolator(Motion.SOFT).start();
            drifting = true;
            drift();
        }
        update();
    }

    @Override
    public void onDreamingStopped() {
        stopMotion();
        super.onDreamingStopped();
    }

    @Override
    public void onDetachedFromWindow() {
        stopMotion();
        if (picture != null) {
            picture.recycle();
            picture = null;
        }
        super.onDetachedFromWindow();
    }

    private void stopMotion() {
        drifting = false;
        handler.removeCallbacks(tick);
        if (background != null) background.animate().cancel();
        if (block != null) block.animate().cancel();
    }

    private void build() {
        int width = getResources().getDisplayMetrics().widthPixels;
        Prefs prefs = Prefs.of(this, Ui.words(this));
        LookPreset look = LookPreset.from(prefs.look());
        Ui ui =
                new Ui(
                        this,
                        StageMath.compute(
                                width, getResources().getDisplayMetrics().heightPixels),
                        look);
        root = new FrameLayout(this);
        root.setBackgroundColor(Theme.BLACK);

        // Still, with nothing fading, on a TV that is slow or has animations switched off.
        animate =
                look == LookPreset.ORIGINAL
                        && new Performance(this, prefs).tier().animates()
                        && ValueAnimator.areAnimatorsEnabled();
        if (look == LookPreset.ORIGINAL) {
            int choice = Wallpaper.choice(prefs);
            int variant =
                    Wallpaper.variant(
                            choice, new Daylight(this, prefs).isDay(System.currentTimeMillis()));
            picture = decode(Wallpaper.picture(variant), width);
            if (picture != null) {
                background = new ImageView(this);
                background.setScaleType(ImageView.ScaleType.CENTER_CROP);
                background.setImageBitmap(picture);
                // Dimmed for the dark room; a pale picture needs more, or it would light the
                // whole room.
                background.setColorFilter(
                        Wallpaper.isPale(variant) ? Theme.black(0xB0) : Theme.black(0x66),
                        PorterDuff.Mode.SRC_OVER);
                if (animate) {
                    background.setScaleX(SCALE_FROM);
                    background.setScaleY(SCALE_FROM);
                }
                root.addView(background, new FrameLayout.LayoutParams(-1, -1));
            }
            // A soft vignette: the edges darker, so the corners the clock sits in read well and
            // the picture feels lit from the middle. Static, drawn once.
            View vignette = new View(this);
            GradientDrawable shade = new GradientDrawable();
            shade.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            shade.setGradientRadius(width * .72f);
            shade.setColors(new int[] {Theme.black(0x00), Theme.black(0x00), Theme.black(0x99)});
            vignette.setBackground(shade);
            root.addView(vignette, new FrameLayout.LayoutParams(-1, -1));
        }

        block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setClipChildren(false);
        details = prefs.flag(Prefs.SCREENSAVER_DETAILS, false);
        this.prefs = prefs;
        words = ui;
        date = ui.text("", 26, Theme.textWhite(0xCC), "sans-serif-medium");
        time = ui.text("", 144, Theme.white(0xF5), "sans-serif");
        time.setIncludeFontPadding(false);
        time.setFontFeatureSettings("tnum"); // digits of one width: the clock does not jitter
        time.setLetterSpacing(-.02f);
        brand = ui.text(ui.string(R.string.screensaver_name), Metrics.CAPTION, Theme.textWhite(0x80), "sans-serif-medium");
        int shadow = ui.px(16);
        time.setShadowLayer(shadow, 0, ui.px(2), Theme.black(0x66));
        date.setShadowLayer(shadow, 0, ui.px(1), Theme.black(0x66));
        brand.setShadowLayer(shadow, 0, ui.px(1), Theme.black(0x66));
        block.addView(time, new LinearLayout.LayoutParams(-2, -2));
        block.addView(date, new LinearLayout.LayoutParams(-2, -2));
        weather = ui.text("", Metrics.HEADING, Theme.textWhite(0xB3), "sans-serif");
        weather.setShadowLayer(shadow, 0, ui.px(1), Theme.black(0x66));
        weather.setVisibility(View.GONE);
        block.addView(weather, new LinearLayout.LayoutParams(-2, -2));
        block.addView(brand, new LinearLayout.LayoutParams(-2, -2));
        brand.setVisibility(details ? View.VISIBLE : View.GONE);
        block.setAlpha(0f);
        root.addView(block, cornerParams(gravityFor(0), ui));
        this.ui = ui;
    }

    private Ui ui;

    /** The info column's place: side and vertical edge alternate on every swap. */
    private static int gravityFor(int placement) {
        int side = (placement & 1) == 0 ? Gravity.START : Gravity.END;
        int edge = (placement & 2) == 0 ? Gravity.BOTTOM : Gravity.TOP;
        return side | edge;
    }

    /** The clock's place in a corner, inside the TV's safe margin. */
    private FrameLayout.LayoutParams cornerParams(int gravity, Ui ui) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, gravity);
        int side = ui.px(64), edge = ui.px(52);
        // Inside the centred base stage, so a 4:3 or ultra-wide display keeps the clock on screen.
        int left = side + ui.baseLeftPx, top = edge + ui.baseTopPx;
        lp.setMargins(left, top, left, top);
        return lp;
    }

    /**
     * The picture pans and zooms very slowly and back again: one long transform, so it costs the
     * GPU one textured quad a frame and the main thread nothing.
     */
    private void drift() {
        if (!drifting || background == null) return;
        float w = root.getWidth() > 0 ? root.getWidth() : getResources().getDisplayMetrics().widthPixels;
        float h = root.getHeight() > 0 ? root.getHeight() : getResources().getDisplayMetrics().heightPixels;
        float scale = forward ? SCALE_TO : SCALE_FROM;
        float sign = forward ? 1 : -1;
        background
                .animate()
                .scaleX(scale)
                .scaleY(scale)
                .translationX(-sign * PAN * w)
                .translationY(sign * PAN * .6f * h)
                .setDuration(DRIFT_MILLIS)
                .setInterpolator(Motion.SOFT)
                .withEndAction(
                        () -> {
                            forward = !forward;
                            drift();
                        })
                .start();
    }

    /** Decodes a picture no larger than the screen needs. */
    private Bitmap decode(int resource, int screenWidth) {
        if (resource == Wallpaper.PHOTO_PICTURE) return PhotoStore.decode(this, screenWidth);
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeResource(getResources(), resource, bounds);
            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= screenWidth) sample *= 2;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            return BitmapFactory.decodeResource(getResources(), resource, options);
        } catch (RuntimeException | OutOfMemoryError e) {
            return null; // a plain black screen with the clock is still a fine screen saver
        }
    }

    /**
     * Shows the time, drifts the column a little every minute and swaps its side every half hour,
     * and schedules the next change for the start of the next minute.
     */
    private void update() {
        long now = System.currentTimeMillis();
        time.setText(Formats.time(this, now));
        date.setText(Formats.date(now));
        // Only a forecast fetched in the last three hours: the screen saver never fetches one.
        String forecast =
                details && now - prefs.weatherAt() < 3 * 3_600_000L
                        ? ClockWidget.weatherNow(prefs, words)
                        : "";
        weather.setText(forecast);
        weather.setVisibility(forecast.isEmpty() ? View.GONE : View.VISIBLE);
        if (placement < 0) {
            placement = 0;
            place(true);
        } else {
            minutes++;
            if (minutes >= MINUTES_PER_SIDE) {
                minutes = 0;
                driftIndex = 0;
                placement = (placement + 1) % 4;
                place(false);
            } else nudge();
        }
        handler.postDelayed(tick, 60_000 - now % 60_000 + 50);
    }

    /** Puts the column at {@code placement}, fading from the old spot when motion allows. */
    private void place(boolean first) {
        Runnable put =
                () -> {
                    int gravity = gravityFor(placement);
                    block.setLayoutParams(cornerParams(gravity, ui));
                    block.setGravity((gravity & Gravity.END) != 0 ? Gravity.END : Gravity.START);
                    time.setGravity(block.getGravity());
                    date.setGravity(block.getGravity());
                    brand.setGravity(block.getGravity());
                    weather.setGravity(block.getGravity());
                    block.setTranslationX(0);
                    block.setTranslationY(0);
                    if (animate)
                        block.animate()
                                .alpha(1f)
                                .setDuration(1_100)
                                .setStartDelay(first ? 700 : 0)
                                .setInterpolator(Motion.SOFT)
                                .start();
                    else block.setAlpha(1f);
                };
        if (animate && !first && block.getAlpha() > 0f)
            block.animate()
                    .alpha(0f)
                    .setDuration(700)
                    .setInterpolator(Motion.SOFT)
                    .withEndAction(put)
                    .start();
        else put.run();
    }

    /**
     * A few design units of movement every minute, cycling through {@link #DRIFT}: a slow transform
     * that keeps every edge from staying lit. Reduced motion skips it; the half-hour swap still
     * moves the column.
     */
    private void nudge() {
        driftIndex = (driftIndex + 1) % DRIFT.length;
        float[] offset = DRIFT[driftIndex];
        if (!animate) { // reduced motion: move without the glide, the panel still needs it
            block.setTranslationX(ui.px(offset[0]));
            block.setTranslationY(ui.px(offset[1]));
            return;
        }
        block.animate()
                .translationX(ui.px(offset[0]))
                .translationY(ui.px(offset[1]))
                .setDuration(1_800)
                .setInterpolator(Motion.SOFT)
                .start();
    }
}
