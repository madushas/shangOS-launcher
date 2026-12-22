package dev.madusha.shangos;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * The parts that stay while pages change: the compact pill of tabs at the top left, the matching
 * clock/status/power capsule at the top right, and the shade that darkens the wallpaper behind
 * Settings. Both are anchored to the base stage's edges (never centred by a measured translation),
 * so they stay responsive at every resolution and preview width; the radii are full pills.
 */
final class Chrome {
    /** Internal page keys; never shown. */
    private static final String PAGE_HOME = "home", PAGE_APPS = "apps",
            PAGE_SETTINGS = "settings";

    /** The pages, in tab order: Home and Settings only when all apps are below Home. */
    private final String[] pages;

    private final String[] titles;

    /** What the chrome needs from the launcher. */
    interface Host {
        boolean motion();

        /** True on a pale wallpaper (dark text). */
        boolean light();

        /** The sound of choosing something. */
        void click();

        /** The page being shown: one of {@link #pages}. */
        String page();

        /** Shows {@code page}; {@code focus}: its content takes focus, else the bar keeps it. */
        void showPage(String page, boolean focus);

        /** Home's first widget, or null when Home has none. */
        View firstWidget();

        /** Focus the first (or the selected) app tile. */
        void focusFirst();

        /** The power button was chosen: restart or shut down, after a confirmation. */
        void power();

        /** The quick-panel button was chosen: open the Quick panel overlay. */
        void openQuickPanel();

        /** The profile button was chosen: open the profile switcher (or honest notice). */
        void openProfileSwitch();
    }

    private final Context context;
    private final Ui ui;
    private final Handler handler;
    private final Host host;
    private final ArrayList<TextView> tabs = new ArrayList<>();
    private final FrameLayout bar;
    private final View indicator;
    private final GradientDrawable indicatorShape;
    private final TextView clock;
    private final StatusIcons status;
    private final LinearLayout capsule;
    private final Prefs prefs;
    private PowerButton power;
    private QuickButton quick;
    private ProfileButton profile;
    private NowPlayingChip chip;
    private int chipMaxPx = -1;
    private FrameLayout root;
    private final View shade, movieVeil;
    private ValueAnimator indicatorMove;
    private int indicatorColor = Theme.white(0x24);
    private boolean clockRunning, calm, movieNight;

    private final Runnable clockTick =
            new Runnable() {
                public void run() {
                    if (!clockRunning) return;
                    String now = Formats.time(context, System.currentTimeMillis());
                    clock.setText(now);
                    // Readable when TalkBack reaches it, but never a live region: no announcement
                    // every fifteen seconds, and no focus stolen from the page.
                    clock.setContentDescription(now);
                    status.refresh();
                    handler.postDelayed(this, 15000);
                }
            };

