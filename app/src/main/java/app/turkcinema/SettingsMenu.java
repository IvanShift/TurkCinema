package app.turkcinema;

import android.app.AlertDialog;
import java.util.*;
import java.util.function.IntConsumer;

/** Both layouts share the same actions and return focus to the last setting after edits. */
final class SettingsMenu {
    private final MainActivity host;
    private final TvUi ui;
    private final Library library;
    private final UpdateController updates;
    private final SourceChecks sourceChecks;
    private final HomeSettings home;
    private final Runnable prefetch;

    SettingsMenu(MainActivity host, UpdateController updates, SourceChecks sourceChecks,
                 HomeSettings home, Runnable prefetch) {
        this.host = host;
        this.ui = host.ui;
        this.library = host.library;
        this.updates = updates;
        this.sourceChecks = sourceChecks;
        this.home = home;
        this.prefetch = prefetch;
    }

    private String settingLabel(int label, String value) {
        return host.getString(R.string.pref_value, host.getString(label), value);
    }

    private String toggleLabel(int label, boolean enabled) {
        return settingLabel(label, host.getString(enabled ? R.string.on_label : R.string.off_label));
    }

    void show() {
        if (!ui.simple) {
            settings(-1);
            return;
        }
        simpleSettings(-1);
    }

    private void simpleSettings(int focused) {
        TvUi.Menu menu = ui.new Menu();
        addSimpleMode(menu);
        addPerformance(menu, this::simpleSettings);
        addUpdateSettings(menu, this::simpleSettings);
        menu.add(host.getString(R.string.all_settings), ignored -> settings(-1));
        menu.show(host.getString(R.string.settings_version, BuildConfig.VERSION_NAME), focused);
    }

    private void addUpdateSettings(TvUi.Menu menu, IntConsumer reopen) {
        menu.add(host.getString(R.string.update_check), ignored -> updates.checkNow());
        menu.add(toggleLabel(R.string.update_automatic, library.automaticChecks()), index -> {
            updates.toggleAutomaticChecks();
            reopen.accept(index);
        });
    }

    private void addSimpleMode(TvUi.Menu menu) {
        menu.add(toggleLabel(R.string.simple_mode, ui.simple), ignored -> {
            library.simpleMode(!ui.simple);
            host.recreate();
        });
    }

    private String intervalLabel(int minutes) {
        if (minutes == 0) return host.getString(R.string.refresh_manual);
        return minutes < 60 ? host.getString(R.string.refresh_minutes, minutes)
                : host.getString(R.string.refresh_hours, minutes / 60);
    }

    private void chooseInterval(int index) {
        List<String> labels = new ArrayList<>();
        for (int minutes : RefreshSchedule.OPTIONS) labels.add(intervalLabel(minutes));
        ui.choose(host.getString(R.string.refresh_catalogue), labels,
                RefreshSchedule.OPTIONS.indexOf(library.refreshMinutes()), selected -> {
                    int minutes = RefreshSchedule.OPTIONS.get(selected);
                    library.refreshMinutes(minutes);
                    host.refreshIntervalChanged(minutes);
                    settings(index);
                });
    }

    private void addPerformance(TvUi.Menu menu, IntConsumer reopen) {
        PerformanceMode mode = library.performance();
        List<String> labels = Arrays.asList(host.getResources().getStringArray(R.array.performance_choices));
        String summary = labels.get(mode.ordinal());
        if (mode == PerformanceMode.AUTO) {
            int effective = (host.app.lightweight() ? PerformanceMode.LIGHTWEIGHT : PerformanceMode.STANDARD).ordinal();
            summary = host.getString(R.string.performance_auto, summary, labels.get(effective));
        }
        menu.add(settingLabel(R.string.performance_mode, summary), index ->
                ui.choose(host.getString(R.string.performance_mode), labels, mode.ordinal(), selected -> {
                    PerformanceMode chosen = PerformanceMode.values()[selected];
                    if (chosen == mode) {
                        reopen.accept(index);
                        return;
                    }
                    library.performance(chosen);
                    boolean previous = host.app.lightweight();
                    host.app.applyPerformance(chosen);
                    if (previous != host.app.lightweight()) host.recreate();
                    else reopen.accept(index);
                }));
    }

