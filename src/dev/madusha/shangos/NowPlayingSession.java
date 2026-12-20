package dev.madusha.shangos;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;

/**
 * The TV's active media session (Spotify, YouTube Music, SoundCloud…), created once by the
 * launcher and shared by the Now Playing widget, the Content first Home and the top-bar Now
 * Playing chip. Multiple observers register with {@link #addListener}/{@link #removeListener} and
 * receive changes on the main thread. Android hands sessions only to a notification listener:
 * shangOS's empty {@link MediaListener} is that hook and the user allows it once.
 */
final class NowPlayingSession {
    /** Called on the main thread whenever the session, its metadata or playback state changes. */
    interface Listener {
        void onNowPlayingChanged();
    }

    private final Context app;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final MediaSessionManager sessions;
    private final ComponentName listener;
    private final ArrayList<Listener> listeners = new ArrayList<>();
    private MediaController controller;
    private boolean active, access = true;

    private final MediaSessionManager.OnActiveSessionsChangedListener changed = list -> pick(list);

    private final MediaController.Callback controllerCallback =
            new MediaController.Callback() {
                @Override
                public void onPlaybackStateChanged(PlaybackState state) {
                    notifyChanged();
                }

                @Override
                public void onMetadataChanged(MediaMetadata metadata) {
                    notifyChanged();
                }

                @Override
                public void onSessionDestroyed() {
                    if (controller != null) controller.unregisterCallback(this);
                    controller = null;
                    repick();
                }
            };

    NowPlayingSession(Context context) {
        app = context.getApplicationContext();
        sessions =
                (MediaSessionManager)
                        app.getSystemService(Context.MEDIA_SESSION_SERVICE);
        listener = new ComponentName(app, MediaListener.class);
    }

    /** Adds an observer; adding or removing during a callback is safe. */
    void addListener(Listener value) {
        if (value == null) return;
        synchronized (listeners) {
            if (!listeners.contains(value)) listeners.add(value);
        }
    }

    void removeListener(Listener value) {
        if (value == null) return;
        synchronized (listeners) {
            listeners.remove(value);
        }
    }

    void start() {
        if (active) return;
        active = true;
        try {
            sessions.addOnActiveSessionsChangedListener(changed, listener, handler);
            access = true;
            pick(sessions.getActiveSessions(listener));
        } catch (SecurityException e) {
            access = false;
            use(null);
        }
    }

    void stop() {
        if (!active) return;
        active = false;
        try {
            sessions.removeOnActiveSessionsChangedListener(changed);
        } catch (RuntimeException ignored) {
        }
        use(null);
    }

    /** Re-reads the sessions (Home came back to the front or a permission changed). */
    void refresh() {
        if (active) repick();
    }

    boolean active() {
        return active;
    }

    /** False when notification access was refused: there is nothing to show until it is allowed. */
    boolean access() {
        return access;
    }

    boolean has() {
        return controller != null && !title().isEmpty();
    }

    String title() {
        if (controller == null) return "";
        MediaMetadata m = controller.getMetadata();
        if (m == null) return "";
        CharSequence t = m.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
        if (t == null) t = m.getText(MediaMetadata.METADATA_KEY_TITLE);
        return t == null ? "" : t.toString();
    }

