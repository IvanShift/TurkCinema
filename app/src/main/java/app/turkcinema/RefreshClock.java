package app.turkcinema;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/** Run only on the visible screen. On return, catch up once even after a long sleep. */
final class RefreshClock {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final RefreshSchedule schedule = new RefreshSchedule(RefreshSchedule.DEFAULT_MINUTES);
    private final TvActivity host;
    private final Runnable tick = this::check;
    private final Runnable refresh;
    private boolean resumed;

    RefreshClock(TvActivity host, Runnable refresh) {
        this.host = host;
        this.refresh = refresh;
        reset();
    }

    void resume() {
        resumed = true;
        schedule.configure(host.library.refreshMinutes(), SystemClock.elapsedRealtime());
        check();
    }

    void pause() {
        resumed = false;
        main.removeCallbacks(tick);
    }

    void reset() {
        schedule.reset(SystemClock.elapsedRealtime());
        if (resumed) check();
    }

    private void check() {
        main.removeCallbacks(tick);
        if (!resumed) return;
        long now = SystemClock.elapsedRealtime();
        if (schedule.remaining(now) == RefreshSchedule.DISABLED) return;
        boolean due = schedule.remaining(now) == 0;
        if (due) schedule.reset(now);
        main.postDelayed(tick, schedule.remaining(now));
        if (due) refresh.run();
    }
}
