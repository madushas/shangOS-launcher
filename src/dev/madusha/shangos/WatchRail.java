package dev.madusha.shangos;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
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
import java.util.HashSet;
import java.util.List;

/**
 * The Continue watching row of the Content first Home: one card for each programme Android TV's
 * Watch Next list holds (newest first), then the apps you used most recently, plus a card that
 * asks for access to the list while it is not given. Cards are 16:9 with the programme's picture,
 * its title and how much is left. The row scrolls sideways as focus moves, and the page around it
 * answers through {@link Host}: what the hero shows, where Up and Down lead, what OK opens.
 */
final class WatchRail {
    /** What the row asks of the page around it. */
    interface Host {
        /** Card {@code index} (showing {@code item}) has focus. */
        void focused(ContentItem item, int index);

        /** OK on a card; {@code origin} is the card its window grows out of. */
        void open(ContentItem item, View origin);

        /** The view above a card whose middle is at screen pixel {@code x}, or null. */
        View up(float x);

        /** Down on a card: true if something below takes the focus. */
        boolean down(int index);

        /** The list was read again; {@code items} is what the row shows now. */
        void loaded(List<ContentItem> items);
    }

    private static final int MAX = 10;
    private static final int RECENT = 6;

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Feedback feedback;
    private final boolean light;
    private final Host host;
    private final FrameLayout window, track;
    private final TextView empty;
    private final ArrayList<ContentItem> items = new ArrayList<>();
    private final ArrayList<View> cells = new ArrayList<>();
    private String shown;
    private float scroll;

