package dev.madusha.shangos;

import android.app.Activity;
import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

import java.util.*;
import java.util.concurrent.*;

/**
 * Home pages. The widgets chosen in Settings flow, in order, into pages of one row each (864 design
 * units wide). The favourites stay below every page. Left and Right past the last control of a page
 * turn the page; focus moves inside a page with the platform's FocusFinder, limited to that page.
 */
final class WidgetBoard extends FrameLayout {
    static final float W = 960,
            H = 420,
            X = 48,
            ROW_Y = Metrics.WIDGET_ROW_Y,
            ROW_H = 186,
            ROW_W = 864,
            GAP = 16,
            DOTS_Y = 408;

    /** Every widget, in the default order (the catalogue is {@link WidgetCatalog}). */
    static final String[] IDS = WidgetCatalog.IDS;

    /**
     * Widgets do their network and disk work here, away from the launcher's own loader (wallpapers,
     * apps).
     */
    static final ExecutorService IO =
            Executors.newFixedThreadPool(
                    2,
                    r -> {
                        Thread t = new Thread(r, "shangOS widgets");
                        t.setDaemon(true);
                        t.setPriority(Thread.MIN_PRIORITY + 1);
                        return t;
                    });

    interface Host {
        /** The launcher's own {@link Ui}: widgets share it, so a design unit is the same size. */
        Ui ui();

        float unit();

        /** The blurred wallpaper that glass cards draw (see {@link Frost}). */
        Frost frost();

        boolean light();

        boolean motion();

        void step(int index);

        void open();

        void hero(String key, String title, String detail);

        View up();

        View down(float screenX);

        /** The page changed; direction is +1 (right) or -1. */
        void pageChanged(int direction);

        App app(String pkg);

        View art(String pkg);

        void launch(String pkg);

        void start(Intent intent);

        /** Central owner-aware launch guard for programme and deep-link intents. */
        void launchIntent(Intent intent, String pkgHint);

        Prefs prefs();

        Activity activity();

        /** The launcher's shared media session, which the Now Playing widget observes. */
        NowPlayingSession session();
    }

    static String title(Words words, String id) {
        return WidgetCatalog.title(words, id);
    }

    static String glyph(String id) {
        return WidgetCatalog.glyph(id);
    }

    static String about(Words words, String id) {
        return WidgetCatalog.about(words, id);
    }

    /** The most a growable card may become, so one card alone on a page is not stretched out. */
    static final float MAX_GROW = 560;

    static boolean growable(String id) {
        return WidgetCatalog.growable(id);
    }

    /**
     * The width of each card on a page, so the page fills its row with no empty slot: spare width
     * (from a missing card, say) is shared by the growable cards, up to MAX_GROW each. The group is
     * then centred; {@code layout} is the page's ids.
     */
    static float[] fit(List<String> layout) {
        return CardFit.widths(
                layout, id -> width(id), WidgetCatalog::growable, ROW_W, GAP, MAX_GROW);
    }

    static float width(String id) {
        if (id.equals("inputs")) return InputsWidget.widthFor(InputsWidget.count);
        return WidgetCatalog.width(id);
    }

    /**
     * All widgets in the saved order, and which of them are on. A widget added in a later version
     * goes in after the one it follows in IDS.
     */
    static ArrayList<String> order(Prefs prefs) {
        ArrayList<String> ids = new ArrayList<>();
        if (Promo.on) {
            ids.addAll(Arrays.asList(Promo.ORDER));
            return ids;
        }
        for (String id : prefs.widgetOrder().split(","))
            if (Arrays.asList(IDS).contains(id) && !ids.contains(id)) ids.add(id);
        for (int i = 0; i < IDS.length; i++)
            if (!ids.contains(IDS[i])) ids.add(i == 0 ? 0 : ids.indexOf(IDS[i - 1]) + 1, IDS[i]);
        return ids;
    }

    /**
     * Weather is opt-in (its own preference, off by default); every other widget is on unless
     * listed in widget_off.
     */
    static boolean on(Prefs prefs, String id) {
        if (Promo.on) return Arrays.asList(Promo.ORDER).contains(id);
        if (id.equals("weather")) return prefs.weather();
        return !Arrays.asList(prefs.widgetOff().split(",")).contains(id);
    }

    static void save(Prefs prefs, List<String> order, Set<String> off) {
        HashSet<String> others = new HashSet<>(off);
        others.remove("weather");
        prefs.saveWidgets(
                Promo.on ? null : String.join(",", order),
                String.join(",", others),
                !off.contains("weather")); // the promo order is not the user's
    }

