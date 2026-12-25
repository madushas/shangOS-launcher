package dev.madusha.shangos;

import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.content.*;
import android.graphics.*;
import android.net.*;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;

import java.util.Locale;

/**
 * Control, the one place for how the TV is doing: Wi-Fi (or Ethernet) on the left, storage and
 * memory on the right, and OK opens the TV's own network settings. Storage and memory are read
 * on the widgets' thread every 15 seconds while Home is shown.
 */
final class ControlWidget extends Widget {
    final float PAD = Metrics.pad();
    private static final long EVERY = 15_000L;
    private static final double FULL = .9;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final boolean wide;
    private final TextView networkName, networkState, networkLine;
    private final Glyph networkGlyph;
    private final TextView storageLabel, storageValue, memoryLabel, memoryValue;
    private final Bar storageBar, memoryBar;
    private String detail = "";
    private final Runnable tick =
            new Runnable() {
                public void run() {
                    if (!active) return;
                    update();
                    handler.postDelayed(this, EVERY);
                }
            };

    /** One reading of the system, made off the main thread. */
    private static final class Reading {
        int network = -1; // 0 offline, 1 wifi, 2 ethernet, 3 error
        int rssi = Integer.MIN_VALUE;
        boolean validated;
        long storageFree, storageTotal, memoryFree, memoryTotal;
    }

    ControlWidget(Context context, WidgetBoard.Host host, float width, float height) {
        super(context, host, width, height);
        wide = w >= 320;
        cardFocus(
                0,
                () -> host.hero("control", ui.string(R.string.widget_title_control), detail),
                () -> open(Settings.ACTION_WIFI_SETTINGS));
        float tb = textBox(Metrics.CAPTION);
        header(ui.string(R.string.widget_title_control), PAD, 12, w - 2 * PAD - 34);
        networkGlyph = new Glyph(context).kind("wifi").color(textInk(0xE6));
        float bodyH = textBox(Metrics.BODY);
        if (wide) {
            addView(networkGlyph, pos(26, 26, w - PAD - 26, 12));
            float blockX = PAD, blockY = 34, blockW = 178, blockH = h - blockY - PAD;
            View block = new View(context);
            block.setBackground(
                    round(
                            light() ? Theme.black(0x14) : Theme.white(0x1A),
                            Metrics.CONTROL));
            addView(block, pos(blockW, blockH, blockX, blockY));
            View disc = new View(context);
            disc.setBackground(oval(light() ? Theme.black(0x14) : Theme.white(0x24)));
            addView(disc, pos(34, 34, blockX + 12, blockY + (blockH - 34) / 2));
            Glyph g = new Glyph(context).kind("wifi").color(textInk(0xE6));
            addView(g, pos(19, 19, blockX + 12 + 7.5f, blockY + (blockH - 19) / 2));
            networkName = text("", Metrics.BODY, textInk(0xF2), "sans-serif-medium");
            networkName.setSingleLine(true);
            networkName.setEllipsize(android.text.TextUtils.TruncateAt.END);
            addView(networkName, pos(blockW - 60, bodyH, blockX + 54, blockY + 30));
            networkState = text("", Metrics.CAPTION, textInk(0x99), "sans-serif");
            networkState.setSingleLine(true);
            networkState.setEllipsize(android.text.TextUtils.TruncateAt.END);
            addView(networkState, pos(blockW - 60, tb, blockX + 54, blockY + 30 + bodyH + 2));
            networkLine = null;

            float rx = blockX + blockW + 10, rw = w - PAD - rx;
            storageLabel = glanceLabel(ui.string(R.string.glance_label_storage));
            addView(storageLabel, pos(74, tb, rx, 44));
            storageValue = glanceValue();
            addView(storageValue, pos(rw - 76, tb, rx + 76, 44));
            storageBar = new Bar(context);
            addView(storageBar, pos(rw, 4, rx, 44 + tb + 4));
            memoryLabel = glanceLabel(ui.string(R.string.glance_label_memory));
            float my = 44 + tb + 4 + 4 + 16;
            addView(memoryLabel, pos(74, tb, rx, my));
            memoryValue = glanceValue();
            addView(memoryValue, pos(rw - 76, tb, rx + 76, my));
            memoryBar = new Bar(context);
            addView(memoryBar, pos(rw, 4, rx, my + tb + 4));
        } else {
            addView(networkGlyph, pos(24, 24, w - PAD - 24, 12));
            networkName = null;
            networkState = null;
            networkLine = text("", Metrics.BODY, textInk(0xF2), "sans-serif-medium");
            networkLine.setSingleLine(true);
            networkLine.setEllipsize(android.text.TextUtils.TruncateAt.END);
            float ny = 12 + tb + 6;
            addView(networkLine, pos(w - 2 * PAD, bodyH, PAD, ny));
            float y = ny + bodyH + 4, labelW = 68;
            storageLabel = glanceLabel(ui.string(R.string.glance_label_storage));
            addView(storageLabel, pos(labelW, tb, PAD, y));
            storageValue = glanceValue();
            addView(storageValue, pos(w - 2 * PAD - labelW - 4, tb, PAD + labelW + 4, y));
            storageBar = new Bar(context);
            addView(storageBar, pos(w - 2 * PAD, 4, PAD, y + tb + 3));
            y += tb + 13;
            memoryLabel = glanceLabel(ui.string(R.string.glance_label_memory));
            addView(memoryLabel, pos(labelW, tb, PAD, y));
            memoryValue = glanceValue();
            addView(memoryValue, pos(w - 2 * PAD - labelW - 4, tb, PAD + labelW + 4, y));
            memoryBar = new Bar(context);
            addView(memoryBar, pos(w - 2 * PAD, 4, PAD, y + tb + 3));
        }
        update();
    }

