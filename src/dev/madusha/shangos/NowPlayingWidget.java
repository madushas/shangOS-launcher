package dev.madusha.shangos;

import android.content.*;
import android.graphics.*;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.*;

/**
 * Now Playing: the media session of the app playing on this TV (Spotify, YouTube Music,
 * SoundCloud…) with its artwork, progress and previous / play-pause / next. Android hands media
 * sessions only to a notification listener, so shangOS declares one (MediaListener) that reads no
 * notifications; the user allows it once.
 */
final class NowPlayingWidget extends Widget {
    static final String[] MUSIC = {
        "com.spotify.tv.android",
        "com.google.android.youtube.tvmusic",
        "com.soundcloud.android",
        "com.apple.android.music",
        "deezer.android.tv",
        "com.amazon.music.tv",
        "com.aspiro.tidal",
        "ru.yandex.music",
        "com.google.android.youtube.tv"
    };
    static final float PAD = 18, ART = 104, TX = 136, CTRL_Y = 130;
    final Handler handler = new Handler(Looper.getMainLooper());
    final NowPlayingSession session;
    private final NowPlayingSession.Listener listener = this::render;
    private boolean observing, cleared;
    final FrameLayout art;
    final ImageView artImage;
    final Glyph artGlyph, playGlyph;
    final TextView source, title, artist, elapsed, remaining;
    final View track, fill;
    final FrameLayout prev, play, next;
    final TextView openPill;
    final LinearLayout shortcuts;
    String artKey = "";
    final Runnable tick =
            new Runnable() {
                public void run() {
                    progress();
                    if (active && playing()) handler.postDelayed(this, 1000);
                }
            };

    NowPlayingWidget(Context context, WidgetBoard.Host host, NowPlayingSession session) {
        super(context, host, WidgetBoard.width("music"));
        this.session = session;
        art = new FrameLayout(context);
        art.setClipToOutline(true);
        art.setBackground(round(light() ? Theme.black(0x14) : Theme.white(0x1A), 14));
        art.setElevation(px(3));
        addView(art, pos(ART, ART, PAD, PAD));
        artGlyph = new Glyph(context).kind("note").color(ink(0x80));
        art.addView(artGlyph, pos(40, 40, (ART - 40) / 2, (ART - 40) / 2));
        artImage = new ImageView(context);
        artImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.addView(artImage, new LayoutParams(-1, -1));
        float tw = w - TX - PAD;
        source = text("", 10.5f, ink(0x8C), "sans-serif-medium");
        source.setLetterSpacing(.08f);
        addView(source, pos(tw, 14, TX, 22));
        title = text("", 17, ink(0xFF), "sans-serif-medium");
        addView(title, pos(tw, 22, TX, 40));
        artist = text("", 13, ink(0xB3), "sans-serif");
        addView(artist, pos(tw, 17, TX, 66));
        track = new View(context);
        track.setBackground(round(ink(0x26), 1.5f));
        addView(track, pos(tw, 3, TX, 96));
        fill = new View(context);
        fill.setBackground(round(ink(0xD9), 1.5f));
        fill.setPivotX(0);
        addView(fill, pos(tw, 3, TX, 96));
        elapsed = text("", 10.5f, ink(0x80), "sans-serif");
        addView(elapsed, pos(60, 13, TX, 104));
        remaining = text("", 10.5f, ink(0x80), "sans-serif");
        remaining.setGravity(Gravity.RIGHT);
        addView(remaining, pos(60, 13, w - PAD - 60, 104));
        prev =
                button(
                        "previous",
                        34,
                        TX - 4,
                        CTRL_Y + 4,
                        0,
                        () -> {
                            session.previous();
                        });
        play =
                button(
                        "play",
                        42,
                        TX + 38,
                        CTRL_Y,
                        1,
                        () -> {
                            if (Promo.on) {
                                Promo.toggle();
                                render();
                                return;
                            }
                            session.togglePlayPause();
                        });
        next =
                button(
                        "next",
                        34,
                        TX + 88,
                        CTRL_Y + 4,
                        2,
                        () -> {
                            session.next();
                        });
        playGlyph = (Glyph) play.getChildAt(1);
        openPill =
                pill(
                        "Open",
                        3,
                        () -> {
                            if (session.appPackage() != null)
                                host.launch(session.appPackage());
                        });
        // Right-aligned by layout, not by translation: focus search goes by layout position.
        LayoutParams op = new LayoutParams(-2, px(32));
        op.gravity = Gravity.TOP | Gravity.RIGHT;
        op.rightMargin = px(PAD);
        op.topMargin = px(CTRL_Y + 5);
        addView(openPill, op);
        shortcuts = new LinearLayout(context);
        shortcuts.setClipChildren(false);
        shortcuts.setClipToPadding(false);
        addView(shortcuts, pos(tw + 10, 34, TX - 4, CTRL_Y + 4));
        observe();
        render();
    }

    private void observe() {
        if (cleared || observing) return;
        session.addListener(listener);
        observing = true;
    }