    /**
     * Pages of widget ids, packed left to right into rows of ROW_W. Inputs needs a TV with inputs
     * and Weather needs the network (the offline build and Offline mode hide it); without them they
     * are skipped.
     */
    static ArrayList<ArrayList<String>> pages(Prefs prefs, boolean inputs) {
        ArrayList<ArrayList<String>> pages = new ArrayList<>();
        ArrayList<String> row = null;
        float used = 0;
        boolean network = Net.enabled(prefs);
        boolean kid = !KidPolicy.isAdult(prefs.currentProfile());
        for (String id : order(prefs)) {
            if (!on(prefs, id)) continue;
            if (kid && (id.equals("control") || id.equals("inputs"))) continue;
            if (!WidgetCatalog.available(id, inputs, network)) continue;
            float w = width(id);
            if (row == null || used + GAP + w > ROW_W) {
                row = new ArrayList<>();
                pages.add(row);
                used = w;
            } else used += GAP + w;
            row.add(id);
        }
        return pages;
    }

    /**
     * Pages of widget slots, packed into 4 x 2 cells by {@link BoardPacker}. Each slot carries its
     * id and its 2-D position and size, so the board no longer centres a single row.
     */
    static ArrayList<ArrayList<BoardPacker.Slot>> slotPages(Prefs prefs, boolean inputs) {
        ArrayList<ArrayList<BoardPacker.Slot>> pages = new ArrayList<>();
        boolean network = Net.enabled(prefs);
        boolean kid = !KidPolicy.isAdult(prefs.currentProfile());
        ArrayList<BoardPacker.Item> items = new ArrayList<>();
        for (String id : order(prefs)) {
            if (!on(prefs, id)) continue;
            if (kid && (id.equals("control") || id.equals("inputs"))) continue;
            if (!WidgetCatalog.available(id, inputs, network)) continue;
            BoardPacker.Size picked = WidgetCatalog.chosen(prefs.widgetSizes(), id);
            BoardPacker.Size sz = picked != null ? picked : WidgetCatalog.size(id);
            // A picked size is kept exactly. Otherwise a card may shrink to fit or grow into a
            // hole, except Up Next and Inputs, which do not work smaller.
            BoardPacker.Size min = sz, max = sz;
            if (picked == null) {
                if (!id.equals("upnext") && !id.equals("inputs")) min = BoardPacker.Size.S;
                BoardPacker.Size[] all = WidgetCatalog.sizes(id);
                max = all[all.length - 1];
            }
            items.add(new BoardPacker.Item(id, sz, min, max));
        }
        return BoardPacker.pages(items);
    }

    final Host host;
    final ArrayList<ArrayList<BoardPacker.Slot>> layout;
    final ArrayList<FrameLayout> pageViews = new ArrayList<>();
    final ArrayList<ArrayList<Widget>> widgets = new ArrayList<>();
    final LinearLayout dots;
    final View dock;
    int index;
    boolean active;

