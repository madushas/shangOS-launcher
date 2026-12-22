package dev.madusha.shangos;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * A tile's picture. Every app gets the same treatment, so Home looks like one design and needs no
 * list of known apps: a glass card tinted from the app's own icon, with its TV banner filling it
 * or, without one, its icon on a soft light. Pictures come from {@link AppRepo}, decoded off the
 * main thread; until they arrive only the tint shows.
 */
final class AppArt extends View {
    private final Ui ui;
    private final AppRepo repo;
    private final float radius;
    private final boolean calm;
    /** The app drawn; null while the tile is not bound to one. */
    private App app;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF bounds = new RectF();
    private final Runnable redraw = this::invalidate;
    private String requestedCustom;
    private int customRequest;
    private Shader tintShader, sheen, glow;
    private int tintedWith = Integer.MIN_VALUE;

    AppArt(Context context, Ui ui, AppRepo repo) {
        this(context, ui, repo, TileShape.current().radius(Metrics.RADIUS), false);
    }

    /** A picture with its own corner radius (Content first's small source badge, for example). */
    AppArt(Context context, Ui ui, AppRepo repo, float radius) {
        this(context, ui, repo, radius, false);
    }

    AppArt(Context context, Ui ui, AppRepo repo, App app) {
        this(context, ui, repo, TileShape.current().radius(Metrics.RADIUS), false);
        this.app = app;
    }

    AppArt(Context context, Ui ui, AppRepo repo, App app, float radius) {
        this(context, ui, repo, radius, false);
        this.app = app;
    }

    AppArt(Context context, Ui ui, AppRepo repo, float radius, boolean calm) {
        super(context);
        this.ui = ui;
        this.repo = repo;
        this.radius = radius;
        this.calm = calm;
    }

    AppArt(Context context, Ui ui, AppRepo repo, App app, float radius, boolean calm) {
        this(context, ui, repo, radius, calm);
        this.app = app;
    }

    /** The tile shows another app: it is drawn again from its own picture and tint. */
    void rebind(App item) {
        app = item;
        requestedCustom = null;
        customRequest++;
        tintedWith = Integer.MIN_VALUE;
        invalidate();
    }

    private void onCustomLoaded(App target, int token) {
        if (token != customRequest || app != target) return;
        requestedCustom = null; // resolved; a later cache eviction may request again
        if (!isAttachedToWindow()) return;
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        requestedCustom = null;
        customRequest++;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        tintedWith = Integer.MIN_VALUE; // the shaders depend on the size
        sheen =
                new LinearGradient(
                        0,
                        0,
                        0,
                        h,
                        new int[] {Theme.white(0x22), Theme.white(0x00), Theme.black(0x16)},
                        new float[] {0, .46f, 1},
                        Shader.TileMode.CLAMP);
        glow =
                new RadialGradient(
                        w / 2f, h / 2f, h * .8f, Theme.white(0x30), Theme.white(0x00), Shader.TileMode.CLAMP);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (app == null) return;
        float w = getWidth(), h = getHeight();
        float r = Math.min(ui.px(radius), Math.min(w, h) / 2f);
        int accent = repo.accent(app, redraw);
        if (accent != tintedWith) {
            int[] colours = calm ? Tint.calmGradient(accent) : Tint.gradient(accent);
            tintShader =
                    new LinearGradient(0, 0, 0, h, colours[0], colours[1], Shader.TileMode.CLAMP);
            tintedWith = accent;
        }
        bounds.set(0, 0, w, h);
        paint.setShader(tintShader);
        c.drawRoundRect(bounds, r, r, paint);
        Bitmap custom = TileArtStore.cached(app.pkg);
        if (custom != null) {
            requestedCustom = null;
            drawCover(c, custom, w, h, 1f);
        } else {
            if (requestedCustom == null || !requestedCustom.equals(app.pkg)) {
                requestedCustom = app.pkg;
                final App target = app;
                final int token = ++customRequest;
                TileArtStore.request(
                        getContext(),
                        app.pkg,
                        TileArtFiles.MAX_WIDTH,
                        () -> onCustomLoaded(target, token));
            }
            // Precedence: custom tile art (above), then the chosen icon pack, then the app's own
            // banner or icon. The pack's icon replaces the banner too: choosing a pack should be
            // visible on every app.
            Bitmap packed = IconPackLoader.icon(getContext(), app, redraw);
            if (packed != null) {
                paint.setShader(glow);
                c.drawRoundRect(bounds, r, r, paint);
                float box = Math.min(ui.px(48), Math.min(w, h) * .72f);
                drawFitted(c, packed, box, box, 1f);
            } else if (repo.hasBanner(app)) {
                // Fill the card instead of letterboxing a non-16:9 banner; until it arrives show
                // the icon on the tint rather than a blank slab.
                Bitmap banner = repo.banner(app, redraw);
                if (banner != null) drawCover(c, banner, w, h, 1f);
                else {
                    paint.setShader(glow);
                    c.drawRoundRect(bounds, r, r, paint);
                    Bitmap icon = repo.icon(app, redraw);
                    if (icon != null) {
                        float box = Math.min(ui.px(40), Math.min(w, h) * .62f);
                        drawFitted(c, icon, box, box, .9f);
                    }
                }
            } else {
                paint.setShader(glow);
                c.drawRoundRect(bounds, r, r, paint);
                Bitmap icon = repo.icon(app, redraw);
                if (icon != null) {
                    float box = Math.min(ui.px(48), Math.min(w, h) * .72f);
                    drawFitted(c, icon, box, box, 1f);
                }
            }
        }
        paint.setShader(sheen);
        bounds.set(0, 0, w, h);
        c.drawRoundRect(bounds, r, r, paint);
        paint.setShader(null);
    }

    /** Fills the tile with {@code bitmap}, cropping the centre (no tinted letterbox bars). */
    private void drawCover(Canvas c, Bitmap bitmap, float w, float h, float alpha) {
        float ratio = Math.max(w / bitmap.getWidth(), h / bitmap.getHeight());
        float bw = bitmap.getWidth() * ratio, bh = bitmap.getHeight() * ratio;
        bounds.set(
                (w - bw) / 2f,
                (h - bh) / 2f,
                (w + bw) / 2f,
                (h + bh) / 2f);
        paint.setShader(null);
        paint.setAlpha(Math.round(255 * alpha));
        c.drawBitmap(bitmap, null, bounds, paint);
        paint.setAlpha(255);
    }

    /**
     * Draws {@code bitmap} as large as fits in a box of {@code boxW} x {@code boxH}, centred on the
     * tile.
     */
    private void drawFitted(Canvas c, Bitmap bitmap, float boxW, float boxH, float alpha) {
        float ratio = Math.min(boxW / bitmap.getWidth(), boxH / bitmap.getHeight());
        float bw = bitmap.getWidth() * ratio, bh = bitmap.getHeight() * ratio;
        bounds.set(
                (getWidth() - bw) / 2,
                (getHeight() - bh) / 2,
                (getWidth() + bw) / 2,
                (getHeight() + bh) / 2);
        paint.setShader(null);
        paint.setAlpha(Math.round(255 * alpha));
        c.drawBitmap(bitmap, null, bounds, paint);
        paint.setAlpha(255);
    }
}

/** A separate compositor layer keeps the icon display list static during focus. */
