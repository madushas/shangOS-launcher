package dev.madusha.shangos;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;

/**
 * The soft picture behind the hero when an app has something to resume: the programme's artwork,
 * fading out to the left (where the text is) and downwards (into the wallpaper), so it needs no
 * overlay views and no blur at draw time. Made once per programme from a small poster.
 */
final class Backdrop {
    private Backdrop() {}

    /** How much of the width, from the left, stays clear for the text. */
    static final float CLEAR = .32f;

    /**
     * {@code poster} scaled to cover {@code width} x {@code height} (cropped in the middle), with
     * its alpha faded left to right and top to bottom.
     */
    static Bitmap make(Bitmap poster, int width, int height) {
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
                        new int[] {Theme.black(0x00), Theme.black(0x00), Theme.black(0xFF)},
                        new float[] {0, CLEAR, 1},
                        Shader.TileMode.CLAMP));
        c.drawRect(0, 0, width, height, mask);
        mask.setShader(
                new LinearGradient(
                        0,
                        0,
                        0,
                        height,
                        new int[] {Theme.black(0x00), Theme.black(0xFF), Theme.black(0xB3), Theme.black(0x00)},
                        new float[] {0, .28f, .6f, 1},
                        Shader.TileMode.CLAMP));
        c.drawRect(0, 0, width, height, mask);
        return out;
    }

    /** How much of the width, from the left, stays clear on the Content first Home. */
    static final float WIDE_CLEAR = .16f;

    /**
     * The Content first Home's picture: {@code poster} scaled to cover the whole {@code width} x
     * {@code height} screen, faded out to the left (where the text is) and downwards (where the
     * rows are), so the wallpaper shows through at both and no overlay view is needed. Made once
     * per programme from a small poster, like {@link #make}.
     */
    static Bitmap wide(Bitmap poster, int width, int height) {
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
        mask.setShader(
                new LinearGradient(
                        0,
                        0,
                        width,
                        0,
                        new int[] {Theme.black(0x00), Theme.black(0x00), Theme.black(0xFF)},
                        new float[] {0, WIDE_CLEAR, .54f},
                        Shader.TileMode.CLAMP));
        c.drawRect(0, 0, width, height, mask);
        mask.setShader(
                new LinearGradient(
                        0,
                        0,
                        0,
                        height,
                        new int[] {Theme.black(0xFF), Theme.black(0xE6), Theme.black(0x00)},
                        new float[] {0, .4f, .78f},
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
