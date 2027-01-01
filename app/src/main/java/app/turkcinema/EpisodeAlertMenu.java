package app.turkcinema;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import app.turkcinema.Models.Show;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/** The permission prompt is reachable only after an explicit choice to check in the background. */
final class EpisodeAlertMenu {
    private static final int REQUEST = 18000;

    private EpisodeAlertMenu() {}

    static void add(TvActivity host, TvUi.Menu menu, IntFunction<String> intervalLabel) {
        EpisodeAlerts prefs = new EpisodeAlerts(host);
        int minutes = prefs.minutes();
        int status = minutes == 0 ? R.string.off_label : R.string.alert_blocked;
        String label = minutes > 0 && visible(host)
                ? intervalLabel.apply(minutes) : host.getString(status);
        menu.add(host.getString(R.string.alert_settings), label, ignored -> {
            List<String> labels = new ArrayList<>();
            for (int value : EpisodeAlerts.OPTIONS) labels.add(value == 0
                    ? host.getString(R.string.alert_off) : intervalLabel.apply(value));
            host.ui.choose(host.getString(R.string.alert_prompt), labels,
                    EpisodeAlerts.OPTIONS.indexOf(minutes),
                    selected -> choose(host, EpisodeAlerts.OPTIONS.get(selected)));
        });
        List<List<Show>> silent = minutes > 0 ? prefs.silent(host.library.favorites()) : List.of();
        if (!silent.isEmpty())
            menu.add(host.getString(R.string.alert_muted), Integer.toString(silent.size()), ignored -> {
                TvUi.Menu shows = host.ui.new Menu();
                for (List<Show> sites : silent)
                    shows.add(sites.get(0).title, sites.size() == 1 ? ShowText.source(sites.get(0))
                            : host.getString(R.string.variant_count, sites.size()), index -> mute(host, sites, false));
                shows.show(host.getString(R.string.alert_muted_prompt), 0);
            });
    }

    private static void choose(TvActivity host, int minutes) {
        if (minutes > 0 && Build.VERSION.SDK_INT >= 33 && EpisodeNotifications.needsPermission(host)) {
            // Encode the choice in the request so a recreated activity does not lose it.
            host.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST + minutes);
        } else apply(host, minutes);
    }

    /** Mention the feature once, when the viewer first saves a show. A second OK press must not enable it. */
    static void offer(TvActivity host) {
        EpisodeAlerts prefs = new EpisodeAlerts(host);
        if (!prefs.undecided() || !visible(host) && !EpisodeNotifications.needsPermission(host)) return;
        prefs.offered();
        AlertDialog dialog = new AlertDialog.Builder(host).setTitle(R.string.alert_settings)
                .setMessage(PlayNext.supported(host) ? R.string.alert_offer_tv : R.string.alert_offer)
                .setNegativeButton(R.string.alert_later, null)
                .setPositiveButton(R.string.alert_enable, (d, which) -> choose(host, RefreshSchedule.DEFAULT_MINUTES))
                .show();
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }

    /** A TV can still show new episodes on its home screen after a denied notification permission. */
    private static boolean visible(TvActivity host) {
        return EpisodeNotifications.allowed(host) || PlayNext.supported(host);
    }

    static void permissionResult(TvActivity host, int request) {
        int minutes = request - REQUEST;
        if (EpisodeAlerts.valid(minutes) && !host.isFinishing() && !host.isDestroyed()) apply(host, minutes);
    }

    private static void apply(TvActivity host, int minutes) {
        EpisodeAlerts prefs = new EpisodeAlerts(host);
        if (minutes > 0 && !visible(host)) {
            new AlertDialog.Builder(host).setTitle(R.string.alert_blocked).setMessage(R.string.alert_denied)
                    .setNegativeButton(R.string.input_cancel, null)
                    .setPositiveButton(R.string.settings, (dialog, which) -> {
                        try {
                            host.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, host.getPackageName()));
                        } catch (RuntimeException unavailable) {
                            Toast.makeText(host, R.string.alert_blocked, Toast.LENGTH_SHORT).show();
                        }
                    }).show();
            return;
        }
        if (minutes == 0) {
            prefs.interval(0);
            EpisodeCheckJob.schedule(host, 0);
            for (Show show : host.library.favorites()) EpisodeNotifications.dismiss(host, show);
        } else if (EpisodeCheckJob.schedule(host, minutes)) {
            prefs.interval(minutes);
        } else {
            Toast.makeText(host, R.string.alert_unavailable, Toast.LENGTH_LONG).show();
            return;
        }
        int message = minutes == 0 ? R.string.alert_off
                : PlayNext.supported(host) ? R.string.alert_enabled_tv : R.string.alert_enabled;
        Toast.makeText(host, message, Toast.LENGTH_LONG).show();
    }

    static void favorite(TvActivity host, TvUi.Menu menu, List<Show> saved) {
        EpisodeAlerts prefs = new EpisodeAlerts(host);
        if (prefs.minutes() == 0 || saved.isEmpty()) return;
        boolean mute = !prefs.allMuted(saved);
        String label = host.getString(mute ? R.string.alert_mute : R.string.alert_unmute);
        if (saved.size() > 1) label += " (" + saved.size() + ")";
        menu.add(label, ignored -> mute(host, saved, mute));
    }

    private static void mute(TvActivity host, List<Show> saved, boolean mute) {
        new EpisodeAlerts(host).mute(saved, mute);
        if (mute) for (Show item : saved) EpisodeNotifications.dismiss(host, item);
        Toast.makeText(host, host.getString(R.string.pref_value, host.getString(R.string.alert_channel),
                host.getString(mute ? R.string.off_label : R.string.on_label)), Toast.LENGTH_SHORT).show();
    }
}
