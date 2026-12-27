package app.turkcinema;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

import java.util.List;
import java.util.concurrent.TimeUnit;

import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;

/** A cancellable periodic scan. JobScheduler owns power and connectivity constraints. */
public final class EpisodeCheckJob extends JobService {
    private static final int JOB = 1801;
    private FavoriteChecks checks;
    private JobParameters running;

    static boolean schedule(Context context, int minutes) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (scheduler == null) return false;
        try {
            JobInfo current = scheduler.getPendingJob(JOB);
            if (!EpisodeAlerts.valid(minutes)) {
                if (current != null) scheduler.cancel(JOB);
                return true;
            }
            long interval = TimeUnit.MINUTES.toMillis(minutes);
            if (current != null && current.getIntervalMillis() == interval) return true;
            JobInfo job = new JobInfo.Builder(JOB, new ComponentName(context, EpisodeCheckJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(interval)
                    .setPersisted(true)
                    .build();
            return scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    @Override public boolean onStartJob(JobParameters params) {
        CinemaApp app = (CinemaApp) getApplication();
        EpisodeAlerts prefs = new EpisodeAlerts(this);
        int interval = prefs.minutes();
        if (interval == 0 || app.updateSchedule.foreground() || !EpisodeNotifications.allowed(this)) return false;
        Library library = new Library(this);
        List<Show> favorites = library.favorites();
        if (favorites.isEmpty()) return false;
        ShowGroups groups = ShowGroups.of(favorites, library.history(), favorites, null);
        checks = new FavoriteChecks(app, library, this::finishIfIdle,
                show -> !app.updateSchedule.foreground() && prefs.minutes() == interval && prefs.include(show),
                show -> {
                    Episode release = library.newEpisode(show);
                    if (prefs.shouldNotify(show, release, groups)
                            && EpisodeNotifications.post(this, show, release, groups)) prefs.sent(show, release);
                });
        // No results can arrive synchronously. Empty queues return false without calling jobFinished.
        checks.resume();
        checks.refresh();
        if (!checks.busy()) {
            checks = null;
            return false;
        }
        running = params;
        return true;
    }

    private void finishIfIdle() {
        if (running == null || checks.busy()) return;
        JobParameters finished = running;
        running = null;
        checks = null;
        jobFinished(finished, false);
    }

    @Override public boolean onStopJob(JobParameters params) {
        if (checks != null) checks.clear();
        checks = null;
        running = null;
        // A periodic job remains scheduled. Avoid an immediate retry on a metered device.
        return false;
    }
}
