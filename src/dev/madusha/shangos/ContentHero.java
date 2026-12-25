package dev.madusha.shangos;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The top of the Content first Home: the focused thing, large. It has a small source badge, a
 * bold title, a line, an optional two-line description and a solid primary action; a live media
 * session also gets previous / next controls beside the play-pause button and a live progress bar.
 * The picture behind the page is composed off the main thread at screen resolution and cross-faded
 * from old to new, never blanking first ({@link Backdrop#wide}).
 */
final class ContentHero {
    /** How long focus must rest before its picture is loaded: a held key skips the ones between. */
    private static final long PICTURE_DELAY = 140;

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Feedback feedback;
    private final NowPlayingSession session;
    private final boolean light;

    private FrameLayout view, texts, info;
    private FrameLayout backdropBox;
    private ImageView backA, backB, shown, hidden;
    private TextView source, title, meta, description, button, left;
    private AppArt sourceArt;
    private FrameLayout prev, next;
    private View track, fill;
    private ContentItem current;
    private String key = "", artLink;
    private boolean expanded = true;
    private float nextAlpha = 1f; // art is opaque; the calm tint stays soft on a pale wallpaper
    private Runnable pending, fallback;
    /** The last few composed backdrops, so going back and forth makes none. */
    private final LinkedHashMap<String, Bitmap> composed =
            new LinkedHashMap<String, Bitmap>(4, .75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Bitmap> eldest) {
                    return size() > 3;
                }
            };

    ContentHero(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Feedback feedback,
            boolean light,
            NowPlayingSession session) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.repo = repo;
        this.feedback = feedback;
        this.light = light;
        this.session = session;
    }

    /** The hero's text and controls; the caller places it ({@link ContentLayout#heroY}). */
    FrameLayout build() {
        view =
                new FrameLayout(activity) {
                    @Override
                    public boolean hasOverlappingRendering() {
                        return false;
                    }
                };
        view.setClipChildren(false);
        texts = new FrameLayout(activity);
        texts.setClipChildren(false);
        sourceArt = new AppArt(activity, ui, repo, ContentLayout.SOURCE_RADIUS);
        sourceArt.setVisibility(View.GONE);
        texts.addView(
                sourceArt,
                ui.pos(
                        ContentLayout.SOURCE_ICON_W,
                        ContentLayout.SOURCE_ICON_H,
                        0,
                        ContentLayout.SOURCE_Y));
        source = ui.line("", Metrics.MICRO, Theme.text(light, 0xB3), "sans-serif-medium");
        source.setGravity(Gravity.CENTER_VERTICAL);
        ui.shadow(source, 6, light);
        texts.addView(
                source,
                ui.pos(
                        ContentLayout.HERO_W - ContentLayout.SOURCE_X,
                        ContentLayout.sourceH(),
                        ContentLayout.SOURCE_X,
                        ContentLayout.SOURCE_Y));
        title = ui.line("", Metrics.DISPLAY, Theme.text(light, 0xFF), "sans-serif-medium");
        title.setLetterSpacing(-.035f);
        title.setTypeface(ui.faceBold());
        ui.shadow(title, 10, light);
        texts.addView(
                title,
                ui.pos(ContentLayout.HERO_W, ContentLayout.titleH(), 0, ContentLayout.titleY()));
        meta = ui.line("", Metrics.MICRO, Theme.text(light, 0xCC), "sans-serif-medium");
        ui.shadow(meta, 6, light);
        texts.addView(
                meta,
                ui.pos(ContentLayout.HERO_W, ContentLayout.metaH(), 0, ContentLayout.metaY()));
        if (ContentLayout.description()) {
            description = ui.text("", Metrics.CAPTION, Theme.text(light, 0xCC), "sans-serif");
            description.setMaxLines(2);
            description.setEllipsize(android.text.TextUtils.TruncateAt.END);
            description.setLineSpacing(0, 1.15f);
            ui.shadow(description, 6, light);
            texts.addView(
                    description,
                    ui.pos(
                            ContentLayout.DESC_W,
                            ContentLayout.descH(),
                            0,
                            ContentLayout.descY()));
        }
        source.setVisibility(ContentLayout.showSource() ? View.VISIBLE : View.GONE);
        meta.setVisibility(ContentLayout.showMeta() ? View.VISIBLE : View.GONE);
        view.addView(texts, ui.pos(ContentLayout.HERO_W, ContentLayout.actionsY(), 0, 0));
        button = ui.line("", Metrics.CAPTION, Theme.primaryInk(light), "sans-serif-medium");
        button.setGravity(Gravity.CENTER);
        ui.focus(button);
        button.setOnFocusChangeListener(
                (v, focused) -> {
                    paint(focused);
                    lift(button, focused, 1.07f);
                });
        view.addView(button, ui.pos(ContentLayout.BUTTON_W, ContentLayout.buttonH(), 0, 0));
        prev = transport("previous", R.string.now_playing_previous_track, true);
        next = transport("next", R.string.now_playing_next_track, false);
        view.addView(prev, ui.pos(ContentLayout.TRANSPORT, ContentLayout.TRANSPORT, 0, 0));
        view.addView(next, ui.pos(ContentLayout.TRANSPORT, ContentLayout.TRANSPORT, 0, 0));
        info = new FrameLayout(activity);
        info.setClipChildren(false);
        track = new View(activity);
        track.setBackground(ui.shape(Theme.ink(light, 0x40), 1.5f));
        info.addView(track, ui.pos(ContentLayout.TRACK_W, 3, 0, ContentLayout.buttonH() / 2f - 1.5f));
        fill = new View(activity);
        fill.setBackground(ui.shape(Theme.ink(light, 0xF2), 1.5f));
        info.addView(fill, ui.pos(ContentLayout.TRACK_W, 3, 0, ContentLayout.buttonH() / 2f - 1.5f));
        left = ui.line("", Metrics.CAPTION, Theme.text(light, 0xCC), "sans-serif-medium");
        left.setGravity(Gravity.CENTER_VERTICAL);
        ui.shadow(left, 6, light);
        info.addView(left, ui.pos(150, ContentLayout.buttonH(), ContentLayout.TRACK_W + 12, 0));
        view.addView(info, ui.pos(250, ContentLayout.buttonH(), ContentLayout.BUTTON_W + 16, 0));
        paint(false);
        backdropBox = ui.oled() ? null : new FrameLayout(activity);
        if (backdropBox != null) {
            backA = new ImageView(activity);
            backB = new ImageView(activity);
            for (ImageView image : new ImageView[] {backA, backB}) {
                image.setScaleType(ImageView.ScaleType.FIT_XY);
                image.setAlpha(0f);
                backdropBox.addView(image, new FrameLayout.LayoutParams(-1, -1));
            }
            shown = backA;
            hidden = backB;
        }
        return view;
    }

    private FrameLayout transport(String glyphKind, int description, boolean previous) {
        final FrameLayout b = new FrameLayout(activity);
        final View disc = new View(activity);
        b.addView(disc, new FrameLayout.LayoutParams(-1, -1));
        final Glyph glyph = new Glyph(activity).kind(glyphKind);
        float gs = ContentLayout.TRANSPORT * .46f;
        b.addView(
                glyph,
                ui.pos(gs, gs, (ContentLayout.TRANSPORT - gs) / 2, (ContentLayout.TRANSPORT - gs) / 2));
        disc.setBackground(ui.oval(Theme.restFill(light)));
        glyph.color(Theme.text(light, 0xF2));
        ui.focus(b);
        b.setContentDescription(ui.string(description));
        b.setPivotX(ui.px(ContentLayout.TRANSPORT / 2f));
        b.setPivotY(ui.px(ContentLayout.TRANSPORT / 2f));
        b.setOnFocusChangeListener(
                (v, focused) -> {
                    disc.setBackground(
                            ui.oval(focused ? Theme.focusFill(light) : Theme.restFill(light)));
                    glyph.color(focused ? Theme.focusInk(light) : Theme.text(light, 0xF2));
                    lift(b, focused, 1.12f);
                });
        b.setOnClickListener(
                v -> {
                    feedback.click();
                    if (session == null) return;
                    if (previous) session.previous();
                    else session.next();
                });
        return b;
    }

    /** The picture behind the page: add it to the page before everything else, full screen. */
    View backdrop() {
        return backdropBox;
    }

    /** The primary button: the page wires its keys and click. */
    TextView button() {
        return button;
    }

    View previous() {
        return prev;
    }

    View next() {
        return next;
    }

    /** The visible controls in left-to-right order, for the page's d-pad handling. */
    List<View> controls() {
        ArrayList<View> out = new ArrayList<>();
        if (button != null && button.getVisibility() == View.VISIBLE && button.isFocusable())
            out.add(button);
        if (prev != null && prev.getVisibility() == View.VISIBLE && prev.isFocusable())
            out.add(prev);
        if (next != null && next.getVisibility() == View.VISIBLE && next.isFocusable())
            out.add(next);
        return out;
    }

    /**
     * Shows the full hero or the compact title band (source badge, title and meta; no description,
     * primary action, transports or progress). Idempotent: changes visibility and focusability in
     * place without rebuilding views. The page positions the hero at
     * {@link ContentLayout#heroY(boolean, boolean)} and sizes it to
     * {@link ContentLayout#heroH(boolean)}.
     */
    void setExpanded(boolean value) {
        if (expanded == value) return;
        expanded = value;
        if (view == null) return;
        if (expanded) {
            if (texts != null) texts.setAlpha(1f);
            if (info != null) info.setAlpha(1f);
        }
        if (current != null) applyChrome(current);
        else applyEmptyChrome();
    }

    /** What the hero shows now, or null. */
    ContentItem item() {
        return current;
    }

    /** The page is about to be rebuilt: drop the views and what was waiting for them. */
    void clear() {
        if (backdropBox != null) {
            if (pending != null) backdropBox.removeCallbacks(pending);
            if (fallback != null) backdropBox.removeCallbacks(fallback);
        }
        pending = null;
        fallback = null;
        view = null;
        texts = null;
        info = null;
        backdropBox = null;
        backA = backB = shown = hidden = null;
        source = null;
        sourceArt = null;
        title = null;
        meta = null;
        description = null;
        button = null;
        left = null;
        prev = null;
        next = null;
        track = null;
        fill = null;
        current = null;
        key = "";
        artLink = null;
        expanded = true;
        composed.clear();
    }

    /** Cross-fades to {@code item} (nothing happens if it is what is shown already). */
    void show(ContentItem item) {
        if (view == null || item.key.equals(key)) return;
        key = item.key;
        current = item;
        setPicture(item);
        texts.animate().cancel();
        info.animate().cancel();
        if (!feedback.motion()) {
            fill(item);
            texts.setAlpha(1);
            texts.setTranslationY(0);
            info.setAlpha(1);
            return;
        }
        texts.animate()
                .alpha(0)
                .translationY(-ui.px(4))
                .setDuration(90)
                .withEndAction(
                        () -> {
                            if (view == null || !item.key.equals(key)) return;
                            fill(item);
                            texts.setTranslationY(ui.px(8));
                            texts.animate()
                                    .alpha(1)
                                    .translationY(0)
                                    .setDuration(300)
                                    .setInterpolator(Motion.EASE)
                                    .start();
                        })
                .start();
        info.animate()
                .alpha(0)
                .setDuration(90)
                .withEndAction(
                        () -> {
                            if (view != null && item.key.equals(key))
                                info.animate()
                                        .alpha(1)
                                        .setDuration(300)
                                        .setInterpolator(Motion.EASE)
                                        .start();
                        })
                .start();
    }

    private void fill(ContentItem item) {
        App app = item.pkg == null ? null : repo.app(item.pkg);
        boolean badge =
                (item.kind == ContentItem.PROGRAMME || item.kind == ContentItem.NOW_PLAYING)
                        && app != null;
        source.setText(item.source);
        source.setVisibility(item.source.isEmpty() ? View.GONE : View.VISIBLE);
        sourceArt.setVisibility(badge ? View.VISIBLE : View.GONE);
        if (badge) sourceArt.rebind(app);
        title.setText(item.title);
        meta.setText(item.meta);
        if (description != null) description.setText(item.description);
        button.setText(item.action);
        button.setContentDescription(item.action + " " + item.title);
        applyChrome(item);
        if (item.progress >= 0) {
            setFill(item.progress);
            left.setText(item.left);
        }
    }

    /** Applies the visible chrome for {@code item} in the current expanded/compact state. */
    private void applyChrome(ContentItem item) {
        boolean hasDescription = !item.description.isEmpty();
        if (description != null)
            description.setVisibility(
                    ContentHeroState.descriptionVisible(
                                    expanded, ContentLayout.description(), hasDescription)
                            ? View.VISIBLE
                            : View.GONE);
        button.setVisibility(ContentHeroState.buttonVisible(expanded) ? View.VISIBLE : View.GONE);
        Ui.focusable(button, ContentHeroState.controlFocusable(expanded));
        boolean nowPlaying = item.kind == ContentItem.NOW_PLAYING;
        boolean showPrev =
                ContentHeroState.showPrevious(expanded, nowPlaying, item.canPrevious);
        boolean showNext = ContentHeroState.showNext(expanded, nowPlaying, item.canNext);
        prev.setVisibility(showPrev ? View.VISIBLE : View.GONE);
        next.setVisibility(showNext ? View.VISIBLE : View.GONE);
        Ui.focusable(prev, ContentHeroState.controlFocusable(expanded));
        Ui.focusable(next, ContentHeroState.controlFocusable(expanded));
        info.setVisibility(ContentHeroState.infoVisible(expanded) ? View.VISIBLE : View.GONE);
        boolean bar = ContentHeroState.progressVisible(expanded, item.progress >= 0);
        track.setVisibility(bar ? View.VISIBLE : View.GONE);
        fill.setVisibility(bar ? View.VISIBLE : View.GONE);
        left.setVisibility(bar ? View.VISIBLE : View.GONE);
        if (expanded) {
            applyActions(hasDescription, nowPlaying, item);
        } else if (texts != null) {
            FrameLayout.LayoutParams tp = (FrameLayout.LayoutParams) texts.getLayoutParams();
            tp.height = ui.px(ContentLayout.compactHeroH());
            texts.setLayoutParams(tp);
            move(button, 0, ContentLayout.actionsY(false));
            move(info, ContentLayout.BUTTON_W + 16, ContentLayout.actionsY(false));
        }
    }

    /** Visual state before the first item is shown (compact hides every action). */
    private void applyEmptyChrome() {
        if (description != null) description.setVisibility(View.GONE);
        button.setVisibility(ContentHeroState.buttonVisible(expanded) ? View.VISIBLE : View.GONE);
        Ui.focusable(button, ContentHeroState.controlFocusable(expanded));
        prev.setVisibility(View.GONE);
        next.setVisibility(View.GONE);
        Ui.focusable(prev, ContentHeroState.controlFocusable(expanded));
        Ui.focusable(next, ContentHeroState.controlFocusable(expanded));
        info.setVisibility(ContentHeroState.infoVisible(expanded) ? View.VISIBLE : View.GONE);
        track.setVisibility(View.GONE);
        fill.setVisibility(View.GONE);
        left.setVisibility(View.GONE);
        if (!expanded && texts != null) {
            FrameLayout.LayoutParams tp = (FrameLayout.LayoutParams) texts.getLayoutParams();
            tp.height = ui.px(ContentLayout.compactHeroH());
            texts.setLayoutParams(tp);
            move(button, 0, ContentLayout.actionsY(false));
            move(info, ContentLayout.BUTTON_W + 16, ContentLayout.actionsY(false));
        }
    }

    /** Places the action row at the current vertical position and shifts the progress info. */
    private void applyActions(boolean hasDescription, boolean nowPlaying, ContentItem item) {
        float y = ContentLayout.actionsY(hasDescription);
        if (texts != null) {
            FrameLayout.LayoutParams tp = (FrameLayout.LayoutParams) texts.getLayoutParams();
            tp.height = ui.px(ContentLayout.actionsY(hasDescription));
            texts.setLayoutParams(tp);
        }
        move(button, 0, y);
        boolean showPrev =
                ContentHeroState.showPrevious(expanded, nowPlaying, item.canPrevious);
        boolean showNext = ContentHeroState.showNext(expanded, nowPlaying, item.canNext);
        prev.setVisibility(showPrev ? View.VISIBLE : View.GONE);
        next.setVisibility(showNext ? View.VISIBLE : View.GONE);
        float ty = y + (ContentLayout.buttonH() - ContentLayout.TRANSPORT) / 2f;
        float px = ContentLayout.BUTTON_W + ContentLayout.TRANSPORT_GAP;
        move(prev, px, ty);
        if (showPrev) px += ContentLayout.TRANSPORT + ContentLayout.TRANSPORT_GAP;
        move(next, px, ty);
        if (showNext) px += ContentLayout.TRANSPORT + ContentLayout.TRANSPORT_GAP;
        move(info, showPrev || showNext ? px + 4 : ContentLayout.BUTTON_W + 16, y);
    }

    private void move(View v, float x, float y) {
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
        lp.setMarginStart(ui.px(x));
        lp.topMargin = ui.px(y);
        v.setLayoutParams(lp);
    }

    /** Updates the live now-playing progress in place (once per second while playing). */
    void updateProgress(float progress, String text) {
        if (view == null || current == null || current.kind != ContentItem.NOW_PLAYING) return;
        setFill(progress);
        if (text != null && !text.equals(left.getText().toString())) left.setText(text);
    }

    private void setFill(float progress) {
        fill.getLayoutParams().width = ui.px(ContentLayout.TRACK_W * Math.max(0, Math.min(1, progress)));
        fill.requestLayout();
    }

    // ---- the button ----

    private void paint(boolean focused) {
        button.setBackground(
                ui.shape(
                        focused ? Theme.focusFill(light) : Theme.primaryFill(light),
                        ContentLayout.buttonH() / 2f));
        button.setTextColor(focused ? Theme.focusInk(light) : Theme.primaryInk(light));
    }

    private void lift(View v, boolean focused, float scale) {
        v.animate().cancel();
        v.setElevation(ui.px(focused ? 10 : 2));
        float s = focused ? scale : 1f;
        if (feedback.motion())
            v.animate()
                    .scaleX(s)
                    .scaleY(s)
                    .translationY(focused ? -ui.px(2) : 0)
                    .setDuration(focused ? 360 : 240)
                    .setInterpolator(Motion.EASE)
                    .start();
        else {
            v.setScaleX(s);
            v.setScaleY(s);
            v.setTranslationY(focused ? -ui.px(2) : 0);
        }
    }

    // ---- the picture ----

    private void setPicture(ContentItem item) {
        if (ui.oled()) { clearBackdrop(); return; }
        if (backdropBox == null || shown == null) return;
        String desired = null;
        if (item.kind == ContentItem.NOW_PLAYING && session != null) {
            desired = "np:" + session.artKey();
            Bitmap art = session.artBitmap();
            if (art != null) {
                composeBitmap(desired, art);
                return;
            }
            String uri = session.artUri();
            if (uri != null) {
                composeLink(desired, uri);
                return;
            }
            composeTint(desired, accentOf(item.pkg), item);
            return;
        }
        if (item.kind == ContentItem.PROGRAMME && item.art != null) {
            composeLink("poster:" + item.art, item.art);
            return;
        }
        if (item.kind == ContentItem.APP || item.kind == ContentItem.PROGRAMME) {
            App app = item.pkg == null ? null : repo.app(item.pkg);
            if (app != null && repo.hasBanner(app)) {
                Bitmap banner = repo.banner(app, () -> repicture(item));
                if (banner != null) {
                    composeBitmap("app:" + item.pkg + ":banner:" + banner.getGenerationId(), banner);
                    return;
                }
            }
            int accent = accentOf(item.pkg);
            composeTint("app:" + item.pkg + ":tint:" + Integer.toHexString(accent), accent, item);
            return;
        }
        // The access card has no picture: leave the wallpaper alone rather than flash.
        clearBackdrop();
    }

    private int accentOf(String pkg) {
        App app = pkg == null ? null : repo.app(pkg);
        return app == null ? Tint.NEUTRAL : repo.accent(app, () -> {
            if (current != null && pkg.equals(current.pkg)) repicture(current);
        });
    }

    /** A cached picture request failed or its metadata arrived: look again with the same item. */
    private void repicture(ContentItem item) {
        if (current == null || !item.key.equals(current.key) || backdropBox == null) return;
        artLink = null;
        setPicture(item);
    }

    private void composeBitmap(String link, final Bitmap bitmap) {
        if (link.equals(artLink)) return;
        artLink = link;
        cancelPending();
        composeInto(link, bitmap);
    }

    /** Composes {@code source} (already decoded) into the full-screen backdrop off the main thread. */
    private void composeInto(final String link, final Bitmap source) {
        if (fallback != null && backdropBox != null) backdropBox.removeCallbacks(fallback);
        fallback = null;
        nextAlpha = 1f; // programme art is opaque, unlike the calm tint
        Bitmap done = composed.get(link);
        if (done != null) {
            applyBitmap(done);
            return;
        }
        final int w = backdropWidth(), h = backdropHeight();
        final FrameLayout box = backdropBox;
        WidgetBoard.IO.execute(
                () -> {
                    Bitmap out = Backdrop.wide(source, w, h, light);
                    box.post(
                            () -> {
                                if (backdropBox == null || ui.oled() || !link.equals(artLink))
                                    return;
                                composed.put(link, out);
                                applyBitmap(out);
                            });
                });
    }

    private void composeLink(String link, String uri) {
        if (link.equals(artLink)) return;
        artLink = link;
        cancelPending();
        Bitmap cached = Posters.cached(uri, backdropWidth());
        if (cached != null) {
            composeInto(link, cached);
            return;
        }
        final FrameLayout box = backdropBox;
        pending = () -> Posters.load(
                activity,
                prefs,
                box,
                uri,
                backdropWidth(),
                bitmap -> {
                    if (!ui.oled() && link.equals(artLink)) {
                        composed.remove(link);
                        composeInto(link, bitmap);
                    }
                });
        fallback = () -> {
            if (link.equals(artLink)) clearBackdrop();
        };
        box.postDelayed(pending, PICTURE_DELAY);
        box.postDelayed(fallback, PICTURE_DELAY + 1500);
    }

    private void composeTint(String link, int accent, ContentItem item) {
        if (link.equals(artLink)) return;
        artLink = link;
        cancelPending();
        nextAlpha = light ? .6f : 1f;
        Bitmap done = composed.get(link);
        if (done != null) {
            applyBitmap(done);
            return;
        }
        final int w = backdropWidth(), h = backdropHeight();
        final FrameLayout box = backdropBox;
        WidgetBoard.IO.execute(
                () -> {
                    Bitmap out = Backdrop.tint(accent, w, h, light);
                    box.post(
                            () -> {
                                if (backdropBox == null || ui.oled() || !link.equals(artLink))
                                    return;
                                composed.put(link, out);
                                applyBitmap(out);
                            });
                });
    }

    private int backdropWidth() {
        return Math.min(ui.px(960), 1920);
    }

    private int backdropHeight() {
        return Math.max(1, Math.round(backdropWidth() * 9 / 16f));
    }

    private void applyBitmap(Bitmap bitmap) {
        applyBitmapNow(bitmap);
    }

    private void applyBitmapNow(final Bitmap bitmap) {
        final ImageView old = shown, next = hidden;
        if (ui.oled() || next == null || old == null) return;
        next.setImageBitmap(bitmap);
        next.animate().cancel();
        next.setAlpha(0f);
        float target = nextAlpha;
        if (feedback.motion()) {
            next.animate()
                    .alpha(target)
                    .setDuration(320)
                    .setInterpolator(Motion.EASE)
                    .withEndAction(
                            () -> {
                                if (old != shown) {
                                    old.setImageDrawable(null);
                                    old.setAlpha(0f);
                                }
                            })
                    .start();
        } else {
            next.setAlpha(target);
            old.setImageDrawable(null);
            old.setAlpha(0f);
        }
        hidden = old;
        shown = next;
    }

    private void clearBackdrop() {
        cancelPending();
        if (ui.oled()) {
            artLink = null;
            clearImage(shown);
            clearImage(hidden);
            return;
        }
        if (shown != null) {
            shown.animate().cancel();
            shown.animate().alpha(0f).setDuration(feedback.motion() ? 240 : 0).start();
        }
    }
    private static void clearImage(ImageView image) {
        if (image == null) return;
        image.animate().cancel();
        image.setImageDrawable(null);
        image.setAlpha(0f);
    }

    private void cancelPending() {
        if (backdropBox != null) {
            if (pending != null) backdropBox.removeCallbacks(pending);
            if (fallback != null) backdropBox.removeCallbacks(fallback);
        }
        pending = null;
        fallback = null;
    }
}