    private TextView glanceLabel(String value) {
        TextView t = text(value, Metrics.CAPTION, textInk(0x8C), "sans-serif-medium");
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    private TextView glanceValue() {
        TextView t = text("", Metrics.CAPTION, textInk(0xD9), "sans-serif");
        t.setGravity(android.view.Gravity.END);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    private void open(String action) {
        try {
            host.start(new Intent(action));
        } catch (RuntimeException e) {
            host.start(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    @Override
    void setActive(boolean value) {
        if (value == active) return; // a second call must not stop the timer
        super.setActive(value);
        handler.removeCallbacks(tick);
        if (value) {
            update();
            handler.postDelayed(tick, EVERY);
        }
    }

    @Override
    void clear() {
        handler.removeCallbacks(tick);
    }

    @Override
    void refresh() {
        update();
    }

    /** Reads the network and memory/storage off the main thread, then shows the reading. */
    private void update() {
        final Context app = getContext().getApplicationContext();
        WidgetBoard.IO.execute(
                () -> {
                    Reading r = read(app);
                    post(() -> apply(r));
                });
    }

    private Reading read(Context c) {
        Reading r = new Reading();
        try {
            ConnectivityManager cm =
                    (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkCapabilities caps =
                    cm == null ? null : cm.getNetworkCapabilities(cm.getActiveNetwork());
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                r.network = 2;
                r.validated = true;
            } else if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                r.network = 1;
                r.validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                r.rssi = caps.getSignalStrength();
            } else r.network = 0;
        } catch (RuntimeException e) {
            r.network = 3;
        }
        try {
            StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
            r.storageTotal = fs.getTotalBytes();
            r.storageFree = fs.getAvailableBytes();
        } catch (RuntimeException ignored) {
        }
        try {
            ActivityManager am = c.getSystemService(ActivityManager.class);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                r.memoryTotal = mi.totalMem;
                r.memoryFree = mi.availMem;
            }
        } catch (RuntimeException ignored) {
        }
        return r;
    }

    private void apply(Reading r) {
        if (!isAttachedToWindow()) return;
        String name, state, glyph, hero;
        switch (r.network) {
            case 2:
                glyph = "ethernet";
                name = ui.string(R.string.network_ethernet);
                state = ui.string(R.string.network_connected);
                hero = ui.string(R.string.control_ethernet_hero);
                break;
            case 1:
                {
                    String signal =
                            r.rssi == Integer.MIN_VALUE
                                    ? ""
                                    : r.rssi >= -55
                                            ? ui.string(R.string.control_signal_excellent)
                                            : r.rssi >= -67
                                                    ? ui.string(R.string.control_signal_good)
                                                    : r.rssi >= -78
                                                            ? ui.string(R.string.control_signal_fair)
                                                            : ui.string(R.string.control_signal_weak);
                    glyph = "wifi";
                    name = ui.string(R.string.network_wifi);
                    state =
                            !r.validated
                                    ? ui.string(R.string.control_no_internet)
                                    : signal.isEmpty()
                                            ? ui.string(R.string.network_connected)
                                            : ui.string(R.string.control_wifi_status_signal, signal);
                    hero =
                            ui.string(
                                    r.validated
                                            ? R.string.control_wifi_hero_online
                                            : R.string.control_wifi_hero_offline,
                                    signal.isEmpty() ? "" : " " + state);
                    break;
                }
            case 3:
                glyph = "gear";
                name = ui.string(R.string.control_network_settings);
                state = ui.string(R.string.control_network_settings_hero);
                hero = state;
                break;
            default:
                glyph = "offline";
                name = ui.string(R.string.network_wifi);
                state = ui.string(R.string.control_not_connected);
                hero = ui.string(R.string.control_offline_hero);
                break;
        }
        networkGlyph.kind(glyph);
        if (wide) {
            networkName.setText(name);
            networkState.setText(state);
        } else {
            networkLine.setText(name + " · " + state);
        }
        String free = gb(r.storageFree), total = gb(r.storageTotal);
        storageValue.setText(ui.string(R.string.glance_free, free));
        double su = r.storageTotal > 0 ? 1 - (double) r.storageFree / r.storageTotal : 0;
        storageBar.set(su);
        String sFull = ui.string(R.string.glance_free_of, free, total);
        free = gb(r.memoryFree);
        total = gb(r.memoryTotal);
        memoryValue.setText(ui.string(R.string.glance_free, free));
        double mu = r.memoryTotal > 0 ? 1 - (double) r.memoryFree / r.memoryTotal : 0;
        memoryBar.set(mu);
        String mFull = ui.string(R.string.glance_free_of, free, total);
        detail = ui.string(R.string.glance_detail, name + " " + state, sFull, mFull);
        setContentDescription(detail);
        A11y.decorateChildren(this);
    }

    private String gb(long bytes) {
        return ui.string(
                R.string.glance_gb, String.format(Locale.US, "%.1f", bytes / 1e9));
    }

    /**
     * A thin rounded bar filled to a fraction (how much is used). It glides to a new value, and
     * turns to the warning colour when nearly full.
     */
    private final class Bar extends View {
        private final Paint back = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float used = -1;
        private ValueAnimator glide;

        Bar(Context context) {
            super(context);
            back.setColor(ink(0x26));
            fill.setColor(ink(0xD9));
        }

        void set(double fraction) {
            float target = (float) Math.max(0, Math.min(1, fraction));
            fill.setColor(target >= FULL ? Theme.WARNING : ink(0xD9));
            if (glide != null) glide.cancel();
            if (used < 0 || !motion() || Math.abs(target - used) < .005f) {
                used = target;
                invalidate();
                return;
            }
            final float from = used;
            glide = ValueAnimator.ofFloat(from, target);
            glide.setDuration(420);
            glide.setInterpolator(Motion.EASE);
            glide.addUpdateListener(
                    a -> {
                        used = (float) a.getAnimatedValue();
                        invalidate();
                    });
            glide.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (glide != null) glide.cancel();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas c) {
            float h = getHeight(), w = getWidth(), r = h / 2;
            c.drawRoundRect(0, 0, w, h, r, r, back);
            if (used > 0) c.drawRoundRect(0, 0, Math.max(h, w * used), h, r, r, fill);
        }
    }
}
