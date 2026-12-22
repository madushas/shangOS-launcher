package dev.madusha.shangos;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;

/**
 * The picture behind the hero when an app has something to resume: the programme's artwork on one
 * opaque surface (never blended over the wallpaper as a second photograph), so it needs no overlay
 * views and no blur at draw time. Made once per programme from a small poster.
 */
final class Backdrop {
    private Backdrop() {}

    /** How much of the width, from the left, stays clear for the text. */
    static final float CLEAR = .32f;

    /**
     * {@code poster} scaled to cover {@code width} x {@code height} (cropped in the middle) on one
     * opaque surface, the same single-picture rule as {@link #wide}: the art fades into the surface
     * at the edges and the wallpaper never shows through it. {@code light} makes the surface pale so
     * the hero's dark text stays readable.
     */
    static Bitmap make(Bitmap poster, int width, int height, boolean light) {
        Bitmap out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        float scale =
                Math.max(width / (float) poster.getWidth(), height / (float) poster.getHeight());
        float w = poster.getWidth() * scale, h = poster.getHeight() * scale;
        c.save();
        c.translate((width - w) / 2f, (height - h) / 2f);
        c.scale(scale, scale);
        c.drawBitmap(poster, 0, 0, new Paint(Paint.FILTER_BITMAP_FLAG));
        c.restore();
        Paint mask = new Paint();
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        mask.setShader(
                new LinearGradient(
                        0,
                        0,
                        width,
                        0,
                        new int[] {
                            Theme.black(0x00),
                            Theme.black(0x00),
                            Theme.black(0xFF),
                            Theme.black(0xFF),
                            Theme.black(0x00)
                        },
                        new float[] {0, CLEAR / 2, .38f, .78f, 1},
                        Shader.TileMode.CLAMP));
        c.drawRect(0, 0, width, height, mask);
        mask.setShader(
                new LinearGradient(
                        0,
                        0,
                        0,
                        height,
                        new int[] {
                            Theme.black(0x00),
                            Theme.black(0xFF),
                            Theme.black(0xFF),
                            Theme.black(0x00)
                        },
                        new float[] {0, .28f, .56f, 1},
                        Shader.TileMode.CLAMP));
        c.drawRect(0, 0, width, height, mask);
        Paint surface = new Paint();
        surface.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OVER));
        surface.setShader(
                new LinearGradient(
                        0,
                        0,
                        0,
                        height,
                        new int[] {
                            light ? Theme.WHITE : Theme.BACKDROP,
                            light ? Tint.mix(Theme.WHITE, Theme.INK, .10f) : Theme.black(0xFF)
                        },
                        null,
                        Shader.TileMode.CLAMP));
        c.drawRect(0, 0, width, height, surface);
        // The surface itself fades at the far edges so the band meets the wallpaper softly.
        mask.setShader(
                new LinearGradient(
                        0,
                        0,
                        width,
                        0,
                        new int[] {
                            Theme.black(0x00), Theme.black(0xFF), Theme.black(0xFF), Theme.black(0x00)
                        },
                        new float[] {0, .10f, .90f, 1},
                        Shader.TileMode.CLAMP));
        c.drawRect(0, 0, width, height, mask);
        mask.setShader(
                new LinearGradient(
                        0,
                        0,
                        0,
                        height,
                        new int[] {
                            Theme.black(0x00), Theme.black(0xFF), Theme.black(0xFF), Theme.black(0x00)
                        },
                        new float[] {0, .18f, .62f, 1},
                        Shader.TileMode.CLAMP));
        c.drawRect(0, 0, width, height, mask);
        return out;
    }

    /** How much of the width, from the left, stays clear on the Content first Home. */
    static final float WIDE_CLEAR = .24f;

    /**
     * The Content first Home's picture: {@code poster} scaled to cover the whole {@code width} x
     * {@code height} screen on top of one opaque surface, so the art is the only picture visible
     * where it is drawn and the wallpaper never shows through it as a muddy second photo. The
     * surface is near-black on a dark wallpaper and pale on a pale one (so the hero's dark text
     * stays readable), the art fades into it towards the text column and the rows, and only the
     * far edges fade out to the wallpaper. Made once per programme from a small poster, like
     * {@link #make}.
     */
    static Bitmap wide(Bitmap poster, int width, int height, boolean light) {
        Bitmap out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        float scale =
                Math.max(width / (float) poster.getWidth(), height / (float) poster.getHeight());
        float w = poster.getWidth() * scale, h = poster.getHeight() * scale;
        c.save();
        c.translate(width - w, 0); // the right and the top edge stay: that is where the picture reads
        c.scale(scale, scale);
        c.drawBitmap(poster, 0, 0, new Paint(Paint.FILTER_BITMAP_FLAG));
        c.restore();
        Paint mask = new Paint();
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        // The art fades in to the right of the text column.
        mask.setShader(
                new LinearGradient(
                        0,
                        0,
                        width,
                        0,
                        new int[] {Theme.black(0x00), Theme.black(0x00), Theme.black(0xFF)},
                        new float[] {0, light ? .38f : WIDE_CLEAR, light ? .76f : .62f},
                        Shader.TileMode.CLAMP));
        c.drawRect(0, 0, width, height, mask);
        // and downwards into the surface behind the rows.
        mask.setShader(
                new LinearGradient(
                        0,
                        0,
                        0,
                        height,
                        new int[] {Theme.black(0xFF), Theme.black(0xFF), Theme.black(0x00)},
                        new float[] {0, .34f, .74f},
                        Shader.TileMode.CLAMP));
        c.drawRect(0, 0, width, height, mask);
        // One opaque surface underneath whatever the art left transparent: no wallpaper in it.
        Paint surface = new Paint();
        surface.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OVER));
        surface.setShader(
                new LinearGradient(
                        0,
                        0,
                        0,
                        height,
                        new int[] {
                            light ? Theme.WHITE : Theme.BACKDROP,
                            light ? Tint.mix(Theme.WHITE, Theme.INK, .08f) : Theme.black(0xFF)
                        },
                        null,
                        Shader.TileMode.CLAMP));
        c.drawRect(0, 0, width, height, surface);
        // Only the far edges meet the wallpaper; everything above stays one surface.
        mask.setShader(
                new LinearGradient(
                        0,
                        0,
                        0,
                        height,
                        new int[] {Theme.black(0xFF), Theme.black(0xFF), Theme.black(0x00)},
                        new float[] {0, .80f, 1f},
                        Shader.TileMode.CLAMP));
        c.drawRect(0, 0, width, height, mask);
        mask.setShader(
                new LinearGradient(
                        0,
                        0,
                        width,
                        0,
                        new int[] {Theme.black(0x00), Theme.black(0xFF)},
                        new float[] {0, .05f},
                        Shader.TileMode.CLAMP));
        c.drawRect(0, 0, width, height, mask);
        return out;
    }

    /**
     * A calm dark backdrop for an app with no banner picture: its own tint mixed towards the dark
     * surface, with the same bottom/left falloff so text and rows stay readable.
     */
    static Bitmap tint(int accent, int width, int height, boolean light) {
        Bitmap out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint();
        int top = light ? Tint.mix(accent, Theme.WHITE, .74f) : Tint.mix(accent, Theme.BACKDROP, .55f);
        int bottom =
                light ? Tint.mix(accent, Theme.WHITE, .90f) : Tint.mix(accent, Theme.BACKDROP, .86f);
        p.setShader(
                new LinearGradient(
                        0,
                        0,
                        width,
                        height,
                        new int[] {top, bottom},
                        null,
                        Shader.TileMode.CLAMP));
        c.drawRect(0, 0, width, height, p);
        if (light) {
            p.setShader(
                    new LinearGradient(
                            0,
                            0,
                            width,
                            0,
                            new int[] {Theme.white(0xB8), Theme.white(0x30), Theme.white(0x00)},
                            new float[] {0, .45f, .9f},
                            Shader.TileMode.CLAMP));
            c.drawRect(0, 0, width, height, p);
            p.setShader(
                    new LinearGradient(
                            0,
                            height * .55f,
                            0,
                            height,
                            new int[] {Theme.white(0x00), Theme.white(0x70)},
                            null,
                            Shader.TileMode.CLAMP));
            c.drawRect(0, 0, width, height, p);
        } else {
            p.setShader(
                    new LinearGradient(
                            0,
                            0,
                            width,
                            0,
                            new int[] {Theme.black(0xC0), Theme.black(0x40), Theme.black(0x00)},
                            new float[] {0, .45f, .85f},
                            Shader.TileMode.CLAMP));
            c.drawRect(0, 0, width, height, p);
            p.setShader(
                    new LinearGradient(
                            0,
                            height * .55f,
                            0,
                            height,
                            new int[] {Theme.black(0x00), Theme.black(0xB0)},
                            null,
                            Shader.TileMode.CLAMP));
            c.drawRect(0, 0, width, height, p);
        }
        return out;
    }
}
