package app.turkcinema;

import android.content.ComponentCallbacks2;

/** Controls catalogue artwork and speculative work. Video selection is intentionally independent. */
enum PerformanceMode {
    AUTO, STANDARD, LIGHTWEIGHT;

    boolean lightweight(boolean lowRam, int heapMb, boolean pressure) {
        if (this != AUTO) return this == LIGHTWEIGHT;
        return lowRam || (heapMb > 0 && heapMb <= 128) || pressure;
    }

    // Foreground memory warnings are available on older set-top boxes. UI_HIDDEN is routine.
    static boolean pressure(int level) {
        return level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
                || level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL;
    }
}