    WidgetBoard(Context context, Host host, ArrayList<ArrayList<BoardPacker.Slot>> layout, int start) {
        super(context);
        this.host = host;
        this.layout = layout;
        setClipChildren(false);
        setClipToPadding(false);
        index = Math.max(0, Math.min(layout.size() - 1, start));
        for (int p = 0; p < layout.size(); p++) {
            FrameLayout page = new FrameLayout(context);
            page.setClipChildren(false);
            page.setClipToPadding(false);
            ArrayList<Widget> list = new ArrayList<>();
            for (BoardPacker.Slot slot : layout.get(p)) {
                Widget w = create(slot.id, slot.width(), slot.height());
                if (w == null) continue;
                page.addView(
                        w,
                        lp(
                                slot.width(),
                                slot.height(),
                                Metrics.side() + slot.x(),
                                BoardPacker.topY() + slot.y()));
                list.add(w);
            }
            page.setVisibility(p == index ? VISIBLE : INVISIBLE);
            addView(page, new LayoutParams(-1, -1));
            pageViews.add(page);
            widgets.add(list);
        }
        // The page dock: a quiet glass pill under the cards, one dot per page, the current
        // page a wide pill. It mirrors with the layout so page one is on the right in RTL.
        FrameLayout dockView = new FrameLayout(context);
        LayoutParams dp = new LayoutParams(-1, px(10));
        dp.gravity = Gravity.TOP;
        // Midway between the last card and the dock, whatever the layout size leaves there.
        float below = BoardPacker.topY() + BoardPacker.gridHeight();
        float dockTop = Metrics.DOCK_BOTTOM - Metrics.dockTileH;
        dp.topMargin = px((below + dockTop) / 2 - 5);
        addView(dockView, dp);
        dock = dockView;
        dots = new LinearLayout(context);
        dots.setGravity(Gravity.CENTER_VERTICAL);
        dots.setLayoutDirection(
                host.ui().rtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        dockView.addView(dots, new FrameLayout.LayoutParams(-2, -1, Gravity.CENTER));
        for (int p = 0; p < layout.size(); p++) {
            View dot = new View(context);
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(px(PageDock.DOT), px(PageDock.DOT));
            l.leftMargin = l.rightMargin = px(PageDock.GAP / 2f);
            dots.addView(dot, l);
        }
        dockView.setVisibility(layout.size() > 1 ? VISIBLE : GONE);
        paintDots(false);
    }

    private Widget create(String id, float width, float height) {
        Context c = getContext();
        switch (id) {
            case "upnext":
                return new UpNextWidget(c, host, width, height);
            case "clock":
                return new ClockWidget(c, host, width, height);
            case "weather":
                return new WeatherWidget(c, host, width, height);
            case "music":
                return new NowPlayingWidget(c, host, host.session(), width, height);
            case "control":
                return new ControlWidget(c, host, width, height);
            case "inputs":
                return new InputsWidget(c, host, width, height);
            default:
                return null;
        }
    }

    int px(float v) {
        return Math.round(v * host.unit());
    }

    LayoutParams lp(float w, float h, float x, float y) {
        LayoutParams p = new LayoutParams(px(w), px(h));
        p.gravity = Gravity.TOP | Gravity.START;
        p.setMarginStart(px(x));
        p.topMargin = px(y);
        return p;
    }

    void setActive(boolean value) {
        active = value;
        for (int p = 0; p < widgets.size(); p++)
            for (Widget w : widgets.get(p)) w.setActive(value && p == index);
    }

    void refresh() {
        for (Widget w : widgets.get(index)) w.refresh();
    }

    /** Tear down every widget's outside work before the board is replaced. */
    void clear() {
        for (ArrayList<Widget> list : widgets)
            for (Widget w : list) {
                w.setActive(false);
                w.clear();
            }
    }

    @Override
    protected void onDetachedFromWindow() {
        for (ArrayList<Widget> list : widgets) for (Widget w : list) w.setActive(false);
        super.onDetachedFromWindow();
    }

    /** The current page's dot is a short pill; the others are small, quiet dots. */
    private void paintDots(boolean animate) {
        int on = host.light() ? Theme.DOT_ON_LIGHT : Theme.DOT_ON,
                off = host.light() ? Theme.DOT_OFF_LIGHT : Theme.DOT_OFF;
        float[] widths = PageDock.widths(dots.getChildCount(), index);
        for (int i = 0; i < dots.getChildCount(); i++) {
            View dot = dots.getChildAt(i);
            GradientDrawable d = new GradientDrawable();
            d.setCornerRadius(px(PageDock.DOT / 2f));
            d.setColor(i == index ? on : off);
            dot.setBackground(d);
            LinearLayout.LayoutParams l = (LinearLayout.LayoutParams) dot.getLayoutParams();
            int target = px(widths[i]);
            if (l.width == target) continue;
            if (animate && host.motion()) {
                final int from = l.width;
                android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0, 1);
                a.setDuration(320);
                a.setInterpolator(Motion.EASE);
                a.addUpdateListener(
                        v -> {
                            l.width =
                                    Math.round(
                                            from + (target - from) * (float) v.getAnimatedValue());
                            dot.setLayoutParams(l);
                        });
                a.start();
            } else {
                l.width = target;
                dot.setLayoutParams(l);
            }
        }
    }

    /**
     * Focus stays inside the current page; past its edges it turns the page, goes up to the tabs or
     * down to the apps.
     */
    @Override
    public View focusSearch(View focused, int direction) {
        if (focused == null
                || index >= pageViews.size()
                || !isDescendant(pageViews.get(index), focused))
            return super.focusSearch(focused, direction);
        View next =
                FocusFinder.getInstance().findNextFocus(pageViews.get(index), focused, direction);
        if (next != null) return next;
        switch (direction) {
            case FOCUS_LEFT:
                return flip(-1, focused);
            case FOCUS_RIGHT:
                return flip(1, focused);
            case FOCUS_UP:
                return host.up();
            case FOCUS_DOWN:
                {
                    View down = host.down(centerX(focused));
                    return down != null ? down : focused;
                }
            default:
                return super.focusSearch(focused, direction);
        }
    }

    static boolean isDescendant(ViewGroup parent, View v) {
        for (ViewParent p = v.getParent(); p != null; p = p.getParent())
            if (p == parent) return true;
        return false;
    }

