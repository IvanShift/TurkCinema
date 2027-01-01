package app.turkcinema;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;

import app.turkcinema.updates.ApkInstaller;
import app.turkcinema.updates.Release;
import app.turkcinema.updates.ReleaseClient;

import java.io.File;
import java.io.IOException;

/** Owns the TV update flow. Only a foreground user action can start an APK download. */
final class UpdateController {
    private static final String PERMISSION_PENDING = "updatePermissionPending";
    private final MainActivity host;
    private final UpdateSchedule schedule;
    private final SharedPreferences reminder;
    private ReleaseClient request;
    private AlertDialog dialog;
    private Release pendingOffer, awaitingPermission;
    private boolean resumed, recheckPermission, automaticCheck;
    private final Runnable listsUpdated = this::followMoves;

    UpdateController(MainActivity host, Bundle state) {
        this.host = host;
        reminder = host.getSharedPreferences("updateReminder", Context.MODE_PRIVATE);
        schedule = host.app.updateSchedule;
        recheckPermission = state != null && state.getBoolean(PERMISSION_PENDING);
    }

    void save(Bundle state) {
        state.putBoolean(PERMISSION_PENDING, awaitingPermission != null || recheckPermission);
    }

    void resume() {
        resumed = true;
        // The answer may have arrived while another screen, or an earlier Home, was open.
        host.app.listsUpdated = listsUpdated;
        followMoves();
        boolean opening = schedule.takeOpening(!BuildConfig.DEBUG && host.library.automaticChecks());
        if (recheckPermission || awaitingPermission != null) {
            Release release = awaitingPermission;
            awaitingPermission = null;
            recheckPermission = false;
            if (!ApkInstaller.permitted(host)) message(R.string.update_denied);
            // If Android reclaimed the activity in Settings, fetch fresh metadata and ask again.
            else if (release == null) checkNow();
            else download(release);
        } else if (opening && request == null) {
            pendingOffer = null;
            check(false);
        } else if (host.hasWindowFocus()) {
            homeFocused();
        }
    }

    void pause() {
        resumed = false;
        if (host.app.listsUpdated == listsUpdated) host.app.listsUpdated = null;
        // A cached show can open before the launch check completes. Keep only
        // this silent request alive and defer any offer until Home is visible.
        if (!checkingSilently()) cancel();
        dismiss();
    }

    void destroy() {
        if (checkingSilently() || pendingOffer != null) schedule.retryInterrupted();
        cancel();
        dismiss();
    }

    private boolean checkingSilently() { return request != null && automaticCheck; }

    /** Disabling launch checks also withdraws an offer waiting behind the settings dialog. */
    void toggleAutomaticChecks() {
        host.library.toggleChecks();
        if (!host.library.automaticChecks()) {
            pendingOffer = null;
            if (checkingSilently()) cancel();
        }
    }

    void onRouteChanged() {
        pendingOffer = null;
        cancel();
    }

    void homeFocused() {
        if (!resumed || !host.onHomeScreen() || busy() || awaitingPermission != null) return;
        if (pendingOffer != null) {
            Release next = pendingOffer;
            pendingOffer = null;
            offer(next);
        }
    }

    private boolean busy() {
        return request != null || (dialog != null && dialog.isShowing());
    }

    void checkNow() {
        pendingOffer = null;
        // A quick press after startup can join the existing metadata request.
        if (request != null) {
            if (checkingSilently()) {
                automaticCheck = false;
                showProgress(host.getString(R.string.update_checking));
            }
            return;
        }
        check(true);
    }

    /** A moved site needs a new catalogue. */
    private void followMoves() {
        if (host.app.followMoves()) host.reloadSources(true);
    }

