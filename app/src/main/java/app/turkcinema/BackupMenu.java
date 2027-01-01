package app.turkcinema;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Environment;
import android.widget.Toast;

import app.turkcinema.sources.Sources;
import java.io.IOException;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.List;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Future;

/** Use the system picker or a confirmed file in the app's own documents directory. */
final class BackupMenu {
    private static final int CREATE = 1601, OPEN = 1602;
    private final TvActivity host;
    private final SharedPreferences prefs, stars, history;

    BackupMenu(TvActivity host) {
        this.host = host;
        prefs = host.getSharedPreferences(Library.SETTINGS, Context.MODE_PRIVATE);
        stars = host.getSharedPreferences(Library.FAVORITES, Context.MODE_PRIVATE);
        history = host.getSharedPreferences(Library.WATCH, Context.MODE_PRIVATE);
    }

    void show() {
        TvUi.Menu menu = host.ui.new Menu();
        menu.add(host.getString(R.string.backup_export), i -> new AlertDialog.Builder(host)
                .setTitle(R.string.backup_export).setMessage(R.string.backup_private)
                .setNegativeButton(R.string.input_cancel, null)
                .setNeutralButton(R.string.backup_folder, (d, which) -> localPicker(true))
                .setPositiveButton(R.string.backup_pick, (d, which) -> pick(CREATE)).show()
                .getButton(AlertDialog.BUTTON_POSITIVE).requestFocus());
        menu.add(host.getString(R.string.backup_import), i -> {
            // Some TVs answer a picker request with a stub that closes at once. Always offer both ways.
            TvUi.Menu sources = host.ui.new Menu();
            sources.add(host.getString(R.string.backup_pick), choice -> pick(OPEN));
            sources.add(host.getString(R.string.backup_folder), choice -> localPicker(false));
            sources.show(host.getString(R.string.backup_import), 0);
        });
        menu.show(host.getString(R.string.backup_title), 0);
    }

