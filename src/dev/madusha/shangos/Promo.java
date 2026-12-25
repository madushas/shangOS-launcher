package dev.madusha.shangos;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.ArrayList;

/**
 * QA and promo films: am start -n dev.madusha.shangos/.MainActivity --es shangos.demo promo|off
 * fills the widgets with made-up content, not saved: the weather in Miami, three Up Next videos
 * whose pictures are shangOS's own CC0 wallpapers, a song with drawn artwork, and consoles on HDMI
 * ports (also on a stick, which has none).
 */
final class Promo {
    static volatile boolean on;

    /**
     * The only writer of {@link #on}. Does nothing outside the debug build, so release builds can
     * never show demo content.
     */
    static void set(boolean value) {
        if (!Flavor.DEBUG) return;
        on = value;
        if (value) start();
    }

    /**
     * Widget order for the film: Up Next and Weather, then Inputs with Now Playing, then Control.
     * Smart Home is left out: on a real TV it would show the owner's own home.
     */
    static final String[] ORDER = {"upnext", "weather", "clock", "music", "inputs", "control"};

    static final double[] MIAMI = {25.77, -80.19};

    /** {title, line, detail, wallpaper, progress} */
    static final Object[][] VIDEOS = {
        {
            "promo_video_1_title",
            "promo_video_1_line",
            "promo_video_1_detail",
            R.drawable.wp_aurora,
            .62f
        },
        {
            "promo_video_2_title",
            "promo_video_2_line",
            "promo_video_2_detail",
            R.drawable.wp_doha,
            .0f
        },
        {
            "promo_video_3_title",
            "promo_video_3_line",
            "promo_video_3_detail",
            R.drawable.wp_horizon,
            .86f
        },
        {
            "promo_video_4_title",
            "promo_video_4_line",
            "promo_video_4_detail",
            R.drawable.wp_calm_dusk,
            .35f
        },
    };

    /** Sample apps shown only by the debug demo; clearly generic labels and drawn icons. */
    static final Object[][] APPS = {
        {"demo.music", "demo_app_music", "note", 0xFFE858A8},
        {"demo.movies", "demo_app_movies", "play", 0xFF7B5CE6},
        {"demo.live", "demo_app_live", "tv", 0xFFD9573F},
        {"demo.games", "demo_app_games", "gamepad", 0xFF2FA36B},
        {"demo.photos", "demo_app_photos", "sun", 0xFF3B8FD1},
        {"demo.news", "demo_app_news", "box", 0xFFB8722C},
        {"demo.podcasts", "demo_app_podcasts", "speaker", 0xFF8A62D6},
        {"demo.fitness", "demo_app_fitness", "quick", 0xFF3FA6A0},
    };

    static boolean isDemo(String pkg) {
        if (!on || pkg == null) return false;
        for (Object[] row : APPS) if (pkg.equals(row[0])) return true;
        return false;
    }

    /** The demo apps, labelled in the current language. */
    static ArrayList<App> apps(Words words) {
        ArrayList<App> out = new ArrayList<>();
        for (Object[] row : APPS) {
            String pkg = (String) row[0];
            out.add(
                    new App(
                            pkg,
                            words.stringName((String) row[1]),
                            new ComponentName(pkg, pkg + ".Main")));
        }
        return out;
    }

    /** One demo app by package, or null if it is not one of the demo set. */
    static App app(Words words, String pkg) {
        if (!on || pkg == null) return null;
        for (Object[] row : APPS)
            if (pkg.equals(row[0]))
                return new App(
                        pkg,
                        words.stringName((String) row[1]),
                        new ComponentName(pkg, pkg + ".Main"));
        return null;
    }

    /** A drawn, fictional app icon for the demo: a coloured rounded square with a white glyph. */
    static Bitmap appIcon(Context context, String pkg, int size) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Object[] row = null;
        for (Object[] r : APPS) if (pkg.equals(r[0])) row = r;
        int color = row == null ? Tint.NEUTRAL : (Integer) row[3];
        p.setColor(color);
        float r = size * .24f;
        c.drawRoundRect(0, 0, size, size, r, r, p);
        if (row != null) {
            Glyph g = new Glyph(context).kind((String) row[2]).color(0xFFFFFFFF);
            g.measure(
                    View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY));
            g.layout(0, 0, size, size);
            g.draw(c);
        }
        return b;
    }

    static final String SONG = "promo_song", ARTIST = "promo_artist", SOURCE = "promo_source";
    static final long SONG_LENGTH = 412000, SONG_START = 38000;
    static long since = 0, offset = SONG_START;
    static boolean playing = true;

    static long position() {
        long p = offset + (playing ? android.os.SystemClock.elapsedRealtime() - since : 0);
        return Math.min(SONG_LENGTH, p);
    }

    static void toggle() {
        offset = position();
        since = android.os.SystemClock.elapsedRealtime();
        playing = !playing;
    }

    static void start() {
        since = android.os.SystemClock.elapsedRealtime();
        offset = SONG_START;
        playing = true;
    }

    /** Square cover art for the song: a warm dusk gradient with a low sun and its reflection. */
    static Bitmap artwork(int size) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(
                new LinearGradient(
                        0,
                        0,
                        0,
                        size,
                        new int[] {0xFF2B1B5A, 0xFFB1416B, 0xFFF59E5B, 0xFFFFD08A},
                        new float[] {0, .45f, .72f, 1},
                        Shader.TileMode.CLAMP));
        c.drawRect(0, 0, size, size, p);
        p.setShader(null);
        p.setColor(0xFFFFF1D6);
        c.drawCircle(size * .5f, size * .66f, size * .17f, p);
        p.setColor(0xFF3A1F4F);
        c.drawRect(0, size * .7f, size, size, p);
        p.setColor(0x66FFE2B0);
        for (int i = 0; i < 5; i++) {
            float y = size * (.74f + i * .045f), w = size * (.22f - i * .035f);
            c.drawRoundRect(
                    size * .5f - w,
                    y,
                    size * .5f + w,
                    y + size * .012f,
                    size * .006f,
                    size * .006f,
                    p);
        }
        return b;
    }
}