    Chrome(
            Context context,
            Ui ui,
            Handler handler,
            Host host,
            boolean appsBelow,
            Prefs prefs,
            NowPlayingSession session) {
        pages =
                appsBelow
                        ? new String[] {PAGE_HOME, PAGE_SETTINGS}
                        : new String[] {PAGE_HOME, PAGE_APPS, PAGE_SETTINGS};
        titles =
                appsBelow
                        ? new String[] {
                            ui.string(R.string.tab_home), ui.string(R.string.tab_settings)
                        }
                        : new String[] {
                            ui.string(R.string.tab_home),
                            ui.string(R.string.tab_apps),
                            ui.string(R.string.tab_settings)
                        };
        this.context = context;
        this.ui = ui;
        this.handler = handler;
        this.prefs = prefs;
        this.host = host;
        shade = new View(context);
        shade.setBackgroundColor(Theme.SHADE);
        shade.setAlpha(0);
        A11y.decorative(shade);
        movieVeil = new View(context);
        movieVeil.setBackgroundColor(Theme.MOVIE_VEIL);
        movieVeil.setVisibility(View.GONE);
        A11y.decorative(movieVeil);
        LinearLayout navigation = new LinearLayout(context);
        navigation.setGravity(Gravity.CENTER);
        for (int i = 0; i < pages.length; i++) {
            TextView tab = newTab(i);
            tabs.add(tab);
            navigation.addView(
                    tab, new LinearLayout.LayoutParams(-2, ui.px(ChromeLayout.TAB_H)));
        }
        bar = new FrameLayout(context);
        bar.setClipChildren(false);
        indicatorShape = ui.shape(Theme.white(0x24), ChromeLayout.tabRadius());
        indicator = new View(context);
        indicator.setBackground(indicatorShape);
        A11y.decorative(indicator);
        bar.addView(
                indicator,
                new FrameLayout.LayoutParams(0, ui.px(ChromeLayout.TAB_H), Gravity.CENTER_VERTICAL));
        bar.addView(navigation, new FrameLayout.LayoutParams(-2, -1));
        int bpad = ui.px(ChromeLayout.BAR_PAD);
        bar.setPadding(bpad, 0, bpad, 0);
        bar.setBackground(ui.glass(bar, false, ChromeLayout.barRadius()));
        status = new StatusIcons(context, handler, prefs);
        capsule = new LinearLayout(context);
        capsule.setOrientation(LinearLayout.HORIZONTAL);
        capsule.setGravity(Gravity.CENTER_VERTICAL);
        capsule.setPaddingRelative(
                ui.px(ChromeLayout.CAPSULE_PAD_L),
                0,
                ui.px(ChromeLayout.CAPSULE_PAD_R),
                0);
        capsule.setClipChildren(false);
        clock =
                ui.text(
                        "",
                        ChromeLayout.CLOCK_TEXT,
                        Theme.white(0xF2),
                        "sans-serif-medium");
        clock.setGravity(Gravity.CENTER_VERTICAL);
        clock.setLetterSpacing(.02f);
        clock.setFontFeatureSettings("tnum");
        chip =
                new NowPlayingChip(
                        context,
                        ui,
                        prefs,
                        session,
                        new NowPlayingChip.Host() {
                            @Override
                            public void click() {
                                host.click();
                            }

                            @Override
                            public void focusLastTab() {
                                tabs.get(pages.length - 1).requestFocus();
                            }

                            @Override
                            public void focusQuick() {
                                if (profileVisible()) profile.requestFocus();
                                else if (quick != null) quick.requestFocus();
                            }

                            @Override
                            public void leaveBarDown() {
                                Chrome.this.leaveBarDown(pageTabIndex());
                            }

                            @Override
                            public void chipChanged() {
                                if (chip != null) chip.post(Chrome.this::constrainChip);
                            }
                        });
        quick = new QuickButton(context);
        profile =
                new ProfileButton(
                        context,
                        ui,
                        prefs,
                        new ProfileButton.Host() {
                            public boolean light() {
                                return host.light();
                            }

                            public void click() {
                                host.click();
                            }

                            public void openProfileSwitch() {
                                host.openProfileSwitch();
                            }

                            public void focusPrevious() {
                                if (chip != null && chip.visible()) chip.focusLast();
                                else if (!tabs.isEmpty())
                                    tabs.get(pages.length - 1).requestFocus();
                            }

                            public void focusQuick() {
                                if (quick != null) quick.requestFocus();
                            }

                            public void leaveBarDown() {
                                Chrome.this.leaveBarDown(pageTabIndex());
                            }
                        });
    }

