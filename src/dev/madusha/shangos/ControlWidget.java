package dev.madusha.shangos;

import android.content.*;
import android.net.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

/**
 * Control: the TV's connection, picture and sound, accessories and settings as four tiles, in the
 * spirit of Control Center. Each shows its state and opens the matching page of the TV's own
 * Settings.
 */
final class ControlWidget extends Widget {
    static final float PAD = 18, GAP = 12;
    final float tileW = (w - PAD * 2 - GAP) / 2, tileH = (WidgetBoard.ROW_H - PAD * 2 - GAP) / 2;
    final Tile network, picture, accessories, settings;
    final Runnable tick =
            new Runnable() {
                public void run() {
                    if (!active) return;
                    update();
                    postDelayed(this, 15000);
                }
            };

    ControlWidget(Context context, WidgetBoard.Host host) {
        super(context, host, WidgetBoard.width("control"));
        network =
                tile(
                        "wifi",
                        ui.string(R.string.network_wifi),
                        0,
                        0,
                        0,
                        () -> open(Settings.ACTION_WIFI_SETTINGS));
        picture =
                tile(
                        "tv",
                        ui.string(R.string.control_picture_sound),
                        1,
                        1,
                        0,
                        () -> open(Settings.ACTION_SOUND_SETTINGS));
        accessories =
                tile(
                        "remote",
                        ui.string(R.string.control_accessories),
                        2,
                        0,
                        1,
                        () -> open("com.google.android.intent.action.CONNECT_INPUT"));
        settings =
                tile(
                        "gear",
                        ui.string(R.string.control_settings),
                        3,
                        1,
                        1,
                        () -> open(Settings.ACTION_SETTINGS));
        accessories.set(
                ui.string(R.string.control_accessories_state),
                ui.string(R.string.control_accessories_hero),
                false);
        settings.set(
                ui.string(R.string.control_settings_state),
                ui.string(R.string.control_settings_hero),
                false);
        update();
    }

    private Tile tile(String kind, String title, int index, int col, int row, Runnable action) {
        Tile t = new Tile(kind, title, tileW, tileH, index, action);
        addView(t, pos(tileW, tileH, PAD + col * (tileW + GAP), PAD + row * (tileH + GAP)));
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
        removeCallbacks(tick);
        if (value) post(tick);
    }

    @Override
    void refresh() {
        update();
    }

    void update() {
        Context c = getContext();
        try {
            ConnectivityManager cm =
                    (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                network.glyph.kind("ethernet");
                network.name.setText(R.string.network_ethernet);
                network.set(
                        ui.string(R.string.network_connected),
                        ui.string(R.string.control_ethernet_hero),
                        true);
            } else if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                // Signal strength comes from the connection itself (API 29+): no Wi-Fi permission,
                // and no network name (reading
                // the name needs the location permission, which this app does not ask for).
                int rssi = caps.getSignalStrength();
                String signal =
                        rssi == Integer.MIN_VALUE
                                ? ""
                                : rssi >= -55
                                        ? ui.string(R.string.control_signal_excellent)
                                        : rssi >= -67
                                                ? ui.string(R.string.control_signal_good)
                                                : rssi >= -78
                                                        ? ui.string(R.string.control_signal_fair)
                                                        : ui.string(R.string.control_signal_weak);
                boolean online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                network.glyph.kind("wifi");
                network.name.setText(R.string.network_wifi);
                network.set(
                        !online
                                ? ui.string(R.string.control_no_internet)
                                : signal.isEmpty()
                                        ? ui.string(R.string.network_connected)
                                        : ui.string(R.string.control_wifi_status_signal, signal),
                        ui.string(
                                online
                                        ? R.string.control_wifi_hero_online
                                        : R.string.control_wifi_hero_offline,
                                signal.isEmpty()
                                        ? ""
                                        : " "
                                                + ui.string(
                                                        R.string.control_wifi_status_signal,
                                                        signal)),
                        true);
            } else {
                network.glyph.kind("offline");
                network.name.setText(R.string.network_wifi);
                network.set(
                        ui.string(R.string.control_not_connected),
                        ui.string(R.string.control_offline_hero),
                        false);
            }
        } catch (RuntimeException e) {
            network.set(
                    ui.string(R.string.control_network_settings),
                    ui.string(R.string.control_network_settings_hero),
                    false);
        }
        try {
            Display.Mode mode = host.activity().getDisplay().getMode();
            int h = Math.min(mode.getPhysicalHeight(), mode.getPhysicalWidth());
            String res =
                    h >= 2160
                            ? ui.string(R.string.control_res_4k)
                            : h >= 1440
                                    ? ui.string(R.string.control_res_1440p)
                                    : h >= 1080
                                            ? ui.string(R.string.control_res_1080p)
                                            : h >= 720
                                                    ? ui.string(R.string.control_res_720p)
                                                    : ui.string(R.string.control_res_p, h);
            String hz = ui.string(R.string.control_hz, Math.round(mode.getRefreshRate()));
            picture.set(
                    ui.string(R.string.control_picture_state, res, hz),
                    ui.string(R.string.control_picture_hero, res, hz),
                    false);
        } catch (RuntimeException e) {
            picture.set(
                    ui.string(R.string.control_display_audio),
                    ui.string(R.string.control_display_audio_hero),
                    false);
        }
    }
}