    private void unobserve() {
        if (!observing) return;
        session.removeListener(listener);
        observing = false;
    }

    private FrameLayout button(
            String kind, float size, float x, float y, int index, Runnable action) {
        FrameLayout b = new FrameLayout(getContext());
        View disc = new View(getContext());
        b.addView(disc, new LayoutParams(-1, -1));
        Glyph g = new Glyph(getContext()).kind(kind);
        float gs = size * .46f;
        b.addView(g, pos(gs, gs, (size - gs) / 2, (size - gs) / 2));
        b.setPivotX(px(size / 2));
        b.setPivotY(px(size / 2));
        control(
                b,
                index,
                1.14f,
                f -> {
                    disc.setBackground(oval(f ? focusFill() : restFill()));
                    g.color(f ? focusInk() : ink(0xF2));
                },
                () -> hero(),
                action);
        addView(b, pos(size, size, x, y));
        return b;
    }

    private TextView pill(String label, int index, Runnable action) {
        return pill(label, index, null, action);
    }

    /** A rounded text button; hero overrides the Home title while it is focused (app shortcuts). */
    private TextView pill(String label, int index, String[] hero, Runnable action) {
        TextView p = text(label, 12.5f, ink(0xF2), "sans-serif-medium");
        p.setGravity(Gravity.CENTER);
        p.setPadding(px(16), 0, px(16), 0);
        control(
                p,
                index,
                1.08f,
                f -> {
                    p.setBackground(round(f ? focusFill() : restFill(), 16));
                    p.setTextColor(f ? focusInk() : ink(0xF2));
                },
                () -> hero != null ? hero : hero(),
                action);
        return p;
    }

    @Override
    void setActive(boolean value) {
        if (value == active) return;
        super.setActive(value);
        if (value) {
            if (!cleared) session.refresh();
        } else handler.removeCallbacks(tick);
    }

    @Override
    void refresh() {
        if (active) session.refresh();
    }

    private boolean playing() {
        if (Promo.on) return Promo.playing;
        return session.playing();
    }

    private String appName(String pkg) {
        App a = pkg == null ? null : host.app(pkg);
        return a == null ? "" : AppOrder.label(host.prefs(), a);
    }

    /** Updates the widget in place; focus moves to a visible control if its control disappears. */
    private void render() {
        if (Promo.on) {
            promo();
            return;
        }
        View focused = findFocus();
        boolean allowed =
                Promo.on
                        || ProfileRules.mediaAllowed(
                                host.prefs().currentProfile(),
                                session.appPackage(),
                                host.prefs().kidAllowed());
        boolean has = session.has() && allowed;
        int media = has ? VISIBLE : GONE;
        for (View v : new View[] {prev, play, next, track, fill, elapsed, remaining, openPill})
            v.setVisibility(media);
        shortcuts.setVisibility(has ? GONE : VISIBLE);
        if (has) {
            String pkg = session.appPackage();
            source.setText(appName(pkg).toUpperCase(Locale.ENGLISH));
            title.setText(session.title());
            artist.setText(session.artist());
            prev.setAlpha(session.canPrevious() ? 1 : .4f);
            next.setAlpha(session.canNext() ? 1 : .4f);
            playGlyph.kind(playing() ? "pause" : "play");
            openPill.setText("Open " + appName(pkg));
            artwork();
            progress();
            handler.removeCallbacks(tick);
            if (active && playing()) handler.postDelayed(tick, 1000);
        } else {
            artKey = "";
            artImage.setImageDrawable(null);
            source.setText("NOW PLAYING");
            if (!allowed) {
                title.setText("Not available in Kids mode");
                artist.setText("This profile can't control that app.");
            } else {
                title.setText(session.access() ? "Nothing playing" : "See what's playing");
                artist.setText(
                        session.access()
                                ? "Music you play on this TV appears here."
                                : "Allow notification access for shangOS.");
            }
            fillShortcuts();
        }
        if (focused != null
                && (focused.getVisibility() != VISIBLE
                        || focused.getParent() == null
                        || !focused.isShown())) {
            View first = firstControl();
            if (first != null) first.requestFocus();
            else {
                View up = host.up();
                if (up != null) up.requestFocus();
            }
        }
    }

    /** The promo demo's song (Promo): the same layout as a real session, on a made-up clock. */
    private void promo() {
        for (View v : new View[] {prev, play, next, track, fill, elapsed, remaining, openPill})
            v.setVisibility(VISIBLE);
        shortcuts.setVisibility(GONE);
        prev.setAlpha(1);
        next.setAlpha(1);
        source.setText(Promo.SOURCE.toUpperCase(Locale.ENGLISH));
        title.setText(Promo.SONG);
        artist.setText(Promo.ARTIST);
        playGlyph.kind(Promo.playing ? "pause" : "play");
        openPill.setText("Open " + Promo.SOURCE);
        if (!artKey.equals("promo")) {
            artKey = "promo";
            fade(Promo.artwork(px(ART) * 2));
        }
        progress();
        handler.removeCallbacks(tick);
        if (active && Promo.playing) handler.postDelayed(tick, 1000);
    }

