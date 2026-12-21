package dev.madusha.shangos;

import android.app.ActivityManager;
import android.content.Context;

/** Android-facing hardware labels ("1.4 GB memory, 32-bit, 4 cores") for Settings and setup. */
final class HardwareInfo {
    private HardwareInfo() {}

    private static final long GB = 1L << 30;

    private static long totalRam(Context context) {
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        ((ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(info);
        return info.totalMem;
    }

    /**
     * "1.4 GB memory, 32-bit, 4 cores": what the choice was based on, shown in Settings and the
     * setup guide.
     */
    static String describe(Context context) {
        return Ui.string(
                context,
                R.string.hardware_describe,
                totalRam(context) / (double) GB,
                Ui.string(
                        context,
                        android.os.Process.is64Bit()
                                ? R.string.hardware_arch_64
                                : R.string.hardware_arch_32),
                Runtime.getRuntime().availableProcessors());
    }
}
