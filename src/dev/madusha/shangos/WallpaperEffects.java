package dev.madusha.shangos;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.FrameLayout;

import java.util.Random;

/**
 * What moves on top of the wallpaper's picture: the slow drifting light (the ambient glides) and
 * the room light behind the tiles ({@link StageLight}). Glides come in bursts with pauses between
 * them and stop at once on any key press, so they never compete with the focus animations; all of
 * it is RenderThread property animation, with no work on the UI thread. See {@link Wallpaper} for
 * why the wallpaper is built this way.
 */
final class WallpaperEffects {
    /** What the effects ask of the wallpaper's picture layer. */
    interface Scene {
        /** A picture is shown (the glides wait for one). */
        boolean pictureShown();

        /** The window has focus. */
        boolean windowFocused();

        /** The picture is pale: the room light is drawn for a bright wall. */
        boolean pale();

        int width();

        int height();
    }

    /** No glide starts, and a running one stops, within this long of a key press. */
    private static final long QUIET_MS = 2500;

    private final Pace stagePace = new Pace(WallpaperParallax.RAPID_MS);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final Wallpaper.Host host;
    private final Scene scene;
    private final StageLight stage;
    private final FrameLayout glowHolder;
    private final View glow;
    private volatile boolean ambientRunning;
    private int glides;

    private final Runnable nextGlide = this::glide;
    private final Runnable resume = this::syncAmbient;

    /**
     * {@code width}, {@code height}: the size of the picture layer, which is larger than the
     * screen by {@code margin} on each side so that parallax never shows an edge.
     */
    WallpaperEffects(
            Context context, Wallpaper.Host host, Scene scene, int width, int height, int margin) {
        this.host = host;
        this.scene = scene;
        stage = new StageLight(context);
        // The light sits in a holder so parallax can move the holder while a glide moves the light
        // inside it.
        glowHolder = new FrameLayout(context);
        glowHolder.setClipChildren(false);
        glow = new View(context);
        int size = Math.round(width * .85f);
        FrameLayout.LayoutParams light = new FrameLayout.LayoutParams(size, size);
        light.leftMargin = (width - size) / 2 - margin;
        light.topMargin = (height - size) / 2 - margin;
        glowHolder.addView(glow, light);
        glow.setAlpha(0);
    }

    /** The room light, to be added above the picture. */
    View stageView() {
        return stage;
    }

    /** The drifting light in its holder, to be added above the room light. */
    FrameLayout glowHolder() {
        return glowHolder;
    }

    /** A new picture is shown: the light takes its colour. */
    void tint(int glowColor) {
        GradientDrawable light = new GradientDrawable();
        light.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        light.setGradientRadius(glow.getLayoutParams().width / 2f);
        light.setColors(new int[] {glowColor, glowColor & 0x00FFFFFF});
        glow.setBackground(light);
    }

    // ---- The room light behind the tiles ----

    /**
     * The app focused on Home lights the room: {@code accent} (0 for none) tints the light behind
     * the tiles and the picture dims a little. Off on Light performance and when the user turned it
     * off.
     */
    void stage(int accent) {
        if (host.look().isOled()
                || host.dimmed()
                || !host.tier().animates()
                || !host.stageSetting()) {
            stage.clear();
            return;
        }
        stage.show(
                accent, scene.pale(), host.motion(), stagePace.rapid(SystemClock.uptimeMillis()));
    }

    /** Focus left the apps: the room light fades out unless another app takes it over. */
    void stageOff() {
        stage.hideSoon();
    }

    void clearStage() {
        stage.clear();
    }

    // ---- Ambient light ----

    private boolean idle() {
        long limit = host.tier().idleLimitMillis();
        return limit > 0 && host.sinceInteractionMillis() > limit;
    }

    private boolean ambientEligible() {
        return !host.look().isOled()
                && !host.dimmed()
                && host.tier().animates()
                && host.onScreen()
                && scene.windowFocused()
                && host.motion()
                && host.ambientSetting()
                && scene.pictureShown()
                && !idle()
                && host.sinceInteractionMillis() > QUIET_MS;
    }

    /**
     * Starts or stops the glides to match the situation: on screen, allowed, and nobody pressing
     * keys.
     */
    void syncAmbient() {
        if (ambientEligible()) {
            if (!ambientRunning) {
                ambientRunning = true;
                main.removeCallbacks(nextGlide);
                main.post(nextGlide);
            }
        } else {
            pauseAmbient();
            if (!host.tier().animates()
                    || !host.motion()
                    || !host.ambientSetting()
                    || host.dimmed()
                    || idle()) {
                fadeGlowOut();
            } else if (host.onScreen()) {
                // Only the quiet period is missing: make sure something starts the glides again
                // when it is over.
                long remaining = QUIET_MS - host.sinceInteractionMillis();
                if (remaining > 0) {
                    main.removeCallbacks(resume);
                    main.postDelayed(resume, remaining + 150);
                }
            }
        }
    }

    void pauseAmbient() {
        ambientRunning = false;
        main.removeCallbacks(nextGlide);
        glow.animate().cancel();
    }

    /** The activity is going away: no callback may run afterwards. */
    void shutdown() {
        pauseAmbient();
        main.removeCallbacksAndMessages(null);
    }

    /**
     * Any key press: the light stops where it is (so it cannot compete with the focus animations)
     * and restarts after a quiet moment.
     */
    void onInteraction() {
        if (ambientRunning) pauseAmbient();
        main.removeCallbacks(resume);
        main.postDelayed(resume, QUIET_MS + 150);
    }

    private void fadeGlowOut() {
        if (glow.getAlpha() > 0) glow.animate().alpha(0).setDuration(1500).start();
    }

    /** One slow wander of the light to a new place and brightness, then a pause. */
    private void glide() {
        if (!ambientEligible()) {
            syncAmbient();
            return;
        }
        Hardware.Tier tier = host.tier();
        float w = scene.width(), h = scene.height();
        glow.animate()
                .translationX((random.nextFloat() - .5f) * .30f * w)
                .translationY((random.nextFloat() - .5f) * .22f * h)
                .alpha(.10f + random.nextFloat() * .10f)
                .setDuration(tier == Hardware.Tier.QUALITY ? 10_000 : 8_000)
                .setInterpolator(Motion.SOFT)
                .withEndAction(
                        () -> {
                            glides++;
                            long pause =
                                    tier == Hardware.Tier.QUALITY
                                            ? 3_000 + random.nextInt(3_000)
                                            : 9_000 + random.nextInt(9_000);
                            main.postDelayed(nextGlide, pause);
                        })
                .start();
    }

    /** For the {@code dumpsys} line: whether the glides are running and how many have finished. */
    String state() {
        return "running=" + ambientRunning + " glides=" + glides;
    }
}
