package dev.madusha.shangos;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

/**
 * One Content first card row: cards are 16:9 with their artwork, a strong bottom shade, title,
 * caption and progress bar; the row scrolls sideways as focus moves and the page around it answers
 * through {@link Host}. A row is configured by its id from {@link HomeRows}: {@code continue} shows
 * live Now Playing first, then Watch Next programmes, the inline access prompt and (when no
 * separate recently-opened row exists) mixed recent apps; {@code recent} shows only recently opened
 * apps. Collection is split into {@link NowPlayingSource}, {@link WatchNextSource} and {@link
 * RecentSource}; the rendering, focus and scrolling are shared here.
 */
final class WatchRail {
    /** What the row asks of the page around it. */
    interface Host {
        /** Card {@code index} (showing {@code item}) of {@code row} has focus. */
        void focused(WatchRail row, ContentItem item, int index);

        /** OK on a card; {@code origin} is the card its window grows out of. */
        void open(ContentItem item, View origin);

        /** Up on a card whose middle is at screen pixel {@code x}; true if handled. */
        boolean up(WatchRail row, float x);

        /** Down on card {@code index}: true if something below takes the focus. */
        boolean down(WatchRail row, int index);

        /** The list changed (or Continue finished loading); {@code items} is what the row shows. */
        void loaded(WatchRail row, List<ContentItem> items);

        /** True when {@code row} is the currently displayed rail window. */
        boolean displayed(WatchRail row);

        /** The focused card disappeared because the row became empty. */
        void focusLost(WatchRail row);
    }

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Feedback feedback;
    private final NowPlayingSession session;
    private final boolean light;
    private final boolean continueRow, mixedRecent;
    private final Host host;
    private final FrameLayout window, track;
    private final TextView heading;
    private final TextView empty;
    private final ArrayList<ContentItem> items = new ArrayList<>();
    private final ArrayList<ContentItem> base = new ArrayList<>();
    private final ArrayList<View> cells = new ArrayList<>();
    private String shown;
    private float scroll;
    private View nowPlayingFill;
    private boolean loadDone;