    @SuppressWarnings("deprecation")
    private void pick(int action) {
        Intent picker = new Intent(action == CREATE ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType(action == CREATE ? "application/json" : "*/*");
        if (action == CREATE) picker.putExtra(Intent.EXTRA_TITLE, "TurkCinema.json");
        try { host.startActivityForResult(picker, action); }
        catch (ActivityNotFoundException | SecurityException unavailable) {
            localPicker(action == CREATE);
        }
    }

    private void localPicker(boolean create) {
        File folder = host.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
        if (folder == null) {
            toast(create ? R.string.backup_failed : R.string.backup_invalid);
            return;
        }
        if (create) {
            AlertDialog confirm = new AlertDialog.Builder(host).setTitle(R.string.backup_export)
                    .setMessage(host.getString(R.string.backup_no_picker, folder.getPath()))
                    .setNegativeButton(R.string.input_cancel, null)
                    .setPositiveButton(R.string.backup_export, (d, w) -> process(null, folder, true)).show();
            confirm.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
            return;
        }
        host.app.io.submit(() -> {
            List<File> files = BackupFolder.list(folder);
            host.runOnUiThread(() -> {
                if (host.isFinishing() || host.isDestroyed()) return;
                if (files.isEmpty()) {
                    new AlertDialog.Builder(host).setTitle(R.string.backup_import)
                            .setMessage(host.getString(R.string.backup_empty_folder, folder.getPath()))
                            .setPositiveButton(android.R.string.ok, null).show();
                    return;
                }
                TvUi.Menu menu = host.ui.new Menu();
                for (File file : files) menu.add(file.getName(), i -> process(null, file, false));
                menu.show(host.getString(R.string.backup_import), 0);
            });
        });
    }

    static boolean result(TvActivity host, int request, int result, Intent data) {
        if (request != CREATE && request != OPEN) return false;
        if (result == Activity.RESULT_OK) {
            Uri uri = data == null ? null : data.getData();
            if (uri == null || !"content".equals(uri.getScheme()))
                Toast.makeText(host, R.string.backup_invalid, Toast.LENGTH_LONG).show();
            else new BackupMenu(host).process(uri, null, request == CREATE);
        }
        return true;
    }

    private void process(Uri uri, File local, boolean create) {
        AlertDialog busy = new AlertDialog.Builder(host).setMessage(R.string.backup_busy).show();
        Future<?> job = host.app.io.submit(() -> {
            File created = null;
            try {
                if (create) {
                    BackupData.Export copy = BackupData.export(prefs.getAll(), stars.getAll(), history.getAll());
                    if (Thread.currentThread().isInterrupted()) return;
                    File saved = created = local == null ? null : BackupFolder.create(local, System.currentTimeMillis());
                    try (OutputStream output = saved == null ? host.getContentResolver().openOutputStream(uri, "wt")
                            : Files.newOutputStream(saved.toPath(), LinkOption.NOFOLLOW_LINKS,
                                    java.nio.file.StandardOpenOption.WRITE)) {
                        if (output == null) throw new IOException();
                        output.write(copy.text.getBytes(StandardCharsets.UTF_8));
                    }
                    String missed = copy.skipped == 0 ? "" : host.getString(R.string.backup_skipped, copy.skipped);
                    done(busy, () -> {
                        if (saved == null && missed.isEmpty()) toast(R.string.backup_saved);
                        else new AlertDialog.Builder(host).setTitle(R.string.backup_saved)
                                .setMessage(saved == null ? missed : missed.isEmpty() ? saved.getPath()
                                        : saved.getPath() + "\n\n" + missed)
                                .setPositiveButton(android.R.string.ok, null).show();
                    });
                } else {
                    BackupData copy;
                    try (InputStream input = local == null ? host.getContentResolver().openInputStream(uri)
                            : Files.newInputStream(local.toPath(), LinkOption.NOFOLLOW_LINKS)) {
                        copy = BackupData.parse(BackupData.read(input));
                    }
                    Map<String,Object> newStars = copy.missing(copy.stars, stars.getAll());
                    Map<String,Object> newHistory = copy.missing(copy.history, history.getAll());
                    done(busy, () -> preview(copy, newStars, newHistory));
                }
            } catch (Exception invalid) {
                // Do not leave a truncated copy in the list of files to restore.
                if (created != null) created.delete();
                done(busy, () -> toast(create ? R.string.backup_failed : R.string.backup_invalid));
            }
        });
        busy.setOnCancelListener(ignored -> job.cancel(true));
    }

    private void done(AlertDialog busy, Runnable action) {
        host.runOnUiThread(() -> {
            if (!busy.isShowing() || host.isFinishing() || host.isDestroyed()) return;
            busy.dismiss();
            action.run();
        });
    }

    private void preview(BackupData copy, Map<String,Object> newStars, Map<String,Object> newHistory) {
        Map<String,Object> safe = new HashMap<>(copy.settings);
        Map<String,Object> addresses = new HashMap<>();
        StringBuilder domains = new StringBuilder(host.getString(R.string.backup_domain_warning));
        copy.addresses.forEach((site, domain) -> {
            if (!prefs.contains("address:" + site) && host.app.sources.acceptsAddress(site, domain)) {
                addresses.put("address:" + site, domain);
                domains.append('\n').append(Sources.name(site)).append(" → ").append(domain);
            }
        });
        Runnable restore = () -> {
            apply(stars, newStars);
            apply(history, newHistory);
            apply(prefs, safe);
            host.app.configureSources(host.library);
            host.app.applyPerformance(host.library.performance());
            host.app.posters.configure(CacheOptions.read(host));
            toast(R.string.backup_done);
            host.recreate();
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(host).setTitle(R.string.backup_import)
                .setMessage(host.getString(R.string.backup_counts, copy.stars.size(), copy.history.size(),
                        copy.settings.size(), addresses.size())
                        + (addresses.isEmpty() ? "" : "\n" + host.getString(R.string.backup_domain_help)))
                .setNegativeButton(R.string.input_cancel, null)
                .setPositiveButton(R.string.backup_merge, (d, i) -> restore.run());
        if (!addresses.isEmpty()) builder.setNeutralButton(R.string.backup_domains, (d, i) -> {
            AlertDialog confirm = new AlertDialog.Builder(host).setTitle(R.string.backup_domains)
                    .setMessage(domains.toString()).setNegativeButton(R.string.input_cancel, null)
                    .setPositiveButton(R.string.backup_allow, (dialog, which) -> {
                        safe.putAll(addresses);
                        restore.run();
                    }).show();
            confirm.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
        });
        builder.show().getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }

    @SuppressWarnings("unchecked")
    private static void apply(SharedPreferences store, Map<String,Object> additions) {
        SharedPreferences.Editor editor = store.edit();
        additions.forEach((key, value) -> {
            if (store.contains(key)) return;
            if (value instanceof String s) editor.putString(key, s);
            else if (value instanceof Long n) editor.putLong(key, n);
            else if (value instanceof Integer n) editor.putInt(key, n);
            else if (value instanceof Boolean b) editor.putBoolean(key, b);
            else if (value instanceof Set<?>) editor.putStringSet(key, (Set<String>) value);
        });
        editor.apply();
    }

    private void toast(int message) { Toast.makeText(host, message, Toast.LENGTH_LONG).show(); }
}
