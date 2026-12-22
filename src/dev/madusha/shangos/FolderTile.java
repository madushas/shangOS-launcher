package dev.madusha.shangos;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import java.util.List;

/**
 * The preview inside a folder tile: a 2x2 grid of up to four member app icons, using {@link
 * AppRepo}'s cached icon path (decoded in the background, never on the main thread). Missing cells
 * stay soft and empty. The surrounding tile owns the card, label, focus motion and keys.
 */
final class FolderTile extends View {
    private final Ui ui;
    private final AppRepo repo;
    private final float radius;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF cell = new RectF(), picture = new RectF();
    private final Rect source = new Rect();
    private final Path clipPath = new Path();
    private final Runnable redraw = this::invalidate;
    private final App[] members = new App[4];
    private int count;

    FolderTile(Context context, Ui ui, AppRepo repo, float radius) {
        super(context);
        this.ui = ui;
        this.repo = repo;
        this.radius = radius;
    }

    /** Shows up to the first four of {@code apps}; later icons fill the 2x2 cells in order. */
    void bind(List<App> apps) {
        count = 0;
        if (apps != null) {
            for (int i = 0; i < apps.size() && count < 4; i++) {
                App app = apps.get(i);
                if (app != null) members[count++] = app;
            }
        }
        for (int i = count; i < 4; i++) members[i] = null;
        for (int i = 0; i < count; i++) {
            String pkg = members[i].pkg;
            if (TileArtStore.cached(pkg) == null)
                TileArtStore.request(getContext(), pkg, TileArtFiles.MAX_WIDTH, redraw);
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (count == 0) return;
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float side = Math.min(w, h);
        float pad = side * .13f, gap = side * .07f;
        float cellW = (w - 2 * pad - gap) / 2f;
        float cellH = (h - 2 * pad - gap) / 2f;
        float corner = Math.max(1, ui.px(radius * .25f));
        paint.setShader(null);
        for (int i = 0; i < 4; i++) {
            float x = pad + (i % 2) * (cellW + gap);
            float y = pad + (i / 2) * (cellH + gap);
            cell.set(x, y, x + cellW, y + cellH);
            paint.setColor(i < count ? Theme.white(0x38) : Theme.white(0x14));
            c.drawRoundRect(cell, corner, corner, paint);
            if (i >= count) continue;
            Bitmap custom = TileArtStore.cached(members[i].pkg);
            if (custom != null) {
                int bw = custom.getWidth(), bh = custom.getHeight();
                float cover = Math.max(cellW / bw, cellH / bh);
                int srcW = Math.max(1, Math.min(bw, Math.round(cellW / cover)));
                int srcH = Math.max(1, Math.min(bh, Math.round(cellH / cover)));
                int srcX = (bw - srcW) / 2, srcY = (bh - srcH) / 2;
                source.set(srcX, srcY, srcX + srcW, srcY + srcH);
                picture.set(x, y, x + cellW, y + cellH);
                clipPath.reset();
                clipPath.addRoundRect(cell, corner, corner, Path.Direction.CW);
                int save = c.save();
                c.clipPath(clipPath);
                paint.setAlpha(255);
                c.drawBitmap(custom, source, picture, paint);
                c.restoreToCount(save);
                continue;
            }
            // Same precedence as a full tile: custom art (above), icon pack, bundled icon.
            Bitmap bitmap = IconPackLoader.icon(getContext(), members[i], redraw);
            if (bitmap == null) bitmap = repo.icon(members[i], redraw);
            if (bitmap == null) continue;
            float box = Math.min(cellW, cellH) * .66f;
            float ratio = Math.min(box / bitmap.getWidth(), box / bitmap.getHeight());
            float bw = bitmap.getWidth() * ratio, bh = bitmap.getHeight() * ratio;
            float cx = x + cellW / 2f, cy = y + cellH / 2f;
            picture.set(cx - bw / 2f, cy - bh / 2f, cx + bw / 2f, cy + bh / 2f);
            paint.setAlpha(255);
            c.drawBitmap(bitmap, null, picture, paint);
        }
    }
}
