package app.turkcinema;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.webkit.WebView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import app.turkcinema.sources.Sources;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;
import java.util.function.Supplier;

/** Share only the displayed diagnostics and local codes, never sampled titles, host names or URLs. */
final class DiagnosticsDialog {
    private final TvActivity host;
    private final TvUi ui;
    private final AlertDialog dialog;
    private final TextView report, refresh, journal, daily;
    private final SourceChecks checks;
    private final DateFormat checkedAt;
    private final Diagnostics log = Diagnostics.session;
    private final List<Future<?>> jobs = new ArrayList<>();
    private final Map<String, String> rows = new LinkedHashMap<>();
    private int pending;

    DiagnosticsDialog(TvActivity host, SourceChecks checks) {
        this.host = host;
        this.checks = checks;
        checkedAt = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT,
                host.getResources().getConfiguration().getLocales().get(0));
        ui = host.ui;
        LinearLayout content = ui.column();
        content.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), ui.dp(14));
        report = ui.text("", 15, TvUi.TEXT, false);
        report.setLineSpacing(ui.dp(3), 1f);
        ScrollView scroll = new ScrollView(host);
        scroll.setScrollbarFadingEnabled(false);
        scroll.addView(report);
        int available = host.getResources().getDisplayMetrics().heightPixels - ui.dp(host.touchMode() ? 304 : 276);
        content.addView(scroll, TvUi.FILL, Math.max(ui.dp(90), Math.min(ui.dp(254), available)));
        refresh = ui.button(host.getString(R.string.refresh), () -> check(true));
        journal = ui.button("", this::journal);
        daily = ui.button("", () -> {
            checks.reports.toggle();
            render();
        });
        dialog = new AlertDialog.Builder(host).setTitle(R.string.diag_title).setView(content).create();
        addPair(content, refresh, journal);
        ui.gap(content, 8);
        content.addView(daily, TvUi.FILL, TvUi.WRAP);
        addPair(content, ui.button(host.getString(R.string.diag_share), this::share),
                ui.button(host.getString(R.string.input_cancel), dialog::dismiss));
        dialog.setOnDismissListener(ignored -> {
            checks.detach();
            jobs.forEach(job -> job.cancel(true));
        });
    }

    private void addPair(LinearLayout layout, TextView first, TextView second) {
        LinearLayout row = ui.row();
        row.addView(first, ui.weight());
        ui.gap(row, 8);
        row.addView(second, ui.weight());
        ui.gap(layout, 8);
        layout.addView(row);
    }

    void show() {
        checks.attach(this::render);
        dialog.show();
        int width = host.getResources().getDisplayMetrics().widthPixels;
        dialog.getWindow().setLayout(Math.min(ui.dp(740), (int) (width * 0.94f)), TvUi.WRAP);
        refresh.requestFocus();
        updateJournal();
        // Preserve the last result and avoid checking the same providers on every menu visit.
        check(checks.reports.enabled() && host.library.refreshMinutes() > 0
                && host.library.enabledSources().keySet().stream().noneMatch(site -> checks.reports.latest(site) != null));
    }

    private boolean busy() { return pending > 0 || checks.busy(); }

    private void check(boolean sample) {
        if (busy()) return;
        jobs.clear();
        rows.clear();
        ProxySettings proxy = host.library.proxy();
        String route = proxy.enabled() ? proxy.protocol() : host.getString(R.string.proxy_off);
        if (proxy.enabled() && !host.app.webProxy.ready()) route += host.getString(R.string.diag_web_route);
        rows.put(host.getString(R.string.proxy_title), route);
        submit(host.getString(R.string.diag_network), this::network);
        submit("Media3", this::nativePlayer);
        submit("WebView", this::webView);
        if (sample) checks.refresh();
        render();
    }

    private void submit(String label, Supplier<String> check) {
        pending++;
        rows.put(label, host.getString(R.string.diag_checking));
        jobs.add(host.app.io.submit(() -> {
            String value;
            try { value = check.get(); }
            catch (RuntimeException | LinkageError unavailable) { value = host.getString(R.string.diag_unknown); }
            String result = value;
            host.runOnUiThread(() -> {
                if (!dialog.isShowing() || host.isFinishing() || host.isDestroyed()) return;
                rows.put(label, result);
                pending--;
                render();
            });
        }));
    }

    private String sample(String key) {
        if (checks.checking(key)) return host.getString(R.string.diag_checking);
        HealthReport result = checks.reports.latest(key);
        if (result == null) return host.getString(R.string.diag_never);
        String status = host.getResources().getStringArray(R.array.diag_status)[result.status.ordinal()];
        if (result.status == Diagnostics.Status.UNAVAILABLE || result.status == Diagnostics.Status.BLOCKED) {
            String stage = host.getResources().getStringArray(R.array.diag_stages)[result.stage.ordinal()];
            status = host.getString(R.string.diag_failure, stage, status);
        }
        return host.getString(R.string.diag_timing, status, result.elapsed, checkedAt.format(new Date(result.checkedAt)));
    }

    private String network() {
        return host.getString(switch (checks.link()) {
            case OFFLINE -> R.string.diag_offline;
            case ONLINE -> R.string.diag_online;
            case UNVERIFIED -> R.string.diag_unverified;
        });
    }

    private String nativePlayer() {
        // Presence of the bundled class does not promise hardware decoding of any particular stream.
        try {
            Class.forName("androidx.media3.exoplayer.ExoPlayer", false, host.getClassLoader());
            return host.getString(R.string.diag_bundled);
        } catch (ClassNotFoundException missing) { return host.getString(R.string.diag_missing); }
    }

    private String webView() {
        PackageInfo info = WebView.getCurrentWebViewPackage();
        if (info == null) return host.getString(R.string.diag_missing);
        String version = Diagnostics.version(info.versionName);
        return version.isEmpty() ? host.getString(R.string.diag_installed) : version;
    }

    private void render() {
        if (checks.offline()) rows.put(host.getString(R.string.diag_network), host.getString(R.string.diag_offline));
        StringBuilder text = new StringBuilder("Turk Cinema ").append(BuildConfig.VERSION_NAME)
                .append("  ·  Android API ").append(Build.VERSION.SDK_INT);
        rows.forEach((label, value) -> text.append('\n').append(label).append("  ·  ").append(value));
        Sources sources = host.app.sources;
        host.library.enabledSources().forEach((key, name) -> {
            text.append('\n').append(name);
            if (!key.equals(sources.address(key))) text.append(host.getString(R.string.diag_mirror));
            text.append("  ·  ").append(sample(key));
        });
        report.setText(text);
        refresh.setText(busy() ? R.string.diag_checking : R.string.refresh);
        int label = !checks.reports.enabled() ? R.string.off_label
                : host.library.refreshMinutes() > 0 ? R.string.on_label : R.string.diag_paused;
        daily.setText(host.getString(R.string.diag_daily, host.getString(label)));
    }

    private String historyText() {
        if (!log.enabled()) return host.getString(R.string.diag_log_off);
        String[] labels = host.getResources().getStringArray(R.array.diag_errors);
        StringBuilder details = new StringBuilder(host.getString(R.string.diag_log_on));
        for (Diagnostics.Failure failure : log.recent()) details.append("\n• ").append(labels[failure.ordinal()]);
        return details.toString();
    }

    private void updateJournal() {
        journal.setText(host.getString(R.string.diag_journal, log.enabled()
                ? String.valueOf(log.recent().size()) : host.getString(R.string.off_label)));
    }

    private void journal() {
        AlertDialog.Builder builder = new AlertDialog.Builder(host).setTitle(R.string.diag_history)
                .setMessage(historyText())
                .setNegativeButton(R.string.input_cancel, null)
                .setPositiveButton(log.enabled() ? R.string.diag_disable : R.string.diag_enable,
                        (d, i) -> { log.toggle(); updateJournal(); });
        if (log.enabled()) builder.setNeutralButton(R.string.diag_clear, (d, i) -> {
            log.clear();
            updateJournal();
        });
        builder.show();
    }

    private void share() {
        if (busy()) {
            Toast.makeText(host, R.string.diag_checking, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, report.getText() + "\n\n" + historyText());
        try {
            host.startActivity(Intent.createChooser(send, host.getString(R.string.diag_share)));
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(host, R.string.diag_no_share, Toast.LENGTH_LONG).show();
        }
    }
}