    private TextView newTab(int index) {
        TextView tab =
                ui.text(
                        titles[index],
                        ChromeLayout.TAB_TEXT,
                        Theme.textWhite(0xB3),
                        "sans-serif-medium");
        tab.setPadding(ui.px(ChromeLayout.TAB_PAD_X), 0, ui.px(ChromeLayout.TAB_PAD_X), 0);
        tab.setGravity(Gravity.CENTER);
        tab.setSingleLine(true);
        tab.setFontFeatureSettings("tnum");
        ui.focus(tab);
        tab.setOnClickListener(
                v -> {
                    host.click();
                    host.showPage(pages[index], true);
                });
        // One pill slides between tabs; leaving the bar it settles, translucent, on the current
        // page.
        tab.setOnFocusChangeListener(
                (v, focus) -> {
                    if (focus) moveIndicator(true);
                    else
                        tab.post(
                                () -> {
                                    if (focusedTab() < 0) moveIndicator(true);
                                });
                });
        tab.setOnKeyListener(
                (v, key, e) -> {
                    if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                    // Like tabs: Left and Right show the neighbouring page at once, the focus stays
                    // on the bar; Down goes into the page. In RTL the row is mirrored, so the keys
                    // swap (Left moves to the next tab).
                    boolean rtl = ui.rtl();
                    boolean forward = (key == KeyEvent.KEYCODE_DPAD_RIGHT) != rtl;
                    int edge = rtl ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT;
                    if (key == edge && index == pages.length - 1) {
                        if (chip != null && chip.visible()) chip.focusFirst();
                        else if (profileVisible()) profile.requestFocus();
                        else if (quick != null) quick.requestFocus();
                        return true;
                    }
                    if (key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT) {
                        int to = index + (forward ? 1 : -1);
                        if (to >= 0 && to < pages.length && e.getRepeatCount() == 0) {
                            tabs.get(to).requestFocus();
                            host.showPage(pages[to], false);
                        }
                        return true;
                    }
                    if (key != KeyEvent.KEYCODE_DPAD_DOWN) return false;
                    leaveBarDown(index);
                    return true;
                });
        return tab;
    }

    /** Down from a tab or the chip: into the page's first widget or focused tile. */
    private void leaveBarDown(int index) {
        View widget = index == 0 ? host.firstWidget() : null;
        if (!host.page().equals(pages[index])) host.showPage(pages[index], true);
        else if (widget != null) widget.requestFocus();
        else host.focusFirst();
    }

    /** The darkening layer that goes between the wallpaper and the page. */
    View shade() {
        return shade;
    }

    /** The tab bar, for the parts that fade it with the page. */
    FrameLayout bar() {
        return bar;
    }

    /** The status/clock/quick/power capsule, focus-blocked while an overlay is open. */
    android.view.ViewGroup capsule() {
        return capsule;
    }

    /** Movie night hides the top bar; Menu and the quick button have a safe path back. */
    boolean topBarHidden() { return movieNight; }

    View tab(int index) {
        return tabs.get(index);
    }

    /** The tab of the page being shown. */
    View pageTab() {
        return tabs.get(pageTabIndex());
    }

