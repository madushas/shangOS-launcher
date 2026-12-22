package dev.madusha.shangos;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;
import java.util.List;

/**
 * A few app icons in overlapping circles (the first on top), the hint that a shelf holds apps.
 * The pictures come from {@link AppRepo} and appear as they are read.
 */
final class IconStack extends View {
    /** Circle size and the distance between circle centres, in design units. */
    static final float SIZE = 20, STEP = 13;

    private final AppRepo repo;
    private final List<App> apps;
    private final Path[] circles;
    private final RectF[] frames;
    private final RectF fitted = new RectF();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Runnable redraw = this::invalidate;

    IconStack(Context context, Ui ui, AppRepo repo, List<App> apps) {
        super(context);
        this.repo = repo;
        this.apps = apps;
        circles = new Path[apps.size()];
        frames = new RectF[apps.size()];
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(1, ui.px(1.2f)));
        rim.setColor(Theme.white(0x66));
        for (int i = 0; i < apps.size(); i++) {
            float x = ui.px(i * STEP), d = ui.px(SIZE);
            frames[i] = new RectF(x, 0, x + d, d);
            circles[i] = new Path();
            circles[i].addOval(frames[i], Path.Direction.CW);
            String pkg = apps.get(i).pkg;
            if (TileArtStore.cached(pkg) == null)
                TileArtStore.request(context, pkg, TileArtFiles.MAX_WIDTH, redraw);
        }
    }

    /** Width in design units of a stack of {@code n} circles. */
    static float width(int n) {
        return n == 0 ? 0 : SIZE + (n - 1) * STEP;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        for (int i = apps.size() - 1; i >= 0; i--) {
            paint.setColor(Theme.CHIP);
            canvas.drawPath(circles[i], paint);
            // Highest precedence first: custom tile art, icon pack, bundled icon.
            Bitmap icon = TileArtStore.cached(apps.get(i).pkg);
            if (icon == null) icon = IconPackLoader.icon(getContext(), apps.get(i), redraw);
            if (icon == null) icon = repo.icon(apps.get(i), redraw);
            if (icon != null) {
                int bw = icon.getWidth(), bh = icon.getHeight();
                if (bw > 0 && bh > 0) {
                    // Fit inside the circle without stretching a 16:9 custom picture or a square icon.
                    float ratio =
                            Math.min(frames[i].width() / bw, frames[i].height() / bh);
                    float w = bw * ratio, h = bh * ratio;
                    fitted.set(
                            frames[i].centerX() - w / 2,
                            frames[i].centerY() - h / 2,
                            frames[i].centerX() + w / 2,
                            frames[i].centerY() + h / 2);
                    canvas.save();
                    canvas.clipPath(circles[i]);
                    canvas.drawBitmap(icon, null, fitted, paint);
                    canvas.restore();
                }
            }
            canvas.drawPath(circles[i], rim);
        }
    }
}