    private View firstControl() {
        if (play.getVisibility() == VISIBLE) return play;
        return shortcuts.getChildCount() > 0 ? shortcuts.getChildAt(0) : null;
    }

    private String shortcutKey = "";

    private void fillShortcuts() {
        ArrayList<String> apps = new ArrayList<>();
        Profiles.Profile profile = host.prefs().currentProfile();
        boolean adult = KidPolicy.isAdult(profile);
        if (!session.access() && adult) apps.add("@allow");
        else
            for (String pkg : MUSIC)
                if (host.app(pkg) != null
                        && ProfileRules.packageVisible(profile, pkg, host.prefs().kidAllowed())
                        && apps.size() < 2) apps.add(pkg);
        String key = String.join(",", apps);
        if (key.equals(shortcutKey)) return;
        shortcutKey = key;
        boolean hadFocus = shortcuts.hasFocus();
        shortcuts.removeAllViews();
        for (int i = 0; i < apps.size(); i++) {
            final String pkg = apps.get(i);
            String[] hero =
                    pkg.equals("@allow")
                            ? null
                            : new String[] {
                                "music:open:" + pkg,
                                appName(pkg),
                                "Open "
                                        + appName(pkg)
                                        + " and start something. It will show up here, with play,"
                                        + " pause and skip."
                            };
            TextView p =
                    pill(
                            pkg.equals("@allow") ? "Allow access" : appName(pkg),
                            i,
                            hero,
                            () -> {
                                if (pkg.equals("@allow"))
                                    host.start(
                                            new Intent(
                                                    "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
                                else host.launch(pkg);
                            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, px(32));
            lp.rightMargin = px(8);
            lp.topMargin = px(1);
            shortcuts.addView(p, lp);
        }
        if (hadFocus && shortcuts.getChildCount() > 0) shortcuts.getChildAt(0).requestFocus();
    }

    private void progress() {
        if (Promo.on) {
            long d = Promo.SONG_LENGTH, p = Promo.position();
            track.setVisibility(VISIBLE);
            fill.setVisibility(VISIBLE);
            fill.setScaleX(p / (float) d);
            elapsed.setText(time(p));
            remaining.setText("−" + time(d - p));
            return;
        }
        if (!session.has()) return;
        long duration = session.duration();
        if (duration <= 0) {
            fill.setScaleX(0);
            track.setVisibility(INVISIBLE);
            fill.setVisibility(INVISIBLE);
            elapsed.setText("");
            remaining.setText("");
            return;
        }
        long position = session.position();
        track.setVisibility(VISIBLE);
        fill.setVisibility(VISIBLE);
        fill.setScaleX(position / (float) duration);
        elapsed.setText(time(position));
        remaining.setText("−" + time(duration - position));
    }

    private static String time(long ms) {
        long s = ms / 1000;
        return s >= 3600
                ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    private void artwork() {
        Bitmap b = session.artBitmap();
        String link = session.artUri();
        String key = session.artKey();
        if (key.equals(artKey)) return;
        artKey = key;
        if (b != null) {
            fade(b);
            return;
        }
        artImage.setImageDrawable(null);
        if (link == null) return;
        final String url = link;
        final Context context = getContext().getApplicationContext();
        WidgetBoard.IO.execute(
                () -> {
                    Bitmap loaded = null;
                    try {
                        loaded =
                                Images.decode(
                                        Net.image(context, host.prefs(), url),
                                        px(ART) * 2,
                                        Bitmap.Config.RGB_565);
                    } catch (Exception e) {
                        Dbg.d("music", "art: " + e.getClass().getSimpleName());
                    }
                    final Bitmap result = loaded;
                    if (result != null)
                        post(
                                () -> {
                                    if (url.equals(artKey) || key.equals(artKey)) fade(result);
                                });
                });
    }

    private void fade(Bitmap b) {
        artImage.setImageBitmap(b);
        if (motion()) {
            artImage.setAlpha(0f);
            artImage.animate().alpha(1).setDuration(300).start();
        }
    }

    private String[] hero() {
        if (Promo.on)
            return new String[] {"music:promo", Promo.SONG, Promo.ARTIST + " · " + Promo.SOURCE};
        if (session.has())
            return new String[] {
                "music:" + session.title(),
                session.title(),
                Resume.join(session.artist(), appName(session.appPackage()))
            };
        return session.access()
                ? new String[] {
                    "music:none", "Now Playing", "Start music in an app and control it from Home."
                }
                : new String[] {
                    "music:allow",
                    "Now Playing",
                    "Allow notification access so shangOS can show and control the music playing on"
                            + " this TV. shangOS does not read your notifications."
                };
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        observe();
    }

    @Override
    protected void onDetachedFromWindow() {
        setActive(false);
        unobserve();
        handler.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }

    /** Idempotent teardown: remove the shared session observer and pending callbacks. */
    @Override
    void clear() {
        cleared = true;
        setActive(false);
        unobserve();
        handler.removeCallbacksAndMessages(null);
    }
}
