package app.turkcinema;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.SystemClock;
import android.webkit.WebView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import app.turkcinema.sources.Sources;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;
import java.util.function.Supplier;

/** Explicitly tests the same catalogue path, mirror and proxy that Home uses. No stream requests. */
final class DiagnosticsDialog {
    private final TvActivity host;
    private final TvUi ui;
    private final AlertDialog dialog;
    private final TextView report, refresh, journal;
    private final Diagnostics log = Diagnostics.session;
    private final List<Future<?>> jobs = new ArrayList<>();
    private final Map<String, String> rows = new LinkedHashMap<>();
    private int pending;

    DiagnosticsDialog(TvActivity host) {
        this.host = host;
        ui = host.ui;
        LinearLayout content = ui.column();
        content.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), ui.dp(14));
        report = ui.text("", 15, TvUi.TEXT, false);
        report.setLineSpacing(ui.dp(3), 1f);
        ScrollView scroll = new ScrollView(host);
        scroll.addView(report);
        content.addView(scroll, TvUi.FILL, ui.dp(222));
        refresh = ui.button(host.getString(R.string.refresh), this::check);
        journal = ui.button("", this::journal);
        dialog = new AlertDialog.Builder(host).setTitle(R.string.diag_title).setView(content).create();
        addPair(content, refresh, journal);
        addPair(content, ui.button(host.getString(R.string.diag_share), this::share),
                ui.button(host.getString(R.string.input_cancel), dialog::dismiss));
        dialog.setOnDismissListener(ignored -> jobs.forEach(job -> job.cancel(true)));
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
        dialog.show();
        refresh.requestFocus();
        updateJournal();
        check();
    }

    private void check() {
        if (pending > 0) return;
        jobs.clear();
        rows.clear();
        Sources sources = host.app.sources;
        ProxySettings proxy = host.library.proxy();
        String route = proxy.enabled() ? proxy.protocol() : host.getString(R.string.proxy_off);
        if (proxy.enabled() && !host.app.webProxy.ready()) route += host.getString(R.string.diag_web_route);
        rows.put(host.getString(R.string.proxy_title), route);
        submit(host.getString(R.string.diag_network), this::network);
        submit("Media3", this::nativePlayer);
        submit("WebView", this::webView);
        host.library.enabledSources().forEach((key, name) -> {
            String label = key.equals(sources.address(key)) ? name : name + host.getString(R.string.diag_mirror);
            submit(label, () -> catalogue(sources, key));
        });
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

    private String catalogue(Sources sources, String key) {
        long start = SystemClock.elapsedRealtime();
        boolean ready = false, denied = false;
        try { ready = !sources.catalog(key, 1).isEmpty(); }
        catch (IOException | RuntimeException failure) { denied = Sources.accessDenied(failure); }
        long elapsed = SystemClock.elapsedRealtime() - start;
        String status = host.getResources().getStringArray(R.array.diag_status)[
                Diagnostics.status(ready, denied, elapsed).ordinal()];
        return host.getString(R.string.diag_timing, status, elapsed);
    }

    private String network() {
        ConnectivityManager service = host.getSystemService(ConnectivityManager.class);
        if (service == null) return host.getString(R.string.diag_unknown);
        Network active = service.getActiveNetwork();
        if (active == null) return host.getString(R.string.diag_offline);
        NetworkCapabilities info = service.getNetworkCapabilities(active);
        if (info == null) return host.getString(R.string.diag_unknown);
        return host.getString(info.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                ? R.string.diag_online : R.string.diag_unverified);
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
        StringBuilder text = new StringBuilder("Turk Cinema ").append(BuildConfig.VERSION_NAME)
                .append("  ·  Android API ").append(Build.VERSION.SDK_INT);
        rows.forEach((label, value) -> text.append('\n').append(label).append("  ·  ").append(value));
        report.setText(text);
        refresh.setText(pending == 0 ? R.string.refresh : R.string.diag_checking);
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
        if (pending > 0) {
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
