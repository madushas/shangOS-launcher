package dev.madusha.shangos;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * "Your photo", the one wallpaper that is not built in: a picture pushed from a computer with
 * {@code shangos.sh wallpaper photo.jpg}. It lives in the app's private storage, so no media
 * permission, no cloud account and no network are involved. {@link PhotoProvider} receives it.
 */
final class PhotoStore {
    private PhotoStore() {}

    /** Larger files are refused. */
    static final long MAX_BYTES = 24L << 20;

    /** Told (on a background thread) when the photo was replaced or removed; may be null. */
    @Nullable static volatile Runnable onChanged;

    static File file(Context context) {
        return new File(context.getFilesDir(), "photo.jpg");
    }

    /** Where a push is written; it only becomes the photo once it has been checked. */
    static File incoming(Context context) {
        return new File(context.getFilesDir(), "photo.part");
    }

    /** When the photo was stored, 0 if there is none: a newer photo replaces a shown one. */
    static long stamp(Context context) {
        return file(context).lastModified();
    }

    /** The photo scaled to about {@code targetWidth} pixels wide, or null when there is none. */
    static Bitmap decode(Context context, int targetWidth) {
        File f = file(context);
        if (!f.isFile() || f.length() > MAX_BYTES) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] data = new byte[(int) f.length()];
            int read = 0;
            while (read < data.length) {
                int n = in.read(data, read, data.length - read);
                if (n < 0) return null;
                read += n;
            }
            return Images.decode(data, targetWidth, Bitmap.Config.ARGB_8888);
        } catch (IOException | RuntimeException e) {
            Dbg.d("photo", "read failed: " + e.getClass().getSimpleName());
            return null;
        }
    }

    /** A small picture for the wallpaper picker and the Settings preview. */
    static Bitmap thumbnail(Context context) {
        return decode(context, 240);
    }

    /**
     * A push has been written to {@link #incoming}: keeps it as the photo and chooses it as the
     * wallpaper if it is a picture of a sensible size, else throws it away and keeps the old one.
     */
    static boolean accept(Context context) {
        return accept(context, AssetGate.snapshot());
    }

    /**
     * Accepts an incoming photo only if the asset epoch captured before the push is still current
     * (no backup restore happened in the meantime); otherwise discards the incoming file so a
     * pre-restore photo can never replace the restored one.
     */
    static boolean accept(Context context, long expectedEpoch) {
        File part = incoming(context);
        if (!AssetGate.enterShared(expectedEpoch)) {
            //noinspection ResultOfMethodCallIgnored
            part.delete();
            return false;
        }
        try {
            try {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(part.getPath(), bounds);
                boolean ok =
                        part.length() > 0
                                && part.length() <= MAX_BYTES
                                && bounds.outWidth > 0
                                && bounds.outHeight > 0
                                && (long) bounds.outWidth * bounds.outHeight <= Images.MAX_PIXELS;
                if (!ok || !part.renameTo(file(context))) {
                    // Not a picture, too big, or could not be kept: the old photo (if any) stays.
                    //noinspection ResultOfMethodCallIgnored
                    part.delete();
                    return false;
                }
            } catch (RuntimeException e) {
                //noinspection ResultOfMethodCallIgnored
                part.delete();
                return false;
            }
            Prefs prefs = Prefs.of(context, Ui.words(context));
            prefs.setHasPhoto(true);
            prefs.setWallpaper(Wallpaper.PHOTO);
        } finally {
            AssetGate.exitShared();
        }
        notifyChanged();
        return true;
    }

    /**
     * Copies a picture the user chose in the system picker into {@link #incoming} and runs it
     * through {@link #accept}. Reads and writes files: call it off the main thread. A picture
     * larger than {@link #MAX_BYTES} is refused, and the old photo kept, like any other bad one.
     */
    @WorkerThread
    static boolean importFrom(@NonNull Context context, @NonNull Uri uri) {
        final long expectedEpoch = AssetGate.snapshot();
        if (expectedEpoch < 0) return false;
        File dest = incoming(context);
        boolean tooBig = false;
        try (InputStream in = context.getContentResolver().openInputStream(uri);
                FileOutputStream out = new FileOutputStream(dest)) {
            if (in == null) return false;
            byte[] buffer = new byte[8192];
            long total = 0;
            int n;
            while ((n = in.read(buffer)) > 0) {
                total += n;
                if (total > MAX_BYTES) {
                    tooBig = true;
                    break;
                }
                out.write(buffer, 0, n);
            }
        } catch (IOException | RuntimeException e) {
            Dbg.d("photo", "import failed: " + e.getClass().getSimpleName());
            //noinspection ResultOfMethodCallIgnored
            dest.delete();
            return false;
        }
        if (tooBig) {
            //noinspection ResultOfMethodCallIgnored
            dest.delete();
            return false;
        }
        return accept(context, expectedEpoch);
    }

    /** Deletes the photo; if it was the wallpaper, the default look comes back. */
    static void remove(Context context) {
        final long expectedEpoch = AssetGate.snapshot();
        if (!AssetGate.enterShared(expectedEpoch)) return;
        try {
            //noinspection ResultOfMethodCallIgnored
            file(context).delete();
            Prefs prefs = Prefs.of(context, Ui.words(context));
            prefs.setHasPhoto(false);
            if (prefs.wallpaper() == Wallpaper.PHOTO) prefs.setWallpaper(Prefs.DEFAULT_WALLPAPER);
        } finally {
            AssetGate.exitShared();
        }
        notifyChanged();
    }

    private static void notifyChanged() {
        Runnable r = onChanged;
        if (r != null) r.run();
    }
}
