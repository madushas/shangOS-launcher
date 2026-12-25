package dev.madusha.shangos;

import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.*;
import android.widget.*;

import java.util.*;

/**
 * Up Next: what you were watching, from Android TV's Watch Next list (the "Continue watching" row
 * that apps such as YouTube and Netflix fill in), then the apps you used most recently. OK resumes
 * the programme in its app. Reading Watch Next needs the TV listings permission; recent apps come
 * from usage access when granted, else from the apps opened from shangOS. Nothing leaves the TV
 * except poster pictures loaded from the apps' own links.
 */
final class UpNextWidget extends Widget {
    static final int SLOTS = 3, TALL_SLOTS = 4;
    final float PAD = Metrics.pad();
    static final float GAP_X = 12, CARD_Y = 36, ROW_GAP = 10;

    static final class Item {
        String key, title, line, detail, pkg, art;
        Intent intent;
        float progress = -1;
        boolean app, allow;
    }

    final boolean tall;
    final float cardW, cardH;
    final FrameLayout cards;
    final TextView empty;
    String shown = null; // null: nothing shown yet, so an empty list still shows its message

    UpNextWidget(Context context, WidgetBoard.Host host, float width, float height) {
        super(context, host, width, height);
        tall = h >= 250;
        cardW = (w - PAD * 2 - GAP_X * (SLOTS - 1)) / SLOTS;
        cardH = cardW * 9 / 16;
        header(ui.string(R.string.widget_title_upnext), PAD + 2, 12, 200);
        cards = new FrameLayout(context);
        cards.setClipChildren(false);
        cards.setClipToPadding(false);
        addView(cards, new LayoutParams(-1, -1));
        empty =
                text(
                        ui.string(R.string.content_heading_empty_rail),
                        Metrics.CAPTION,
                        textInk(0x99),
                        "sans-serif");
        empty.setGravity(Gravity.CENTER);
        empty.setVisibility(GONE);
        addView(empty, pos(w - PAD * 2, 20, PAD, tall ? 90 : 72));
        refresh();
    }

    @Override
    void setActive(boolean value) {
        boolean was = active;
        super.setActive(value);
        if (value && !was) refresh();
    }

    @Override
    void refresh() {
        final Context app = getContext().getApplicationContext();
        WidgetBoard.IO.execute(
                () -> {
                    ArrayList<Item> items = load(app);
                    post(() -> show(items));
                });
    }

    private ArrayList<Item> load(Context context) {
        Words words = Ui.words(context);
        ArrayList<Item> items = new ArrayList<>();
        HashSet<String> seen = new HashSet<>();
        if (Promo.on) {
            for (Object[] v : Promo.VIDEOS) {
                Item i = new Item();
                i.pkg = "com.google.android.youtube.tv";
                i.key = "promo:" + v[0];
                i.title = words.stringName((String) v[0]);
                i.line = words.stringName((String) v[1]);
                i.detail = words.stringName((String) v[2]);
                i.art = "res:" + v[3];
                i.progress = (Float) v[4] > 0 ? (Float) v[4] : -1;
                items.add(i);
            }
            return items;
        }
        boolean listings =
                context.checkSelfPermission(WatchNext.LISTINGS) == PackageManager.PERMISSION_GRANTED;
        boolean exists = true;
        try {
            context.getPackageManager().getPermissionInfo(WatchNext.LISTINGS, 0);
        } catch (PackageManager.NameNotFoundException e) {
            exists = false;
        } // no TV provider (not a TV): no Watch Next to ask for
        int max = tall ? TALL_SLOTS : SLOTS;
        if (listings)
            for (Item i : watchNext(context))
                if (items.size() < max && seen.add(i.key)) {
                    items.add(i);
                }
        HashSet<String> withPrograms = new HashSet<>();
        for (Item i : items) withPrograms.add(i.pkg);
        Profiles.Profile profile = host.prefs().currentProfile();
        boolean showAllow = !listings && exists && KidPolicy.isAdult(profile);
        int room = max - items.size() - (showAllow ? 1 : 0);
        for (RecentApps.Entry recent : RecentApps.list(context, host.prefs())) {
            if (room <= 0) break;
            String pkg = recent.pkg;
            if (withPrograms.contains(pkg)) continue;
            if (!ProfileRules.packageVisible(profile, pkg, host.prefs().kidAllowed())) continue;
            App a = host.app(pkg);
            if (a == null) continue;
            Item i = new Item();
            i.app = true;
            i.pkg = pkg;
            i.key = "app:" + pkg;
            i.title = AppOrder.label(host.prefs(), a);
            long at = recent.at;
            long now = System.currentTimeMillis();
            i.line =
                    at > 0
                            ? Recency.upNextAgo(words, now, at)
                            : words.stringName("recent_recently_used");
            i.detail =
                    at > 0
                            ? Recency.upNextOpened(words, now, at)
                            : words.stringName("recent_recently_used");
            items.add(i);
            room--;
        }
        if (showAllow) {
            Item i = new Item();
            i.allow = true;
            i.key = "allow";
            i.title = words.stringName("content_heading_continue_watching");
            i.line = words.stringName("content_watch_next_allow");
            i.detail = words.stringName("watch_rail_allow_description");
            items.add(i);
        }
        return items;
    }