    private void check(boolean manual) {
        host.app.refreshLists();
        ReleaseClient client = begin(manual ? host.getString(R.string.update_checking) : null);
        host.app.io.execute(() -> {
            try {
                Release release = client.latest(BuildConfig.VERSION_NAME);
                finish(client, () -> {
                    if (release != null && !UpdateSchedule.offer(release.version, !automaticCheck,
                            reminder.getString("version", ""), reminder.getLong("time", 0),
                            System.currentTimeMillis())) return;
                    if (automaticCheck) {
                        pendingOffer = release;
                        if (host.hasWindowFocus()) homeFocused();
                    } else if (release == null) message(R.string.update_current);
                    else offer(release);
                });
            } catch (IOException | RuntimeException error) {
                finish(client, () -> { if (!automaticCheck) message(R.string.update_check_failed); });
            }
        });
    }

    private void offer(Release release) {
        dialog = ReleaseDialog.offer(host, release, () -> prepare(release), () ->
                reminder.edit().putString("version", release.version)
                        .putLong("time", System.currentTimeMillis()).apply());
    }

    void showInstalledNotes() {
        if (!checkingSilently()) cancel();
        dialog = ReleaseDialog.installed(host);
    }

    private void prepare(Release release) {
        if (ApkInstaller.permitted(host)) {
            download(release);
            return;
        }
        dialog = new AlertDialog.Builder(host).setTitle(R.string.update_permission)
                .setMessage(R.string.update_permission_help)
                .setNegativeButton(R.string.input_cancel, null)
                .setPositiveButton(R.string.settings, (d, which) -> {
                    awaitingPermission = release;
                    try {
                        ApkInstaller.requestPermission(host);
                        schedule.expectExternalReturn();
                    } catch (RuntimeException unsupported) {
                        awaitingPermission = null;
                        message(R.string.update_unsupported);
                    }
                }).show();
    }

    private void download(Release release) {
        ReleaseClient client = begin(host.getString(R.string.update_progress, 0));
        host.app.io.execute(() -> {
            try {
                File directory = ApkInstaller.directory(host);
                if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Update cache unavailable");
                File file = new File(directory, "TurkCinema.apk");
                client.download(release, file, percent -> host.runOnUiThread(() -> {
                    if (request == client) dialog.setMessage(host.getString(R.string.update_progress, percent));
                }));
                ApkInstaller.Verification result = ApkInstaller.verify(host, file, release.version);
                finish(client, () -> handleVerification(result, file));
            } catch (IOException | RuntimeException error) {
                finish(client, () -> message(R.string.update_download_failed));
            }
        });
    }

    private void handleVerification(ApkInstaller.Verification result, File file) {
        switch (result) {
            case UNREADABLE -> message(R.string.update_unreadable);
            case DEBUG_BUILD -> message(R.string.update_debug_build);
            case WRONG_PACKAGE -> message(R.string.update_wrong_package);
            case WRONG_VERSION -> message(R.string.update_wrong_version);
            case WRONG_SIGNATURE -> message(R.string.update_wrong_signature);
            case VERIFIED -> {
                try {
                    ApkInstaller.install(host, file);
                    schedule.expectExternalReturn();
                } catch (RuntimeException unavailable) {
                    message(R.string.update_unsupported);
                }
            }
        }
    }

    private ReleaseClient begin(String progress) {
        request = host.app.newReleaseClient();
        automaticCheck = progress == null;
        if (progress != null) showProgress(progress);
        return request;
    }

    private void showProgress(String progress) {
        dialog = new AlertDialog.Builder(host).setTitle(R.string.update_title).setMessage(progress)
                .setNegativeButton(R.string.input_cancel, (d, which) -> cancel())
                .setOnCancelListener(d -> cancel()).show();
    }

    // Ignore callbacks from a cancelled request even if the user has already started a new one.
    private void finish(ReleaseClient client, Runnable result) {
        host.runOnUiThread(() -> {
            if (request != client || host.isFinishing() || host.isDestroyed()) return;
            request = null;
            if (!automaticCheck) dismiss();
            result.run();
        });
    }

    private void cancel() {
        if (request != null) request.cancel();
        request = null;
    }

    private void dismiss() {
        if (dialog != null) dialog.dismiss();
        dialog = null;
    }

    private void message(int message) {
        dialog = new AlertDialog.Builder(host).setTitle(R.string.update_title).setMessage(message)
                .setPositiveButton(android.R.string.ok, null).show();
    }
}