    /** Puts the tab bar (top left) and the clock/status capsule (top right) over {@code root}. */
    void addTo(FrameLayout root) {
        this.root = root;
        FrameLayout.LayoutParams bp =
                new FrameLayout.LayoutParams(-2, ui.px(ChromeLayout.BAR_H), Gravity.TOP | Gravity.START);
        bp.setMarginStart(ui.px(ui.baseLeft + Metrics.INSET));
        bp.topMargin = ui.px(ui.baseTop + ChromeLayout.TOP);
        root.addView(bar, bp);
        bar.post(
                () -> {
                    moveIndicator(false);
                    constrainChip();
                });
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> constrainChip());
        // The status icons, clock and power share one compact capsule, matching the tab bar.
        LinearLayout.LayoutParams chipLp =
                new LinearLayout.LayoutParams(-2, ui.px(ChromeLayout.CHIP_H));
        chipLp.setMarginEnd(ui.px(ChromeLayout.ICON_GAP));
        capsule.addView(chip, chipLp);
        chip.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> constrainChip());
        capsule.addOnLayoutChangeListener(
                (v, l, t, r, b, ol, ot, or, ob) -> {
                    if (r - l != or - ol) constrainChip();
                });
        LinearLayout.LayoutParams prl =
                new LinearLayout.LayoutParams(
                        ui.px(ChromeLayout.PROFILE), ui.px(ChromeLayout.PROFILE));
        prl.setMarginEnd(ui.px(ChromeLayout.ICON_GAP));
        capsule.addView(profile, prl);
        capsule.addView(status, new LinearLayout.LayoutParams(-2, -1));
        clock.setSingleLine(true);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -1);
        cl.setMarginStart(ui.px(ChromeLayout.ICON_GAP));
        capsule.addView(clock, cl);
        LinearLayout.LayoutParams ql =
                new LinearLayout.LayoutParams(
                        ui.px(ChromeLayout.QUICK_PANEL), ui.px(ChromeLayout.QUICK_PANEL));
        ql.setMarginStart(ui.px(ChromeLayout.ICON_GAP));
        capsule.addView(quick, ql);
        power = new PowerButton(context);
        LinearLayout.LayoutParams pl =
                new LinearLayout.LayoutParams(
                        ui.px(ChromeLayout.POWER), ui.px(ChromeLayout.POWER));
        pl.setMarginStart(ui.px(ChromeLayout.ICON_GAP + 4));
        capsule.addView(power, pl);
        FrameLayout.LayoutParams fp =
                new FrameLayout.LayoutParams(
                        -2, ui.px(ChromeLayout.CAPSULE_H), Gravity.TOP | Gravity.END);
        fp.setMarginEnd(ui.px(ui.baseLeft + Metrics.INSET));
        fp.topMargin = ui.px(ui.baseTop + ChromeLayout.TOP);
        root.addView(capsule, fp);
        root.addView(movieVeil, new FrameLayout.LayoutParams(-1, -1));
    }

    /** Colours of the tab bar, clock and shade for the current wallpaper. */
    void paint() {
        boolean light = host.light();
        bar.setBackground(ui.glass(bar, light, ChromeLayout.barRadius()));
        capsule.setBackground(ui.glass(capsule, light, ChromeLayout.capsuleRadius()));
        clock.setTextColor(Theme.ink(light, 0xF2));
        status.setInk(Theme.ink(light, 0xE6));
        ui.shadow(clock, 6, light);
        shade.setBackgroundColor(light ? Theme.SHADE_LIGHT : Theme.SHADE);
        if (power != null) power.invalidate();
        if (quick != null) quick.paint();
        if (profile != null) profile.paint();
        if (chip != null) chip.paint(light);
        // The current tab says so; the others are just their name.
        int current = pageTabIndex();
        for (int i = 0; i < tabs.size(); i++)
            tabs.get(i)
                    .setContentDescription(
                            i == current ? ui.string(R.string.tab_selected_description, titles[i])
                                    : titles[i]);
    }

    /** True while the top-bar profile button is shown (multiple profiles or the current is a Kid). */
    boolean profileVisible() { return profile != null && profile.getVisibility() == View.VISIBLE; }

    /** The profile list or current name changed: refresh the profile button and chip room. */
    void refreshProfile() {
        if (profile == null) return;
        profile.update();
        profile.post(this::constrainChip);
    }

    /**
     * Movie night: hides the whole top bar and shows the static veil over the launcher; false
     * restores both. No new animation or hardware API is involved.
     */
    void setMovieNight(boolean on) {
        if (movieNight == on) return;
        movieNight = on;
        bar.setVisibility(on ? View.GONE : View.VISIBLE);
        capsule.setVisibility(on ? View.GONE : View.VISIBLE);
        movieVeil.setVisibility(on ? View.VISIBLE : View.GONE);
    }

    /** Keeps the chip inside the room between the tab bar and the rest of the capsule. */
    private void constrainChip() {
        if (root == null
                || chip == null
                || power == null
                || bar.getWidth() == 0
                || capsule.getWidth() == 0) return;
        float unit = ui.unit;
        int fixedPx = capsule.getPaddingLeft() + capsule.getPaddingRight();
        for (int i = 0; i < capsule.getChildCount(); i++) {
            View child = capsule.getChildAt(i);
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) child.getLayoutParams();
            if (child == chip || child.getVisibility() == View.GONE) {
                if (child == chip) fixedPx += lp.leftMargin + lp.rightMargin;
                continue;
            }
            fixedPx += child.getWidth() + lp.leftMargin + lp.rightMargin;
        }
        // Absolute stage coordinates throughout: the bar and capsule are both offset by the base,
        // so the room between them is the same as on 16:9 (subtracting the offset from only one
        // side would overstate it by the base band).
        float max =
                ChromeLayout.chipMaxWidth(
                        root.getWidth() / unit,
                        bar.getRight() / unit,
                        fixedPx / unit,
                        ui.baseLeft + Metrics.INSET);
        int maxPx = ui.px(max);
        if (maxPx == chipMaxPx) return;
        chipMaxPx = maxPx;
        chip.setMaxWidth(maxPx);
    }

    /** The Now Playing chip setting changed in Settings: show or hide the chip now. */
    void refreshNowPlayingChip() {
        if (chip != null) chip.refresh();
    }

    /** The launcher is going away: drop the chip's session observer. */
    void clear() {
        if (chip != null) chip.clear();
    }

    /**
     * Calm: the tab bar and clock fade back (and the bar drifts up a little); false brings them
     * back. Quick to return, slow to leave.
     */
    void setCalm(boolean value) {
        if (calm == value) return;
        calm = value;
        long ms = value ? 1400 : 180;
        bar.animate()
                .alpha(value ? .22f : 1)
                .translationY(value ? -ui.px(4) : 0)
                .setDuration(host.motion() ? ms : 0)
                .setInterpolator(Motion.EASE)
                .start();
        capsule.animate()
                .alpha(value ? .45f : 1)
                .setDuration(host.motion() ? ms : 0)
                .setInterpolator(Motion.EASE)
                .start();
    }

    void setClockVisible(boolean visible) {
        clock.setVisibility(visible ? View.VISIBLE : View.GONE);
        clock.post(this::constrainChip);
    }

    /** Shows the time now and every 15 seconds until {@link #stopClock}. */
    void startClock() {
        handler.removeCallbacks(clockTick);
        clockRunning = true;
        handler.post(clockTick);
        status.start();
    }

    void stopClock() {
        clockRunning = false;
        handler.removeCallbacks(clockTick);
        status.stop();
    }

    private int focusedTab() {
        for (int i = 0; i < tabs.size(); i++) if (tabs.get(i).hasFocus()) return i;
        return -1;
    }

    /** True while a tab has focus: the tab's own label is the announcement, so don't repeat it. */
    boolean tabFocused() { return focusedTab() >= 0; }

    private int pageTabIndex() {
        String page = host.page();
        return page.equals("settings") ? pages.length - 1 : page.equals("apps") ? 1 : 0;
    }

    /**
     * Slides the tab pill under the focused tab (white), or the current page's tab (glass) when
     * focus is elsewhere.
     */
    void moveIndicator(boolean animate) {
        if (tabs.isEmpty()) return;
        boolean light = host.light();
        int focused = focusedTab(), current = pageTabIndex();
        int index = focused >= 0 ? focused : current;
        View target = tabs.get(index), row = (View) target.getParent();
        if (target.getWidth() == 0) {
            target.post(() -> moveIndicator(false));
            return;
        }
        final float fromX = indicator.getTranslationX(),
                toX = row.getLeft() + target.getLeft() - ((View) row.getParent()).getPaddingLeft();
        final int fromW = indicator.getLayoutParams().width,
                toW = target.getWidth(),
                fromColor = indicatorColor,
                toColor =
                        focused >= 0
                                ? Theme.focusFill(light)
                                : (light ? Theme.white(0xE6) : Theme.white(0x24));
        final int[] fromText = new int[tabs.size()], toText = new int[tabs.size()];
        for (int i = 0; i < tabs.size(); i++) {
            fromText[i] = tabs.get(i).getCurrentTextColor();
            toText[i] =
                    i == focused
                            ? Theme.focusInk(light)
                            : Theme.text(light, i == current ? 0xFF : 0xA6);
        }
        if (indicatorMove != null) indicatorMove.cancel();
        ArgbEvaluator argb = new ArgbEvaluator();
        ValueAnimator.AnimatorUpdateListener step =
                a -> {
                    float f = (float) a.getAnimatedValue();
                    indicator.setTranslationX(fromX + (toX - fromX) * f);
                    ViewGroup.LayoutParams lp = indicator.getLayoutParams();
                    lp.width = Math.round(fromW + (toW - fromW) * f);
                    indicator.setLayoutParams(lp);
                    indicatorColor = (int) argb.evaluate(f, fromColor, toColor);
                    indicatorShape.setColor(indicatorColor);
                    // The text flips quickly, so it never matches the pill mid-way.
                    float t = Math.max(0, Math.min(1, (f - .12f) / .3f));
                    for (int i = 0; i < tabs.size(); i++)
                        tabs.get(i)
                                .setTextColor((int) argb.evaluate(t, fromText[i], toText[i]));
                };
        indicatorMove = ValueAnimator.ofFloat(0, 1);
        indicatorMove.addUpdateListener(step);
        if (!animate || !host.motion() || fromW == 0) {
            indicatorMove.setDuration(0);
        } else {
            indicatorMove.setDuration(280);
            indicatorMove.setInterpolator(Motion.EASE);
        }
        indicatorMove.start();
    }

    /** The power button at the end of the status capsule: a circle with a gap and a stroke. */
    private final class PowerButton extends View {
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF();

        PowerButton(Context context) {
            super(context);
            ui.focus(this);
            setContentDescription(ui.string(R.string.chrome_power_description));
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeCap(Paint.Cap.ROUND);
            setOnFocusChangeListener((v, f) -> invalidate());
            setOnClickListener(v -> host.power());
            setOnKeyListener(
                    (v, key, e) -> {
                        if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                        boolean rtl = ui.rtl();
                        int towardQuick =
                                rtl ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT;
                        int away = rtl ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT;
                        if (key == towardQuick) {
                            if (quick != null) quick.requestFocus();
                            return true;
                        }
                        return key == away;
                    });
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), u = Math.min(w, h) / 28f;
            if (hasFocus()) {
                ring.setStyle(Paint.Style.FILL);
                ring.setColor(Theme.focusFill(host.light()));
                c.drawCircle(w / 2, h / 2, Math.min(w, h) / 2, ring);
                ring.setColor(Theme.focusInk(host.light()));
            } else {
                ring.setColor(Theme.ink(host.light(), 0xE6));
            }
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(2.2f * u);
            oval.set(w / 2 - 8 * u, h / 2 - 7 * u, w / 2 + 8 * u, h / 2 + 9 * u);
            c.drawArc(oval, -60, 300, false, ring);
            c.drawLine(w / 2, h / 2 - 10 * u, w / 2, h / 2 - 1 * u, ring);
        }
    }

    /** The quick-panel button beside power: the shared sliders glyph in a round focus pill. */
    private final class QuickButton extends FrameLayout {
        private final Glyph glyph;

        QuickButton(Context context) {
            super(context);
            ui.focus(this);
            setContentDescription(ui.string(R.string.chrome_quick_panel_description));
            glyph = new Glyph(context).kind("quick");
            addView(
                    glyph,
                    new FrameLayout.LayoutParams(
                            ui.px(ChromeLayout.QUICK_GLYPH),
                            ui.px(ChromeLayout.QUICK_GLYPH),
                            Gravity.CENTER));
            setOnFocusChangeListener((v, focused) -> paint());
            setOnClickListener(
                    v -> {
                        host.click();
                        host.openQuickPanel();
                    });
            setOnKeyListener(
                    (v, key, e) -> {
                        if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                        boolean rtl = ui.rtl();
                        int towardPrevious =
                                rtl ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT;
                        int towardNext =
                                rtl ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT;
                        if (key == towardPrevious) {
                            if (profileVisible()) profile.requestFocus();
                            else if (chip != null && chip.visible()) chip.focusLast();
                            else tabs.get(pages.length - 1).requestFocus();
                            return true;
                        }
                        if (key == towardNext) {
                            if (power != null) power.requestFocus();
                            return true;
                        }
                        return false;
                    });
            paint();
        }

        void paint() {
            boolean light = host.light();
            boolean focused = hasFocus();
            setBackground(
                    focused
                            ? ui.shape(
                                    Theme.focusFill(light), ChromeLayout.QUICK_PANEL / 2f)
                            : null);
            glyph.color(focused ? Theme.focusInk(light) : Theme.ink(light, 0xE6));
        }
    }

}