    /** Android TV's Watch Next programmes, most recently watched first. */
    private ArrayList<Item> watchNext(Context context) {
        ArrayList<Item> out = new ArrayList<>();
        Profiles.Profile profile = host.prefs().currentProfile();
        for (WatchNext.Program p : WatchNext.query(context)) {
            if (!ProfileRules.packageVisible(profile, p.pkg, host.prefs().kidAllowed())) continue;
            App app = host.app(p.pkg);
            if (app == null) continue;
            Item i = new Item();
            i.pkg = p.pkg;
            i.key = "tv:" + p.id;
            i.title =
                    p.title == null ? AppOrder.label(host.prefs(), app) : p.title;
            i.art = p.art();
            try {
                if (p.intentUri != null)
                    i.intent = Intent.parseUri(p.intentUri, Intent.URI_INTENT_SCHEME);
            } catch (Exception ignored) {
            }
            i.progress = Resume.progress(p.position, p.duration);
            Words words = Ui.words(context);
            String episode = Resume.episode(words, p.season, p.episode);
            String state =
                    Resume.started(p.position, p.duration)
                            ? Resume.left(words, p.duration - p.position)
                            : Resume.state(words, p.type, false);
            String appLabel = AppOrder.label(host.prefs(), app);
            i.line = join(episode.isEmpty() ? state : episode, appLabel);
            i.detail =
                    join(
                            join(episode, p.episodeTitle == null ? "" : p.episodeTitle),
                            join(state, words.stringName("upnext_in_app", appLabel)));
            out.add(i);
        }
        return out;
    }

    static String join(String a, String b) {
        return Resume.join(a, b);
    }

    /** Rebuilds the cards only when the list changed, and keeps focus on the same slot. */
    private void show(ArrayList<Item> items) {
        StringBuilder key = new StringBuilder();
        for (Item i : items)
            key.append(i.key).append('|').append(i.line).append('|').append(i.progress).append(';');
        if (key.toString().equals(shown)) return;
        shown = key.toString();
        int focusedSlot = -1;
        for (int s = 0; s < cards.getChildCount(); s++)
            if (cards.getChildAt(s).hasFocus()) focusedSlot = s;
        cards.removeAllViews();
        empty.setVisibility(items.isEmpty() ? VISIBLE : GONE);
        if (tall) {
            // A 2 x 2 grid of cards (the four most recent things to pick up again).
            float top = 12 + textBox(Metrics.CAPTION) + 8;
            float cellW = (w - 2 * PAD - ROW_GAP) / 2;
            float cellH = (h - top - PAD - ROW_GAP) / 2;
            for (int s = 0; s < Math.min(TALL_SLOTS, items.size()); s++) {
                int col = s % 2, row = s / 2;
                cards.addView(
                        tallCard(items.get(s), s, cellW, cellH),
                        pos(cellW, cellH, PAD + col * (cellW + ROW_GAP), top + row * (cellH + ROW_GAP)));
            }
        } else {
            for (int s = 0; s < Math.min(SLOTS, items.size()); s++)
                cards.addView(
                        card(items.get(s), s),
                        pos(cardW, cardH + 8 + 2 * textBox(Metrics.CAPTION), PAD + s * (cardW + GAP_X), CARD_Y));
        }
        if (focusedSlot >= 0 && cards.getChildCount() > 0)
            cards.getChildAt(Math.min(focusedSlot, cards.getChildCount() - 1)).requestFocus();
    }