    String artist() {
        if (controller == null) return "";
        MediaMetadata m = controller.getMetadata();
        if (m == null) return "";
        CharSequence a = m.getText(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
        if (a == null) a = m.getText(MediaMetadata.METADATA_KEY_ARTIST);
        if (a == null) a = m.getText(MediaMetadata.METADATA_KEY_ALBUM);
        return a == null ? "" : a.toString();
    }

    String appPackage() {
        return controller == null ? null : controller.getPackageName();
    }

    boolean playing() {
        PlaybackState s = state();
        return s != null
                && (s.getState() == PlaybackState.STATE_PLAYING
                        || s.getState() == PlaybackState.STATE_BUFFERING);
    }

    boolean canPrevious() {
        PlaybackState s = state();
        return s != null && (s.getActions() & PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0;
    }

    boolean canNext() {
        PlaybackState s = state();
        return s != null && (s.getActions() & PlaybackState.ACTION_SKIP_TO_NEXT) != 0;
    }

    long duration() {
        if (controller == null) return 0;
        MediaMetadata m = controller.getMetadata();
        return m == null ? 0 : m.getLong(MediaMetadata.METADATA_KEY_DURATION);
    }

    long position() {
        if (controller == null) return 0;
        PlaybackState s = state();
        if (s == null) return 0;
        return Playback.position(
                s.getState() == PlaybackState.STATE_PLAYING,
                s.getPosition(),
                s.getLastPositionUpdateTime(),
                s.getPlaybackSpeed(),
                android.os.SystemClock.elapsedRealtime(),
                duration());
    }

    float progress() {
        return Playback.progress(position(), duration());
    }

    String positionText() {
        return Playback.paired(position(), duration());
    }

    Bitmap artBitmap() {
        if (controller == null) return null;
        MediaMetadata m = controller.getMetadata();
        if (m == null) return null;
        Bitmap b = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (b == null) b = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (b == null) b = m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        return b;
    }

    String artUri() {
        if (controller == null) return null;
        MediaMetadata m = controller.getMetadata();
        if (m == null) return null;
        for (String key : new String[] {
            MediaMetadata.METADATA_KEY_ART_URI,
            MediaMetadata.METADATA_KEY_ALBUM_ART_URI,
            MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI
        }) {
            String link = m.getString(key);
            if (link != null && !link.isEmpty()) return link;
        }
        return null;
    }

    String artKey() {
        if (controller == null) return "";
        Bitmap b = artBitmap();
        if (b != null)
            return "b:" + b.getGenerationId() + ":" + b.getWidth() + ":" + title();
        String uri = artUri();
        return uri != null ? "u:" + uri : "none:" + appPackage();
    }

    /** A key for the whole visible state, including the playing flag and artwork identity. */
    String key() {
        return appPackage()
                + "\u0000"
                + title()
                + "\u0000"
                + artist()
                + "\u0000"
                + playing()
                + "\u0000"
                + canPrevious()
                + "\u0000"
                + canNext()
                + "\u0000"
                + artKey();
    }

    void togglePlayPause() {
        if (controller == null) return;
        if (playing()) controller.getTransportControls().pause();
        else controller.getTransportControls().play();
    }

    void previous() {
        if (controller != null) controller.getTransportControls().skipToPrevious();
    }

    void next() {
        if (controller != null) controller.getTransportControls().skipToNext();
    }

    private PlaybackState state() {
        return controller == null ? null : controller.getPlaybackState();
    }

    private void repick() {
        try {
            pick(sessions.getActiveSessions(listener));
        } catch (SecurityException e) {
            access = false;
            use(null);
        }
    }

    /** One that is playing, else the first session with a title. */
    private void pick(List<MediaController> list) {
        MediaController best = null;
        if (list != null) {
            for (MediaController c : list) {
                if (c.getPackageName().equals(app.getPackageName())) continue;
                PlaybackState s = c.getPlaybackState();
                if (s != null && s.getState() == PlaybackState.STATE_PLAYING) {
                    best = c;
                    break;
                }
            }
            if (best == null)
                for (MediaController c : list) {
                    if (c.getPackageName().equals(app.getPackageName())) continue;
                    MediaMetadata m = c.getMetadata();
                    if (m == null) continue;
                    CharSequence t = m.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
                    if (t == null) t = m.getText(MediaMetadata.METADATA_KEY_TITLE);
                    if (t != null && t.length() > 0) {
                        best = c;
                        break;
                    }
                }
        }
        use(best);
    }

    private void use(MediaController c) {
        if (controller != null
                && c != null
                && controller.getSessionToken().equals(c.getSessionToken())) {
            notifyChanged();
            return;
        }
        if (controller != null) controller.unregisterCallback(controllerCallback);
        controller = c;
        if (c != null) c.registerCallback(controllerCallback, handler);
        notifyChanged();
    }

    private void notifyChanged() {
        Listener[] snapshot;
        synchronized (listeners) {
            if (listeners.isEmpty()) return;
            snapshot = listeners.toArray(new Listener[0]);
        }
        for (Listener listener : snapshot) {
            synchronized (listeners) {
                if (!listeners.contains(listener)) continue;
            }
            listener.onNowPlayingChanged();
        }
    }
}
