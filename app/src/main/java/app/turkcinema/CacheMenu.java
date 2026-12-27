package app.turkcinema;

import android.app.AlertDialog;
import android.widget.Toast;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Keep storage I/O off the UI thread. Never replace a dialog the viewer has dismissed. */
final class CacheMenu {
    private final MainActivity host;
    private final CinemaApp app;
    private final Runnable refresh;
    private Runnable back;

    CacheMenu(MainActivity host, Runnable refresh) {
        this.host = host;
        this.app = host.app;
        this.refresh = refresh;
    }

    void open(Runnable back) {
        this.back = back;
        show(0);
    }

    private String label(int key, boolean value) {
        return host.getString(R.string.pref_value, host.getString(key),
                host.getString(value ? R.string.on_label : R.string.off_label));
    }

    private void show(int focus) {
        if (host.isFinishing() || host.isDestroyed()) return;
        CacheOptions options = CacheOptions.read(host);
        TvUi.Menu menu = host.ui.new Menu();
        menu.add(host.getString(R.string.storage_limit, options.megabytes), row -> chooseLimit(row, options));
        menu.add(label(R.string.storage_images, options.images), row -> save(row, options.toggleImages()));
        if (options.images) {
            int title = app.lightweight() ? R.string.prefetch_standard : R.string.storage_prefetch;
            menu.add(label(title, options.prefetch), row -> save(row, options.togglePrefetch()));
        }
        for (int action : new int[]{R.string.storage_clear_images, R.string.storage_clear_catalogue,
                R.string.storage_clear_all}) {
            menu.add(host.getString(action), row -> confirm(row, action));
        }
        AlertDialog dialog = menu.show(host.getString(R.string.storage_title), focus);
        dialog.setOnCancelListener(d -> back.run());
        app.io.execute(() -> {
            long pictures = app.posters.diskBytes();
            long catalogue = CatalogCache.bytes(app);
            try {
                catalogue += app.httpBytes();
            } catch (IOException unavailable) {
                catalogue = -1;
            }
            long total = catalogue;
            host.runOnUiThread(() -> {
                if (dialog.isShowing() && !host.isDestroyed()) {
                    dialog.setTitle(host.getString(R.string.storage_usage, volume(pictures), volume(total)));
                }
            });
        });
    }

    private String volume(long bytes) {
        if (bytes < 0) return "—";
        return bytes < 1048576 ? host.getString(R.string.storage_kb, (bytes + 1023) / 1024)
                : host.getString(R.string.storage_mb, bytes / 1048576.0);
    }

    private void chooseLimit(int row, CacheOptions options) {
        List<String> labels = new ArrayList<>();
        for (int mb : CacheOptions.LIMITS) labels.add(host.getString(R.string.storage_size, mb));
        host.ui.choose(host.getString(R.string.storage_limit_title), labels,
                CacheOptions.LIMITS.indexOf(options.megabytes), i -> save(row,
                        new CacheOptions(CacheOptions.LIMITS.get(i), options.images, options.prefetch)))
                .setOnCancelListener(d -> show(row));
    }

    private void save(int row, CacheOptions selected) {
        selected.save(host);
        app.posters.configure(selected);
        show(row);
        refresh.run();
    }

    private void confirm(int row, int action) {
        AlertDialog confirm = new AlertDialog.Builder(host).setTitle(action)
                .setMessage(R.string.storage_confirm)
                .setNegativeButton(R.string.input_cancel, (d, which) -> show(row))
                .setPositiveButton(R.string.storage_clear, (d, which) -> clear(row, action))
                .setOnCancelListener(d -> show(row)).show();
        confirm.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }

    private void clear(int row, int action) {
        AlertDialog progress = new AlertDialog.Builder(host).setMessage(R.string.storage_clearing).show();
        app.io.execute(() -> {
            boolean ok = true;
            try {
                if (action != R.string.storage_clear_catalogue) app.posters.clear();
                if (action != R.string.storage_clear_images) {
                    CatalogCache.clear(app);
                    app.clearHttp();
                }
            } catch (IOException | RuntimeException failed) {
                ok = false;
            }
            int result = ok ? R.string.storage_done : R.string.storage_failed;
            host.runOnUiThread(() -> {
                if (host.isDestroyed() || !progress.isShowing()) return;
                progress.dismiss();
                if (action != R.string.storage_clear_images) host.render();
                Toast.makeText(host, result, Toast.LENGTH_SHORT).show();
                show(row);
            });
        });
    }
}