    WatchRail(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Feedback feedback,
            boolean light,
            NowPlayingSession session,
            String row,
            boolean mixedRecent,
            Host host) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.repo = repo;
        this.feedback = feedback;
        this.light = light;
        this.session = session;
        this.continueRow = HomeRows.CONTINUE.equals(row);
        this.mixedRecent = mixedRecent;
        this.host = host;
        window = new FrameLayout(activity);
        window.setClipChildren(false);
        window.setClipToPadding(false);
        heading =
                ContentHeading.make(
                        ui, light, ui.string(R.string.content_heading_continue_watching));
        heading.setVisibility(View.GONE);
        window.addView(heading, ui.pos(400, ContentLayout.labelH(), Metrics.INSET, 0));
        track = new FrameLayout(activity);
        track.setClipChildren(false);
        window.addView(
                track, ui.pos(960, ContentLayout.cardH() + 24, 0, ContentLayout.railTrackY()));
        empty =
                ui.text(
                        R.string.content_heading_empty_rail,
                        Metrics.BODY,
                        Theme.text(light, 0x99),
                        "sans-serif");
        empty.setVisibility(View.GONE);
        window.addView(
                empty,
                ui.pos(
                        600,
                        20,
                        Metrics.INSET + 4,
                        ContentLayout.railTrackY() + ContentLayout.cardH() / 2 - 10));
    }

    /** The row with its title; the caller places it at {@link ContentLayout#cardsLabelY}. */
    View view() {
        return window;
    }

    int count() {
        return cells.size();
    }

    /** True for the Continue watching row (Now Playing, programmes, access card). */
    boolean isContinueRow() {
        return continueRow;
    }

    /** True when this row shows the empty-state sentence instead of being omitted. */
    boolean showsEmpty() {
        return continueRow && cells.isEmpty();
    }

    ContentItem item(int index) {
        return index >= 0 && index < items.size() ? items.get(index) : null;
    }

    ContentItem first() {
        return items.isEmpty() ? null : items.get(0);
    }

    ContentItem nowPlayingItem() {
        ContentItem first = first();
        return first != null && first.kind == ContentItem.NOW_PLAYING ? first : null;
    }

    /** Gives focus to card {@code index} (clamped). */
    boolean focus(int index) {
        if (cells.isEmpty()) return false;
        return cells.get(Math.max(0, Math.min(index, cells.size() - 1))).requestFocus();
    }

    /** Focuses the card nearest screen x. */
    boolean focusNearest(float x) {
        if (cells.isEmpty()) return false;
        int best = 0;
        float distance = Float.MAX_VALUE;
        int[] at = new int[2];
        for (int i = 0; i < cells.size(); i++) {
            View c = cells.get(i);
            c.getLocationOnScreen(at);
            float d = Math.abs(at[0] + c.getWidth() / 2f - x);
            if (d < distance) {
                distance = d;
                best = i;
            }
        }
        return cells.get(best).requestFocus();
    }

    // ---- reading the list ----

    /** Reads this row's sources again off the main thread and shows what changed. */
    void load() {
        final Context app = activity.getApplicationContext();
        WidgetBoard.IO.execute(() -> {
            ArrayList<ContentItem> list = collect(app);
            window.post(() -> {
                base.clear();
                base.addAll(list);
                loadDone = true;
                syncNowPlaying(true);
            });
        });
    }

    boolean loadDone() {
        return loadDone;
    }

    /** Rebuilds the row after a session change (metadata, play state, transport availability). */
    void syncNowPlaying() {
        syncNowPlaying(false);
    }

    private void syncNowPlaying(boolean loadFinished) {
        if (window == null || !window.isAttachedToWindow()) return;
        ArrayList<ContentItem> list = new ArrayList<>();
        if (continueRow) {
            ContentItem nowPlaying = NowPlayingSource.item(ui, session, prefs, repo);
            if (nowPlaying != null) list.add(nowPlaying);
        }
        list.addAll(base);
        boolean changed = show(list);
        // Continue always reports its finished load so programmes/auto-focus stay valid; other rows
        // notify only when their content changed or when they are the displayed row.
        if (changed || host.displayed(this) || (continueRow && loadFinished))
            host.loaded(this, items);
    }

    private ArrayList<ContentItem> collect(Context context) {
        ArrayList<ContentItem> out = new ArrayList<>();
        if (!continueRow) {
            RecentSource.add(context, prefs, repo, out, Collections.emptySet());
            return out;
        }
        boolean listings = WatchNextSource.listings(context);
        HashSet<String> withPrograms = new HashSet<>();
        if (listings) WatchNextSource.add(context, prefs, repo, out, withPrograms);
        if (mixedRecent) RecentSource.add(context, prefs, repo, out, withPrograms);
        if (!listings
                && WatchNextSource.exists(context)
                && KidPolicy.isAdult(prefs.currentProfile())) out.add(ContentItem.allow(ui));
        return out;
    }

    // ---- the cards ----

    /**
     * Builds the cards again, only when the list changed, keeping focus on the same place. Returns
     * true when the row was rebuilt.
     */
    private boolean show(ArrayList<ContentItem> list) {
        if (!window.isAttachedToWindow()) return false;
        StringBuilder id = new StringBuilder();
        for (ContentItem i : list) id.append(i.key).append(';');
        if (id.toString().equals(shown)) return false;
        shown = id.toString();
        int focused = -1;
        for (int i = 0; i < cells.size(); i++) if (cells.get(i).hasFocus()) focused = i;
        track.removeAllViews();
        cells.clear();
        items.clear();
        items.addAll(list);
        nowPlayingFill = null;
        boolean content = false, apps = false;
        for (ContentItem i : list) {
            if (i.kind == ContentItem.PROGRAMME) content = true;
            if (i.kind == ContentItem.APP) apps = true;
        }
        boolean nowPlaying = !list.isEmpty() && list.get(0).kind == ContentItem.NOW_PLAYING;
        String title;
        if (!continueRow) title = ui.string(R.string.content_heading_recently_opened);
        else
            title =
                    content
                            ? ui.string(R.string.content_heading_continue_watching)
                            : nowPlaying
                                    ? ui.string(R.string.content_heading_now_playing)
                                    : apps
                                            ? ui.string(
                                                    R.string.content_heading_recently_opened)
                                            : ui.string(
                                                    R.string.content_heading_continue_watching);
        heading.setText(title);
        heading.setVisibility(list.isEmpty() ? View.GONE : View.VISIBLE);
        empty.setVisibility(list.isEmpty() && continueRow ? View.VISIBLE : View.GONE);
        float step = ContentLayout.cardW() + ContentLayout.cardGap();
        for (int i = 0; i < list.size(); i++) {
            View cell = card(list.get(i), i);
            cells.add(cell);
            track.addView(
                    cell,
                    ui.pos(
                            ContentLayout.cardW(),
                            ContentLayout.cardH(),
                            Metrics.INSET + i * step,
                            0));
        }
        scroll = ContentLayout.scrollFor(Math.max(0, focused), cells.size(), scroll);
        track.setTranslationX(-ui.px(scroll));
        if (focused >= 0) {
            if (!cells.isEmpty()) cells.get(Math.min(focused, cells.size() - 1)).requestFocus();
            else host.focusLost(this);
        }
        return true;
    }

    private View card(ContentItem item, int index) {
        final float w = ContentLayout.cardW(), h = ContentLayout.cardH();
        FrameLayout cell = new FrameLayout(activity);
        cell.setClipChildren(false);
        final FrameLayout face = new FrameLayout(activity);
        face.setClipToOutline(true);
        face.setElevation(ui.px(2));
        face.setBackground(ui.shape(Theme.surface(ui.oled()), Metrics.CONTENT_RADIUS));
        cell.addView(face, ui.pos(w, h, 0, 0));
        ImageView poster = null;
        if (item.kind == ContentItem.ALLOW) {
            Glyph g = new Glyph(activity).kind("tv").color(Theme.text(light, 0xD9));
            face.addView(g, ui.pos(26, 26, (w - 26) / 2, h / 2 - 26));
            TextView t =
                    ui.line(
                            R.string.content_watch_next_allow,
                            Metrics.CAPTION,
                            Theme.text(light, 0xD9),
                            "sans-serif-medium");
            t.setGravity(Gravity.CENTER);
            face.addView(t, ui.pos(w, 16, 0, h / 2 + 4));
            TextView hint =
                    ui.line(
                            R.string.content_watch_next_read,
                            Metrics.MICRO,
                            Theme.text(light, 0x99),
                            "sans-serif");
            hint.setGravity(Gravity.CENTER);
            face.addView(hint, ui.pos(w, 14, 0, h / 2 + 20));
        } else {
            // Base picture: app art, or a calm neutral card with a glyph for programmes / sessions.
            if (item.kind == ContentItem.APP && repo.app(item.pkg) != null) {
                face.addView(
                        new AppArt(
                                activity,
                                ui,
                                repo,
                                repo.app(item.pkg),
                                Metrics.CONTENT_RADIUS,
                                true),
                        new FrameLayout.LayoutParams(-1, -1));
            } else {
                View baseArt = new View(activity);
                baseArt.setBackground(ui.shape(Theme.surface(ui.oled()), Metrics.CONTENT_RADIUS));
                face.addView(baseArt, new FrameLayout.LayoutParams(-1, -1));
                Glyph fallback =
                        new Glyph(activity)
                                .kind(item.kind == ContentItem.NOW_PLAYING ? "note" : "tv")
                                .color(Theme.white(0x38));
                face.addView(fallback, ui.pos(34, 34, (w - 34) / 2, h / 2 - 30));
            }
            poster = new ImageView(activity);
            poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
            face.addView(poster, new FrameLayout.LayoutParams(-1, -1));
            if (item.kind == ContentItem.NOW_PLAYING && session != null) {
                Bitmap art = session.artBitmap();
                if (art != null) poster.setImageBitmap(art);
                else if (item.art != null) showPoster(item.art, poster);
            } else if (item.kind == ContentItem.PROGRAMME && item.art != null) {
                showPoster(item.art, poster);
            }
            View shade = new View(activity);
            shade.setBackground(
                    new GradientDrawable(
                            GradientDrawable.Orientation.TOP_BOTTOM,
                            new int[] {Theme.black(0x00), Theme.black(0x66), Theme.black(0xE6)}));
            face.addView(shade, new FrameLayout.LayoutParams(-1, -1));
            TextView title =
                    ui.line(
                            item.title,
                            ContentLayout.CARD_TITLE_TEXT,
                            Color.WHITE,
                            "sans-serif-semibold");
            face.addView(
                    title,
                    ui.pos(
                            w - 2 * ContentLayout.CARD_PAD,
                            ContentLayout.cardTitleH(),
                            ContentLayout.CARD_PAD,
                            ContentLayout.cardTitleY()));
            TextView line =
                    ui.line(
                            item.caption(),
                            ContentLayout.CARD_CAPTION_TEXT,
                            Theme.textWhite(0xB8),
                            "sans-serif");
            face.addView(
                    line,
                    ui.pos(
                            w - 2 * ContentLayout.CARD_PAD,
                            ContentLayout.cardCaptionH(),
                            ContentLayout.CARD_PAD,
                            ContentLayout.cardCaptionY()));
            if (item.progress >= 0) {
                View bar = new View(activity);
                bar.setBackground(ui.shape(Theme.white(0x59), 1.5f));
                face.addView(
                        bar,
                        ui.pos(w - 20, ContentLayout.CARD_BAR_H, 10, ContentLayout.cardBarY()));
                View done = new View(activity);
                done.setBackground(ui.shape(Color.WHITE, 1.5f));
                face.addView(
                        done,
                        ui.pos(
                                (w - 20) * item.progress,
                                ContentLayout.CARD_BAR_H,
                                10,
                                ContentLayout.cardBarY()));
                if (item.kind == ContentItem.NOW_PLAYING) nowPlayingFill = done;
            }
        }
        final GradientDrawable rim = ui.shape(Color.TRANSPARENT, Metrics.CONTENT_RADIUS);
        rim.setStroke(ui.px(1.8f), Theme.white(0xFF));
        rim.setAlpha(0);
        face.setForeground(rim);
        face.setPivotX(ui.px(w / 2));
        face.setPivotY(ui.px(h / 2));
        if (poster != null) {
            poster.setPivotX(ui.px(w / 2));
            poster.setPivotY(ui.px(h / 2));
            cell.setTag(poster);
        }
        ui.focus(cell);
        cell.setContentDescription(describe(item));
        A11y.decorateChildren(cell); // one card, one stop
        cell.setOnFocusChangeListener(
                (v, focused) -> focusChanged(item, index, face, rim, cell, focused));
        cell.setOnClickListener(v -> host.open(item, face));
        cell.setOnKeyListener((v, code, event) -> key(index, v, code, event));
        return cell;
    }

    private void focusChanged(
            ContentItem item,
            int index,
            View face,
            GradientDrawable rim,
            View cell,
            boolean focused) {
        face.animate().cancel();
        float scale = focused ? 1.10f : 1f;
        float ty = focused ? -ui.px(2.5f) : 0;
        if (feedback.motion())
            face.animate()
                    .scaleX(scale)
                    .scaleY(scale)
                    .translationY(ty)
                    .setDuration(focused ? 420 : 280)
                    .setInterpolator(focused ? Motion.WIDGET : Motion.EASE)
                    .start();
        else {
            face.setScaleX(scale);
            face.setScaleY(scale);
            face.setTranslationY(ty);
        }
        Object tag = cell.getTag();
        if (tag instanceof ImageView) {
            ImageView art = (ImageView) tag;
            art.animate().cancel();
            float zoom = focused ? 1.05f : 1f;
            if (feedback.motion())
                art.animate()
                        .scaleX(zoom)
                        .scaleY(zoom)
                        .setDuration(420)
                        .setInterpolator(Motion.EASE)
                        .start();
            else {
                art.setScaleX(zoom);
                art.setScaleY(zoom);
            }
        }
        face.setElevation(ui.px(focused ? 14 : 2));
        rim.setAlpha(focused ? 255 : 0);
        cell.setTranslationZ(ui.px(focused ? 20 : 0));
        if (!focused) return;
        feedback.step(index);
        reveal(index);
        host.focused(this, item, index);
    }

    /** A card's one spoken line: what it is, plus its meta, time left or progress. */
    private String describe(ContentItem item) {
        StringBuilder out = new StringBuilder(item.title);
        if (item.meta != null && !item.meta.isEmpty()) out.append(", ").append(item.meta);
        if (item.left != null && !item.left.isEmpty()) out.append(", ").append(item.left);
        if (item.progress >= 0)
            out.append(", ")
                    .append(
                            ui.string(
                                    R.string.content_progress_description,
                                    Math.round(item.progress * 100)));
        return out.toString();
    }

    /** Updates the live now-playing progress in place without rebuilding the row. */
    void updateNowPlayingProgress(float progress) {
        if (nowPlayingFill == null) return;
        View parent = (View) nowPlayingFill.getParent();
        if (parent == null) return;
        float w = ContentLayout.cardW() - 20;
        nowPlayingFill.getLayoutParams().width = ui.px(w * Math.max(0, Math.min(1, progress)));
        nowPlayingFill.requestLayout();
    }

    /** The d-pad on a card: sideways along the row, Up to the apps, Down to what is below. */
    private boolean key(int index, View card, int code, KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                // The rail is laid out in the reading direction: in RTL, left is the next card.
                int step =
                        Direction.logical(code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1, ui.rtl());
                int to = index + step;
                if (to >= 0 && to < cells.size()) cells.get(to).requestFocus();
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                int[] at = new int[2];
                card.getLocationOnScreen(at);
                if (!host.up(this, at[0] + card.getWidth() / 2f)) card.requestFocus();
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (!host.down(this, index)) card.requestFocus();
                return true;
            default:
                return false;
        }
    }

    /** Scrolls the row so card {@code index} is fully on screen. */
    private void reveal(int index) {
        float target = ContentLayout.scrollFor(index, cells.size(), scroll);
        if (target == scroll) return;
        scroll = target;
        track.animate().cancel();
        if (feedback.motion())
            track.animate()
                    .translationX(-ui.px(target))
                    .setDuration(420)
                    .setInterpolator(Motion.EASE)
                    .start();
        else track.setTranslationX(-ui.px(target));
    }

    /** Fills a card's picture: at once if it is decoded already, else when it has loaded. */
    private void showPoster(String link, ImageView view) {
        int width = ui.px(ContentLayout.cardW()) * 2;
        Bitmap cached = Posters.cached(link, width);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        Posters.load(
                activity,
                prefs,
                view,
                link,
                width,
                result -> {
                    view.setImageBitmap(result);
                    view.setAlpha(0f);
                    view.animate().alpha(1).setDuration(feedback.motion() ? 320 : 0).start();
                });
    }
}