    /** A large-card cell: full-bleed artwork with a bottom scrim, title and progress bar. */
    private View tallCard(Item item, int slot, float cellW, float cellH) {
        Context c = getContext();
        float cw = cellW, rowH = cellH;
        FrameLayout cell = new FrameLayout(c);
        cell.setClipChildren(false);
        FrameLayout face = new FrameLayout(c);
        face.setClipToOutline(true);
        face.setElevation(px(2));
        float radius = TileShape.current().radius(Metrics.RADIUS, Math.min(cw, rowH));
        face.setBackground(round(Theme.surface(ui.oled()), radius));
        cell.addView(face, pos(cw, rowH, 0, 0));
        float pad = 10;
        float titleH = textBox(Metrics.BODY), lineH = textBox(Metrics.CAPTION);
        if (item.allow) {
            Glyph g = new Glyph(c).kind("tv").color(textInk(0xD9));
            face.addView(g, pos(26, 26, pad, (rowH - 26) / 2 - 8));
            TextView t =
                    text(
                            ui.string(R.string.content_watch_next_allow),
                            Metrics.CAPTION,
                            textInk(0xF2),
                            "sans-serif-medium");
            t.setGravity(Gravity.CENTER);
            face.addView(t, pos(cw - 2 * pad, lineH, pad, (rowH - 26) / 2 + 22));
        } else {
            if (item.app) {
                View art = host.art(item.pkg);
                if (art != null) face.addView(art, new LayoutParams(-1, -1));
            } else {
                ImageView poster = new ImageView(c);
                poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
                face.addView(poster, new LayoutParams(-1, -1));
                View art = host.art(item.pkg);
                if (art != null) {
                    art.setAlpha(1);
                    face.addView(art, 0, new LayoutParams(-1, -1));
                }
                if (item.art != null) showPoster(item.art, poster, art);
            }
            View shade = new View(c);
            shade.setBackground(
                    new GradientDrawable(
                            GradientDrawable.Orientation.TOP_BOTTOM,
                            new int[] {
                                Theme.black(0x00),
                                Theme.black(0x00),
                                Theme.black(0x8C),
                                Theme.black(0xE6)
                            }));
            face.addView(shade, new LayoutParams(-1, -1));
            if (item.progress > 0) {
                View track = new View(c);
                track.setBackground(round(Theme.white(0x59), 1.5f));
                face.addView(track, pos(cw - 2 * pad, 3, pad, rowH - 6));
                View fill = new View(c);
                fill.setBackground(round(Color.WHITE, 1.5f));
                face.addView(fill, pos((cw - 2 * pad) * item.progress, 3, pad, rowH - 6));
            }
            float lineY = rowH - pad - lineH - 4;
            TextView title =
                    text(item.title, Metrics.BODY, textInk(0xF2), "sans-serif-medium");
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            face.addView(title, pos(cw - 2 * pad, titleH, pad, lineY - titleH - 2));
            TextView line =
                    text(item.line == null ? "" : item.line, Metrics.CAPTION, textInk(0xB3), "sans-serif");
            line.setSingleLine(true);
            line.setEllipsize(android.text.TextUtils.TruncateAt.END);
            face.addView(line, pos(cw - 2 * pad, lineH, pad, lineY));
        }
        GradientDrawable rim = round(Color.TRANSPARENT, radius);
        rim.setStroke(px(1.2f), Theme.white(0xF0));
        rim.setAlpha(0);
        face.setForeground(rim);
        face.setPivotX(px(cw / 2));
        face.setPivotY(px(rowH / 2));
        ui.focus(cell);
        String description =
                item.line == null || item.line.isEmpty()
                        ? item.title
                        : item.title + ", " + item.line;
        if (item.progress > 0)
            description +=
                    ", "
                            + ui.string(
                                    R.string.content_progress_description,
                                    Math.round(item.progress * 100));
        cell.setContentDescription(description);
        A11y.decorateChildren(cell);
        cell.setOnFocusChangeListener(
                (v, f) -> {
                    face.animate().cancel();
                    float sc = f ? 1.03f : 1;
                    if (motion())
                        face.animate()
                                .scaleX(sc)
                                .scaleY(sc)
                                .translationY(f ? -px(2) : 0)
                                .setDuration(f ? 260 : 220)
                                .setInterpolator(Motion.EASE)
                                .start();
                    else {
                        face.setScaleX(sc);
                        face.setScaleY(sc);
                    }
                    face.setElevation(px(f ? 10 : 2));
                    rim.setAlpha(f ? 220 : 0);
                    cell.setTranslationZ(px(f ? 20 : 0));
                    if (f) {
                        host.hero("upnext:" + item.key, item.title, item.detail);
                        host.step(slot);
                    }
                });
        cell.setOnClickListener(
                v -> {
                    host.open();
                    press(face, 1.03f);
                    open(item);
                });
        return cell;
    }