    static float centerX(View v) {
        int[] l = new int[2];
        v.getLocationOnScreen(l);
        return l[0] + v.getWidth() / 2f;
    }

    static float centerY(View v) {
        int[] l = new int[2];
        v.getLocationOnScreen(l);
        return l[1] + v.getHeight() / 2f;
    }

    /**
     * Turns to the next (+1) or previous (-1) page and returns the control to focus there: the one
     * nearest the edge it was entered from, at about the same height. At the first or last page the
     * row nudges and stays.
     */
    View flip(int direction, View from) {
        int next = index + direction;
        if (next < 0 || next >= layout.size()) {
            nudge(direction);
            return from;
        }
        float y = from == null ? 0 : centerY(from);
        show(next, direction);
        View target = edge(direction > 0, y);
        return target != null ? target : from;
    }

    /** Switches pages with a short slide; the outgoing page stops taking focus at once. */
    void show(int next, int direction) {
        if (next == index) return;
        FrameLayout out = pageViews.get(index), in = pageViews.get(next);
        for (Widget w : widgets.get(index)) w.setActive(false);
        index = next;
        out.animate().cancel();
        in.animate().cancel();
        in.setVisibility(VISIBLE);
        // Each page slides as one cached layer: fading a group of glass cards without one re-blends
        // them every frame.
        if (host.motion()) {
            out.animate()
                    .translationX(-direction * px(56))
                    .alpha(0)
                    .setDuration(240)
                    .setInterpolator(Motion.EASE)
                    .withLayer()
                    .withEndAction(
                            () -> {
                                if (pageViews.indexOf(out) != index) {
                                    out.setVisibility(INVISIBLE);
                                    out.setTranslationX(0);
                                    out.setAlpha(1);
                                }
                            })
                    .start();
            in.setTranslationX(direction * px(72));
            in.setAlpha(0);
            in.animate()
                    .translationX(0)
                    .alpha(1)
                    .setDuration(460)
                    .setStartDelay(40)
                    .setInterpolator(Motion.EASE)
                    .withLayer()
                    .start();
        } else {
            out.setVisibility(INVISIBLE);
            in.setTranslationX(0);
            in.setAlpha(1);
        }
        // Widgets start their work once the page has landed, so binder calls and decoding stay out
        // of the slide.
        final int shown = index;
        postDelayed(
                () -> {
                    if (index == shown) for (Widget w : widgets.get(shown)) w.setActive(active);
                },
                host.motion() ? 480 : 0);
        paintDots(true);
        host.pageChanged(direction);
    }

    /** Jumps to a page (Back from a later page returns to the first one). */
    void showPage(int page) {
        if (page != index && page >= 0 && page < layout.size()) show(page, page > index ? 1 : -1);
    }

    private void nudge(int direction) {
        if (!host.motion()) return;
        View page = pageViews.get(index);
        page.animate().cancel();
        page.animate()
                .translationX(direction * px(10))
                .setDuration(110)
                .setInterpolator(Motion.EASE)
                .withEndAction(
                        () ->
                                page.animate()
                                        .translationX(0)
                                        .setDuration(380)
                                        .setInterpolator(
                                                new android.view.animation.OvershootInterpolator(
                                                        1.4f))
                                        .start())
                .start();
    }

    private ArrayList<View> focusables() {
        ArrayList<View> list = new ArrayList<>();
        if (index < pageViews.size()) pageViews.get(index).addFocusables(list, FOCUS_FORWARD);
        return list;
    }

    /** The leftmost (or rightmost) control of the page, preferring the row nearest y. */
    View edge(boolean leftmost, float y) {
        View best = null;
        float score = Float.MAX_VALUE;
        for (View v : focusables()) {
            float x = centerX(v), s = (leftmost ? x : -x) + Math.abs(centerY(v) - y) * .6f;
            if (s < score) {
                score = s;
                best = v;
            }
        }
        return best;
    }

    View first() {
        ArrayList<View> list = focusables();
        View best = null;
        for (View v : list)
            if (best == null
                    || centerY(v) < centerY(best) - 2
                    || Math.abs(centerY(v) - centerY(best)) <= 2 && centerX(v) < centerX(best))
                best = v;
        return best;
    }

    /** Up from a favourite: the lowest control nearest above it. */
    View nearest(float x) {
        View best = null;
        float score = Float.MAX_VALUE;
        for (View v : focusables()) {
            float s = Math.abs(centerX(v) - x) - centerY(v) * .35f;
            if (s < score) {
                score = s;
                best = v;
            }
        }
        return best;
    }
}
