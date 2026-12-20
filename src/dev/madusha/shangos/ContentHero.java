package dev.madusha.shangos;

import android.app.Activity;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The top of the Content first Home: the focused thing, large. Which app it is in (with a small
 * app badge), its title, the line under it (episode and time left, or when the app was last
 * opened), a short description and one solid primary button; with its picture fading in behind the
 * page, clear of the text ({@link Backdrop#wide}). {@link #show} cross-fades to a new item. The
 * text and the button keep their places whatever is shown, so the page does not jump while focus
 * moves.
 */
final class ContentHero {
    /** How long focus must rest before its picture is loaded: a held key skips the ones between. */
    private static final long PICTURE_DELAY = 140;

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Feedback feedback;
    private final boolean light;
    private FrameLayout view, texts, info;
    private TextView source, title, meta, description, button, left;
    private AppArt sourceArt;
    private View track, fill;
    private ImageView backdrop;
    private ContentItem current;
    private String key = "", artLink;
    private Runnable pending;

    /** The last few pictures made, so going back and forth between two apps makes none. */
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
            boolean light) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.repo = repo;
        this.feedback = feedback;
        this.light = light;
    }

    /** The hero's text and button; the caller places it ({@link ContentLayout#heroY}). */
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
        source = ui.line("", Metrics.MICRO, Theme.ink(light, 0xB3), "sans-serif-medium");
        source.setGravity(Gravity.CENTER_VERTICAL);
        ui.shadow(source, 6, light);
        texts.addView(
                source,
                ui.pos(
                        ContentLayout.HERO_W - ContentLayout.SOURCE_X,
                        ContentLayout.SOURCE_H,
                        ContentLayout.SOURCE_X,
                        ContentLayout.SOURCE_Y));
        title = ui.line("", Metrics.DISPLAY, Theme.ink(light, 0xFF), "sans-serif-medium");
        title.setLetterSpacing(-.035f);
        title.getPaint().setFakeBoldText(true); // Inter Medium is the bundled weight; the hero needs more
        ui.shadow(title, 10, light);
        texts.addView(
                title,
                ui.pos(ContentLayout.HERO_W, ContentLayout.TITLE_H, 0, ContentLayout.TITLE_Y));
        meta = ui.line("", Metrics.MICRO, Theme.ink(light, 0xCC), "sans-serif-medium");
        ui.shadow(meta, 6, light);
        texts.addView(
                meta,
                ui.pos(ContentLayout.HERO_W, ContentLayout.META_H, 0, ContentLayout.META_Y));
        if (ContentLayout.description()) {
            description = ui.text("", Metrics.CAPTION, Theme.ink(light, 0xCC), "sans-serif");
            description.setMaxLines(2);
            description.setEllipsize(android.text.TextUtils.TruncateAt.END);
            description.setLineSpacing(0, 1.15f);
            ui.shadow(description, 6, light);
            texts.addView(
                    description,
                    ui.pos(
                            ContentLayout.DESC_W,
                            ContentLayout.DESC_H,
                            0,
                            ContentLayout.DESC_Y));
        }
        view.addView(texts, ui.pos(ContentLayout.HERO_W, ContentLayout.actionsY(), 0, 0));
        button = ui.line("", Metrics.CAPTION, Theme.primaryInk(light), "sans-serif-medium");
        button.setGravity(Gravity.CENTER);
        ui.focus(button);
        paint(false);
        button.setOnFocusChangeListener(
                (v, focused) -> {
                    paint(focused);
                    lift(focused);
                });
        view.addView(
                button,
                ui.pos(
                        ContentLayout.BUTTON_W,
                        ContentLayout.BUTTON_H,
                        0,
                        ContentLayout.actionsY()));
        info = new FrameLayout(activity);
        info.setClipChildren(false);
        float x = ContentLayout.BUTTON_W + 16, y = ContentLayout.actionsY();
        track = new View(activity);
        track.setBackground(ui.shape(Theme.ink(light, 0x40), 1.5f));
        info.addView(
                track,
                ui.pos(
                        ContentLayout.TRACK_W,
                        3,
                        0,
                        ContentLayout.BUTTON_H / 2f - 1.5f));
        fill = new View(activity);
        fill.setBackground(ui.shape(Theme.ink(light, 0xF2), 1.5f));
        info.addView(
                fill,
                ui.pos(
                        ContentLayout.TRACK_W,
                        3,
                        0,
                        ContentLayout.BUTTON_H / 2f - 1.5f));
        left = ui.line("", Metrics.CAPTION, Theme.ink(light, 0xCC), "sans-serif-medium");
        left.setGravity(Gravity.CENTER_VERTICAL);
        ui.shadow(left, 6, light);
        info.addView(
                left,
                ui.pos(
                        150,
                        ContentLayout.BUTTON_H,
                        ContentLayout.TRACK_W + 12,
                        0));
        view.addView(info, ui.pos(250, ContentLayout.BUTTON_H, x, y));
        backdrop = new ImageView(activity);
        backdrop.setScaleType(ImageView.ScaleType.FIT_XY);
        backdrop.setAlpha(0f);
        return view;
    }

    /** The picture behind the page: add it to the page before everything else, full screen. */
    ImageView backdrop() {
        return backdrop;
    }

    /** The button: the page wires its keys. */
    TextView button() {
        return button;
    }

    /** What the hero shows now, or null. */
    ContentItem item() {
        return current;
    }

    /** The page is about to be rebuilt: drop the views and what was waiting for them. */
    void clear() {
        if (backdrop != null && pending != null) backdrop.removeCallbacks(pending);
        pending = null;
        view = null;
        texts = null;
        info = null;
        source = null;
        sourceArt = null;
        title = null;
        meta = null;
        description = null;
        button = null;
        left = null;
        track = null;
        fill = null;
        backdrop = null;
        current = null;
        key = "";
        artLink = null;
        composed.clear();
    }

    /** Cross-fades to {@code item} (nothing happens if it is what is shown already). */
    void show(ContentItem item) {
        if (view == null || item.key.equals(key)) return;
        key = item.key;
        current = item;
        setPicture(item.art);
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
        boolean badge = item.kind == ContentItem.PROGRAMME && app != null;
        source.setText(item.source);
        sourceArt.setVisibility(badge ? View.VISIBLE : View.GONE);
        if (badge) sourceArt.rebind(app);
        title.setText(item.title);
        meta.setText(item.meta);
        if (description != null) description.setText(item.description);
        button.setText(item.action);
        button.setContentDescription(item.action + " " + item.title);
        boolean bar = item.progress >= 0;
        track.setVisibility(bar ? View.VISIBLE : View.GONE);
        fill.setVisibility(bar ? View.VISIBLE : View.GONE);
        left.setVisibility(bar ? View.VISIBLE : View.GONE);
        if (bar) {
            fill.getLayoutParams().width = ui.px(ContentLayout.TRACK_W * item.progress);
            fill.requestLayout();
            left.setText(item.left);
        }
    }

    // ---- the button ----

    private void paint(boolean focused) {
        button.setBackground(
                ui.shape(
                        focused ? Theme.focusFill(light) : Theme.primaryFill(light),
                        ContentLayout.BUTTON_H / 2f));
        button.setTextColor(focused ? Theme.focusInk(light) : Theme.primaryInk(light));
    }

    private void lift(boolean focused) {
        button.animate().cancel();
        button.setElevation(ui.px(focused ? 10 : 2));
        float scale = focused ? 1.07f : 1f;
        if (feedback.motion())
            button.animate()
                    .scaleX(scale)
                    .scaleY(scale)
                    .setDuration(focused ? 360 : 240)
                    .setInterpolator(Motion.EASE)
                    .start();
        else {
            button.setScaleX(scale);
            button.setScaleY(scale);
        }
    }

    // ---- the picture ----

    private void setPicture(String link) {
        final ImageView picture = backdrop;
        if (picture == null || (link == null ? artLink == null : link.equals(artLink))) return;
        artLink = link;
        if (pending != null) picture.removeCallbacks(pending);
        pending = null;
        if (link == null) {
            fade(picture, 0);
            return;
        }
        Bitmap done = composed.get(link);
        if (done != null) {
            apply(picture, link, done);
            return;
        }
        final int width = ui.px(480);
        Bitmap cached = Posters.cached(link, width);
        if (cached != null) {
            compose(picture, link, cached);
            return;
        }
        fade(picture, 0);
        pending =
                () ->
                        Posters.load(
                                activity,
                                prefs,
                                picture,
                                link,
                                width,
                                bitmap -> {
                                    if (backdrop == picture && link.equals(artLink))
                                        compose(picture, link, bitmap);
                                });
        picture.postDelayed(pending, PICTURE_DELAY);
    }

    /** Makes the page's picture off the main thread (a bitmap and two masks), then shows it. */
    private void compose(ImageView picture, String link, Bitmap poster) {
        final int w = ui.px(480), h = ui.px(270);
        WidgetBoard.IO.execute(
                () -> {
                    Bitmap out = Backdrop.wide(poster, w, h);
                    picture.post(
                            () -> {
                                composed.put(link, out);
                                apply(picture, link, out);
                            });
                });
    }

    private void apply(ImageView picture, String link, Bitmap bitmap) {
        if (backdrop != picture || !link.equals(artLink)) return; // focus has moved on
        picture.setImageBitmap(bitmap);
        fade(picture, light ? .55f : 1f);
    }

    private void fade(ImageView picture, float alpha) {
        picture.animate().cancel();
        if (feedback.motion())
            picture.animate().alpha(alpha).setDuration(320).setInterpolator(Motion.EASE).start();
        else picture.setAlpha(alpha);
    }
}