    private View card(Item item, int slot) {
        Context c = getContext();
        FrameLayout cell = new FrameLayout(c);
        cell.setClipChildren(false);
        FrameLayout face = new FrameLayout(c);
        face.setClipToOutline(true);
        face.setElevation(px(2));
        float tileRadius =
                TileShape.current().radius(Metrics.RADIUS, Math.min(cardW, cardH));
        GradientDrawable bg =
                round(
                        item.allow
                                ? (light() ? Theme.black(0x14) : Theme.white(0x1A))
                                : Theme.surface(ui.oled()),
                        tileRadius);
        face.setBackground(bg);
        cell.addView(face, pos(cardW, cardH, 0, 0));
        if (item.allow) {
            Glyph g = new Glyph(c).kind("tv").color(textInk(0xD9));
            face.addView(g, pos(30, 30, (cardW - 30) / 2, cardH / 2 - 24));
            TextView t =
                    text(
                            ui.string(R.string.content_watch_next_allow),
                            Metrics.CAPTION,
                            textInk(0xD9),
                            "sans-serif-medium");
            t.setGravity(Gravity.CENTER);
            face.addView(t, pos(cardW, 16, 0, cardH / 2 + 12));
        } else if (item.app) {
            View art = host.art(item.pkg);
            if (art != null) face.addView(art, new LayoutParams(-1, -1));
        } else {
            ImageView poster = new ImageView(c);
            poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
            face.addView(poster, new LayoutParams(-1, -1));
            View art = host.art(item.pkg);
            if (art != null) {
                art.setAlpha(1);
                face.addView(art, 0, new LayoutParams(-1, -1));
            }
            if (item.art != null) showPoster(item.art, poster, art);
            View shade = new View(c);
            shade.setBackground(
                    new GradientDrawable(
                            GradientDrawable.Orientation.TOP_BOTTOM,
                            new int[] {
                                Theme.black(0x00),
                                Theme.black(0x00),
                                Theme.black(0x80),
                                Theme.black(0xD9)
                            }));
            face.addView(shade, new LayoutParams(-1, -1));
            if (item.progress > 0) {
                View track = new View(c);
                track.setBackground(round(Theme.white(0x59), 1.5f));
                face.addView(track, pos(cardW - 20, 3, 10, cardH - 10));
                View fill = new View(c);
                fill.setBackground(round(Color.WHITE, 1.5f));
                face.addView(fill, pos((cardW - 20) * item.progress, 3, 10, cardH - 10));
            }
        }
        GradientDrawable rim = round(Color.TRANSPARENT, tileRadius);
        rim.setStroke(px(1.2f), Theme.white(0xF0));
        rim.setAlpha(0);
        face.setForeground(rim);
        TextView title = text(item.title, Metrics.CAPTION, textInk(0xF2), "sans-serif-medium");
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        float titleH = textBox(Metrics.CAPTION);
        cell.addView(title, pos(cardW, titleH, 1, cardH + 8));
        TextView line =
                text(item.line == null ? "" : item.line, Metrics.CAPTION, textInk(0x99), "sans-serif");
        line.setSingleLine(true);
        line.setEllipsize(android.text.TextUtils.TruncateAt.END);
        cell.addView(line, pos(cardW, titleH, 1, cardH + 8 + titleH));
        face.setPivotX(px(cardW / 2));
        face.setPivotY(px(cardH / 2));
        ui.focus(cell);
        // The title, the line under it and how far in the programme is are one description.
        String description =
                item.line == null || item.line.isEmpty()
                        ? item.title
                        : item.title + ", " + item.line;
        if (item.progress > 0)
            description +=
                    ", "
                            + ui.string(
                                    R.string.content_progress_description,
                                    Math.round(item.progress * 100));
        cell.setContentDescription(description);
        A11y.decorateChildren(cell);
        cell.setOnFocusChangeListener(
                (v, f) -> {
                    face.animate().cancel();
                    title.animate().cancel();
                    line.animate().cancel();
                    float s = f ? 1.08f : 1;
                    if (motion()) {
                        face.animate()
                                .scaleX(s)
                                .scaleY(s)
                                .translationY(f ? -px(2) : 0)
                                .setDuration(f ? 460 : 300)
                                .setInterpolator(f ? Motion.WIDGET : Motion.EASE)
                                .start();
                        title.animate()
                                .translationY(f ? px(5) : 0)
                                .setDuration(300)
                                .setInterpolator(Motion.EASE)
                                .start();
                        line.animate()
                                .translationY(f ? px(5) : 0)
                                .setDuration(300)
                                .setInterpolator(Motion.EASE)
                                .start();
                    } else {
                        face.setScaleX(s);
                        face.setScaleY(s);
                    }
                    face.setElevation(px(f ? 14 : 2));
                    rim.setAlpha(f ? 220 : 0);
                    cell.setTranslationZ(px(f ? 20 : 0));
                    if (f) {
                        host.hero("upnext:" + item.key, item.title, item.detail);
                        host.step(slot);
                    }
                });
        cell.setOnClickListener(
                v -> {
                    host.open();
                    press(face, 1.08f);
                    open(item);
                });
        return cell;
    }