    private void addPosterSetting(TvUi.Menu menu) {
        PosterStyle[] styles = PosterStyle.values();
        int current = library.posterStyle().ordinal();
        List<String> labels = new ArrayList<>();
        for (PosterStyle style : styles) labels.add(host.getString(style.label));
        menu.add(settingLabel(R.string.poster_layout, labels.get(current)), index ->
                ui.choose(host.getString(R.string.poster_layout), labels, current, selected -> {
                    if (selected != current) {
                        library.posterStyle(styles[selected]);
                        host.render();
                    }
                    settings(index);
                }));
    }

    private void settings(int focused) {
        String language = "ru".equals(library.language()) ? "Русский" : "English";
        PlayerPreferences preferences = new PlayerPreferences(host);
        Map<String,String> players = preferences.options();
        String current = preferences.preferred();
        TvUi.Menu menu = ui.new Menu();
        addSimpleMode(menu);
        menu.add(settingLabel(R.string.language, language), index ->
                ui.choose(host.getString(R.string.language), Arrays.asList("Русский","English"),
                        "ru".equals(library.language()) ? 0 : 1, selected -> {
                    library.language(selected == 0 ? "ru" : "en");
                    host.recreate();
                }));
        menu.add(toggleLabel(R.string.autoplay, library.autoplay()), index -> {
            library.toggleAutoplay();
            settings(index);
        });
        String player = players.getOrDefault(current, host.getString(R.string.unavailable));
        menu.add(settingLabel(R.string.pref_player, player), index -> {
            List<String> ids = new ArrayList<>(players.keySet());
            ui.choose(host.getString(R.string.pref_player), new ArrayList<>(players.values()),
                    ids.indexOf(current), selected -> {
                preferences.select(ids.get(selected));
                settings(index);
            });
        });
        menu.add(toggleLabel(R.string.pref_skip_ads, preferences.skipAds()), index -> {
            preferences.toggleSkipAds();
            settings(index);
        });
        menu.add(settingLabel(R.string.refresh_catalogue, intervalLabel(library.refreshMinutes())), this::chooseInterval);
        EpisodeAlertMenu.add(host, menu, this::intervalLabel);
        addUpdateSettings(menu, this::settings);
        menu.add(host.getString(R.string.change_log), index -> updates.showInstalledNotes());
        menu.add(settingLabel(R.string.select_sources, host.sourceLabel(library.enabledSources())), index -> host.chooseSource());
        menu.add(host.getString(R.string.site_addresses), index ->
                SourceAddresses.open(host, () -> host.reloadSources(true)));
        ProxySettings proxy = library.proxy();
        menu.add(settingLabel(R.string.proxy_title, proxy.enabled() ? proxy.protocol() : host.getString(R.string.proxy_off)),
                index -> ProxyMenu.open(host, () -> {
                    updates.onRouteChanged();
                    host.reloadSources(true);
                }));
        addPerformance(menu, this::settings);
        addPosterSetting(menu);
        menu.add(host.getString(R.string.storage_title), index ->
                new CacheMenu(host, prefetch).open(() -> settings(index)));
        menu.add(host.getString(R.string.backup_title), index -> new BackupMenu(host).show());
        menu.add(host.getString(R.string.home_settings), index -> home.show(0));
        List<String> modes = Arrays.asList(host.getString(R.string.input_auto), host.getString(R.string.input_remote),
                host.getString(R.string.input_touch));
        int mode = library.inputMode().ordinal();
        menu.add(settingLabel(R.string.control_mode, modes.get(mode)), index ->
                ui.choose(host.getString(R.string.control_mode), modes, mode, selected -> {
                    if (selected == mode) settings(index);
                    else {
                        library.inputMode(InputMode.values()[selected]);
                        host.recreate();
                    }
                }));
        menu.add(host.getString(R.string.playback_defaults), index -> new PlaybackMenu(host, preferences).show(0));
        menu.add(host.getString(R.string.diag_title), index -> new DiagnosticsDialog(host, sourceChecks).show());
        menu.add(host.getString(R.string.control_help), index -> new AlertDialog.Builder(host)
                .setTitle(R.string.control_help).setMessage(host.touchMode() ? R.string.touch_help : R.string.help_text)
                .setPositiveButton(android.R.string.ok, null).show());
        menu.show(host.getString(R.string.settings_version, BuildConfig.VERSION_NAME), focused);
    }
}
