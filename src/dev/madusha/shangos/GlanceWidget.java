package dev.madusha.shangos;

import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.view.View;
import android.widget.TextView;

import java.util.Locale;

/**
 * System glance: how the network is (Wi-Fi with its bars, Ethernet or none), how full the storage
 * is and how much memory is free. Reads the system's own numbers, which need no permission beyond
 * the network state the launcher already has. Refreshes every 30 seconds while Home is shown; the
 * reading (a file system call and two binder calls) runs on the widgets' own thread, never on the
 * main one.
 */
final class GlanceWidget extends Widget {
    private static final long EVERY = 30_000L;
    private static final int PAD = 18;

    /** A bar this full turns to the warning colour. */
    private static final double FULL = .9;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final TextView network, storage, memory;
    private final Bar storageBar, memoryBar;
    private String detail = "";
    private final Runnable tick =
            new Runnable() {
                public void run() {
                    update();
                    handler.postDelayed(this, EVERY);
                }
            };

    /** One reading of the system, made off the main thread. */
    private static final class Reading {
        String network, storage, memory;
        double storageUsed, memoryUsed;
    }

    GlanceWidget(Context context, WidgetBoard.Host host, float width) {
        super(context, host, width);
        cardFocus(0, () -> host.hero("glance", ui.string(R.string.glance_title), detail), null);
        int inner = Math.round(w) - 2 * PAD;
        header(ui.string(R.string.glance_title), PAD, 14, inner);
        addView(label(ui.string(R.string.glance_label_network)), pos(inner, 14, PAD, 42));
        network = text("", Metrics.BODY, textInk(0xFF), "sans-serif-medium");
        addView(network, pos(inner, 20, PAD, 56));
        addView(label(ui.string(R.string.glance_label_storage)), pos(inner, 14, PAD, 88));
        storage = text("", Metrics.CAPTION, textInk(0xD9), "sans-serif");
        addView(storage, pos(inner, 16, PAD, 102));
        storageBar = new Bar(context);
        addView(storageBar, pos(inner, 5, PAD, 122));
        addView(label(ui.string(R.string.glance_label_memory)), pos(inner, 14, PAD, 134));
        memory = text("", Metrics.CAPTION, textInk(0xD9), "sans-serif");
        addView(memory, pos(inner, 16, PAD, 148));
        memoryBar = new Bar(context);
        addView(memoryBar, pos(inner, 5, PAD, 168));
        update();
    }

    private TextView label(String value) {
        TextView t =
                text(value.toUpperCase(Locale.ROOT), Metrics.MICRO, textInk(0x8C), "sans-serif-medium");
        t.setLetterSpacing(.06f);
        return t;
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
    void refresh() {
        update();
    }

    /** Reads off the main thread, then shows the reading. */
    private void update() {
        final Context app = getContext().getApplicationContext();
        WidgetBoard.IO.execute(
                () -> {
                    Reading r = read(app);
                    post(() -> show(r));
                });
    }

    private Reading read(Context context) {
        Reading r = new Reading();
        r.network = networkLine(context);
        StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
        double total = fs.getTotalBytes(), free = fs.getAvailableBytes();
        r.storage =
                Ui.string(
                        context,
                        R.string.glance_free_of,
                        gb(context, free),
                        gb(context, total));
        r.storageUsed = total > 0 ? 1 - free / total : 0;
        ActivityManager am = context.getSystemService(ActivityManager.class);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        if (am != null) am.getMemoryInfo(mi);
        double totalMem = mi.totalMem, freeMem = mi.availMem;
        r.memory =
                Ui.string(
                        context,
                        R.string.glance_free_of,
                        gb(context, freeMem),
                        gb(context, totalMem));
        r.memoryUsed = totalMem > 0 ? 1 - freeMem / totalMem : 0;
        return r;
    }

    private void show(Reading r) {
        if (!isAttachedToWindow()) return;
        network.setText(r.network);
        storage.setText(r.storage);
        memory.setText(r.memory);
        storageBar.set(r.storageUsed);
        memoryBar.set(r.memoryUsed);
        detail = ui.string(R.string.glance_detail, r.network, r.storage, r.memory);
    }

    /** "Wi-Fi, 3 of 4 bars", "Ethernet", or "Offline"; the offline build cannot read it. */
    private static String networkLine(Context context) {
        if (!Flavor.NETWORK) return Ui.string(context, R.string.network_not_available_build);
        try {
            ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
            Network active = cm == null ? null : cm.getActiveNetwork();
            if (active == null) return Ui.string(context, R.string.network_offline);
            NetworkCapabilities caps = cm.getNetworkCapabilities(active);
            if (caps == null) return Ui.string(context, R.string.network_connected);
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                int rssi = caps.getSignalStrength();
                if (rssi == NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED)
                    return Ui.string(context, R.string.network_wifi);
                return Ui.string(context, R.string.glance_wifi_bars, Metrics.bars(rssi));
            }
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
                return Ui.string(context, R.string.network_ethernet);
            return Ui.string(context, R.string.network_connected);
        } catch (RuntimeException e) {
            return Ui.string(context, R.string.network_not_available);
        }
    }

    private static String gb(Context context, double bytes) {
        return Ui.string(
                context,
                R.string.glance_gb,
                String.format(Locale.US, "%.1f", bytes / 1e9));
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