    private void open(Item item) {
        if (item.allow) {
            if (!KidPolicy.isAdult(host.prefs().currentProfile())) return;
            android.app.Activity a = host.activity();
            if (a.shouldShowRequestPermissionRationale(WatchNext.LISTINGS) || !host.prefs().askedListings()) {
                host.prefs().setAskedListings();
                a.requestPermissions(new String[] {WatchNext.LISTINGS}, 7);
            } else
                host.start(
                        new Intent(
                                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + a.getPackageName())));
            return;
        }
        if (item.intent != null) {
            item.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            host.launchIntent(item.intent, item.pkg);
            return;
        }
        host.launch(item.pkg);
    }

    /** Fills a card's picture: at once if it is already decoded, else when it has loaded. */
    private void showPoster(String link, ImageView view, View fallback) {
        Bitmap cached = Posters.cached(link, px(cardW) * 2);
        if (cached != null) {
            view.setImageBitmap(cached);
            if (fallback != null) fallback.setVisibility(INVISIBLE);
            return;
        }
        Posters.load(
                getContext(),
                host.prefs(),
                view,
                link,
                px(cardW) * 2,
                result -> {
                    view.setImageBitmap(result);
                    view.setAlpha(0f);
                    view.animate()
                            .alpha(1)
                            .setDuration(motion() ? 320 : 0)
                            .withEndAction(
                                    () -> {
                                        if (fallback != null) fallback.setVisibility(INVISIBLE);
                                    })
                            .start();
                });
    }
}