    WatchRail(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Feedback feedback,
            boolean light,
            Host host) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.repo = repo;
        this.feedback = feedback;
        this.light = light;
        this.host = host;
        window = new FrameLayout(activity);
        window.setClipChildren(false);
        window.setClipToPadding(false);
        TextView label = ContentHeading.make(ui, light, "Continue watching");
        window.addView(label, ui.pos(300, ContentLayout.LABEL_H, Metrics.INSET, 0));
        track = new FrameLayout(activity);
        track.setClipChildren(false);
        window.addView(
                track,
                ui.pos(
                        960,
                        ContentLayout.cardH() + 24,
                        0,
                        ContentLayout.railTrackY()));
        empty =
                ui.text(
                        "Shows and videos you start will appear here.",
                        Metrics.BODY,
                        Theme.ink(light, 0x99),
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

    /** Gives focus to card {@code index} (the nearest one when there are fewer). */
    boolean focus(int index) {
        if (cells.isEmpty()) return false;
        return cells.get(Math.max(0, Math.min(index, cells.size() - 1))).requestFocus();
    }

    // ---- reading the list ----

    /** Reads Watch Next again off the main thread and shows what changed. */
    void load() {
        final Context app = activity.getApplicationContext();
        WidgetBoard.IO.execute(
                () -> {
                    ArrayList<ContentItem> list = collect(app);
                    window.post(() -> show(list));
                });
    }

    private ArrayList<ContentItem> collect(Context context) {
        ArrayList<ContentItem> out = new ArrayList<>();
        boolean listings =
                context.checkSelfPermission(WatchNext.LISTINGS)
                        == PackageManager.PERMISSION_GRANTED;
        boolean exists = true;
        try {
            context.getPackageManager().getPermissionInfo(WatchNext.LISTINGS, 0);
        } catch (PackageManager.NameNotFoundException e) {
            exists = false; // not a TV: there is no Watch Next to ask for
        }
        HashSet<String> withPrograms = new HashSet<>();
        if (listings)
            for (WatchNext.Program p : WatchNext.query(context)) {
                App app = repo.app(p.pkg);
                if (app == null) continue;
                out.add(
                        ContentItem.programme(
                                String.valueOf(p.id),
                                p.pkg,
                                app.label,
                                p.title,
                                p.season,
                                p.episode,
                                p.episodeTitle,
                                p.description,
                                p.art(),
                                p.intentUri,
                                p.position,
                                p.duration,
                                p.type));
                withPrograms.add(p.pkg);
                if (out.size() >= MAX) break;
            }
        recent(context, out, withPrograms);
        if (!listings && exists) out.add(ContentItem.allow());
        return out;
    }

    /** After the programmes: the apps used most recently, newest first, without repeating an app. */
    private void recent(
            Context context, ArrayList<ContentItem> out, HashSet<String> withPrograms) {
        long now = System.currentTimeMillis();
        int added = 0;
        for (RecentApps.Entry entry : RecentApps.list(context, prefs)) {
            if (out.size() >= MAX || added >= RECENT) break;
            if (withPrograms.contains(entry.pkg)) continue;
            App app = repo.app(entry.pkg);
            if (app == null) continue;
            String opened = entry.at > 0 ? Recency.describe(now, entry.at) : "Recently used";
            out.add(ContentItem.app(app.pkg, app.label, opened));
            added++;
        }
    }

    // ---- the cards ----

    /** Builds the cards again, only when the list changed, keeping focus on the same place. */
    private void show(ArrayList<ContentItem> list) {
        if (!window.isAttachedToWindow()) return;
        StringBuilder id = new StringBuilder();
        for (ContentItem i : list) id.append(i.key).append(i.progress).append(';');
        if (id.toString().equals(shown)) return;
        shown = id.toString();
        int focused = -1;
        for (int i = 0; i < cells.size(); i++) if (cells.get(i).hasFocus()) focused = i;
        track.removeAllViews();
        cells.clear();
        items.clear();
        items.addAll(list);
        empty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
        float step = ContentLayout.cardW() + ContentLayout.CARD_GAP;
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
        if (focused >= 0 && !cells.isEmpty())
            cells.get(Math.min(focused, cells.size() - 1)).requestFocus();
        host.loaded(items);
    }

    private View card(ContentItem item, int index) {
        final float w = ContentLayout.cardW(), h = ContentLayout.cardH();
        FrameLayout cell = new FrameLayout(activity);
        cell.setClipChildren(false);
        final FrameLayout face = new FrameLayout(activity);
        face.setClipToOutline(true);
        face.setElevation(ui.px(2));
        face.setBackground(
                ui.shape(
                        item.kind == ContentItem.ALLOW
                                ? (light ? Theme.black(0x14) : Theme.white(0x1A))
                                : Theme.SURFACE,
                        Metrics.CONTENT_RADIUS));
        cell.addView(face, ui.pos(w, h, 0, 0));
        if (item.kind == ContentItem.ALLOW) {
            Glyph g = new Glyph(activity).kind("tv").color(Theme.ink(light, 0xD9));
            face.addView(g, ui.pos(26, 26, (w - 26) / 2, h / 2 - 22));
            TextView t =
                    ui.line(
                            "Allow access",
                            Metrics.CAPTION,
                            Theme.ink(light, 0xD9),
                            "sans-serif-medium");
            t.setGravity(Gravity.CENTER);
            face.addView(t, ui.pos(w, 16, 0, h / 2 + 8));
        } else {
            View art =
                    repo.app(item.pkg) == null
                            ? null
                            : new AppArt(
                                    activity,
                                    ui,
                                    repo,
                                    repo.app(item.pkg),
                                    Metrics.CONTENT_RADIUS);
            ImageView poster = null;
            if (art != null) face.addView(art, new FrameLayout.LayoutParams(-1, -1));
            if (item.art != null) {
                poster = new ImageView(activity);
                poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
                face.addView(poster, new FrameLayout.LayoutParams(-1, -1));
                showPoster(item.art, poster, art);
            }
            View shade = new View(activity);
            shade.setBackground(
                    new GradientDrawable(
                            GradientDrawable.Orientation.TOP_BOTTOM,
                            new int[] {Theme.black(0x00), Theme.black(0x2E), Theme.black(0xB3)}));
            face.addView(shade, new FrameLayout.LayoutParams(-1, -1));
            TextView title = ui.line(item.title, Metrics.CAPTION, Color.WHITE, "sans-serif-medium");
            title.getPaint().setFakeBoldText(true);
            face.addView(title, ui.pos(w - 20, 16, 10, h - 38));
            TextView line = ui.line(item.caption(), Metrics.MICRO, Theme.white(0xB3), "sans-serif");
            face.addView(line, ui.pos(w - 20, 14, 10, h - 22));
            if (item.progress >= 0) {
                View bar = new View(activity);
                bar.setBackground(ui.shape(Theme.white(0x59), 1.5f));
                face.addView(bar, ui.pos(w - 20, 3, 10, h - 9));
                View done = new View(activity);
                done.setBackground(ui.shape(Color.WHITE, 1.5f));
                face.addView(done, ui.pos((w - 20) * item.progress, 3, 10, h - 9));
            }
        }
        final GradientDrawable rim = ui.shape(Color.TRANSPARENT, Metrics.CONTENT_RADIUS);
        rim.setStroke(ui.px(1.2f), Theme.white(0xF0));
        rim.setAlpha(0);
        face.setForeground(rim);
        face.setPivotX(ui.px(w / 2));
        face.setPivotY(ui.px(h / 2));
        ui.focus(cell);
        cell.setContentDescription(item.title);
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
        float scale = focused ? 1.10f : 1;
        if (feedback.motion())
            face.animate()
                    .scaleX(scale)
                    .scaleY(scale)
                    .translationY(focused ? -ui.px(2.5f) : 0)
                    .setDuration(focused ? 460 : 300)
                    .setInterpolator(focused ? Motion.WIDGET : Motion.EASE)
                    .start();
        else {
            face.setScaleX(scale);
            face.setScaleY(scale);
        }
        face.setElevation(ui.px(focused ? 14 : 2));
        rim.setAlpha(focused ? 220 : 0);
        cell.setTranslationZ(ui.px(focused ? 20 : 0));
        if (!focused) return;
        feedback.step(index);
        reveal(index);
        host.focused(item, index);
    }

    /** The d-pad on a card: sideways along the row, Up to the apps, Down to what is below. */
    private boolean key(int index, View card, int code, KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (index > 0) cells.get(index - 1).requestFocus();
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (index < cells.size() - 1) cells.get(index + 1).requestFocus();
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                int[] at = new int[2];
                card.getLocationOnScreen(at);
                View above = host.up(at[0] + card.getWidth() / 2f);
                if (above != null) above.requestFocus();
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                host.down(index);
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
    private void showPoster(String link, ImageView view, View fallback) {
        int width = ui.px(ContentLayout.cardW()) * 2;
        Bitmap cached = Posters.cached(link, width);
        if (cached != null) {
            view.setImageBitmap(cached);
            if (fallback != null) fallback.setVisibility(View.INVISIBLE);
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
                    view.animate()
                            .alpha(1)
                            .setDuration(feedback.motion() ? 320 : 0)
                            .withEndAction(
                                    () -> {
                                        if (fallback != null)
                                            fallback.setVisibility(View.INVISIBLE);
                                    })
                            .start();
                });
    }
}
