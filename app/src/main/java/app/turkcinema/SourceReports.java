package app.turkcinema;

import android.content.Context;
import android.content.SharedPreferences;
import app.turkcinema.PlayerRecovery.Link;
import app.turkcinema.sources.Sources;

import java.util.Set;

/** A device-local schedule, separate from watch history, backups and the optional error log. */
final class SourceReports {
    static final long OFFLINE_RETRY_MS = 60_000;
    private static final String DISABLED = "manualOnly";
    private final SharedPreferences store;

    SourceReports(Context context) {
        this(context.getSharedPreferences("sourceChecks", Context.MODE_PRIVATE));
    }

    SourceReports(SharedPreferences store) { this.store = store; }

    boolean enabled() { return !store.contains(DISABLED); }

    void toggle() {
        if (enabled()) store.edit().putBoolean(DISABLED, true).apply();
        else store.edit().remove(DISABLED).apply();
    }

    HealthReport latest(String site) { return HealthReport.decode(store.getString(site, null)); }

    /** A device outage says nothing about the site. Keep the previous sample and its due time. */
    boolean save(String site, HealthReport report, Link link) {
        if (link == Link.OFFLINE || report == null) return false;
        store.edit().putString(site, report.encode()).apply();
        return true;
    }

    void forgetRoute() {
        SharedPreferences.Editor edit = store.edit();
        for (String site : Sources.sites().keySet()) edit.remove(site);
        edit.apply();
    }

    static boolean automatic(boolean resumed, boolean focused, boolean home, int refreshMinutes) {
        return resumed && focused && home && refreshMinutes > 0;
    }

    static final class Next {
        final String site;
        final long delay;
        Next(String site, long delay) { this.site = site; this.delay = delay; }
    }

    Next next(Set<String> enabledSites, long now, Link link) {
        if (!enabled() || enabledSites.isEmpty()) return null;
        long delay = Long.MAX_VALUE;
        for (String site : enabledSites) {
            HealthReport report = latest(site);
            if (report == null || report.delay(now) == 0)
                return link == Link.OFFLINE ? new Next(null, OFFLINE_RETRY_MS) : new Next(site, 0);
            delay = Math.min(delay, report.delay(now));
        }
        return new Next(null, delay);
    }
}
