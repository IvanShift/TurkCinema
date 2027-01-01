package app.turkcinema;

import android.app.AlertDialog;
import java.util.*;
import java.util.function.IntConsumer;

/** Every setting has one place. Simple mode adds a short section with the most useful ones on top. */
final class SettingsMenu {
    private final MainActivity host;
    private final TvUi ui;
    private final Library library;
    private final UpdateController updates;
    private final SourceChecks sourceChecks;
    private final HomeSettings home;
    private final Runnable prefetch;
    private SettingsPanel panel;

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

    void show(int section) {
        close();
        panel = new SettingsPanel(host, host.getString(R.string.settings_version, BuildConfig.VERSION_NAME));
        if (ui.simple) panel.section(R.string.settings_basic, menu -> {
            addSimpleMode(menu);
            addPerformance(menu);
            addGuide(menu);
            addUpdates(menu);
        });
        panel.section(R.string.settings_playback, this::playback);
        panel.section(R.string.settings_releases, menu -> {
            EpisodeAlertMenu.add(host, menu, this::intervalLabel);
            addChoice(menu, R.string.refresh_catalogue, intervals(),
                    RefreshSchedule.OPTIONS.indexOf(library.refreshMinutes()), selected -> {
                        int minutes = RefreshSchedule.OPTIONS.get(selected);
                        library.refreshMinutes(minutes);
                        host.refreshIntervalChanged(minutes);
                    });
        });
        panel.section(R.string.home_settings, menu -> home.fill(menu, panel::follow));
        panel.section(R.string.settings_look, this::look);
        panel.section(R.string.settings_sites, this::sites);
        panel.section(R.string.settings_data, menu -> {
            menu.add(host.getString(R.string.storage_title), ignored -> new CacheMenu(host, prefetch).show(0));
            menu.add(host.getString(R.string.backup_title), ignored -> new BackupMenu(host).show());
        });
        panel.section(R.string.settings_about, menu -> {
            addGuide(menu);
            menu.add(host.getString(R.string.control_help), ignored -> new AlertDialog.Builder(host)
                    .setTitle(R.string.control_help)
                    .setMessage(host.touchMode() ? R.string.touch_help : R.string.help_text)
                    .setPositiveButton(android.R.string.ok, null).show());
            addUpdates(menu);
            menu.add(host.getString(R.string.change_log), ignored -> updates.showInstalledNotes());
        });
        panel.show(section);
    }

    /** The open section, or 0. A recreated screen returns to it. */
    int shown() { return panel == null ? 0 : panel.shown(); }

    void close() { if (panel != null) panel.close(); }

    private void addChoice(TvUi.Menu menu, int title, List<String> labels, int current, IntConsumer select) {
        menu.add(host.getString(title), current < 0 ? host.getString(R.string.unavailable) : labels.get(current),
                ignored -> ui.choose(host.getString(title), labels, current, selected -> {
                    if (selected != current) select.accept(selected);
                }));
    }

    private String intervalLabel(int minutes) {
        if (minutes == 0) return host.getString(R.string.refresh_manual);
        return minutes < 60 ? host.getString(R.string.refresh_minutes, minutes)
                : host.getString(R.string.refresh_hours, minutes / 60);
    }

    private List<String> intervals() {
        List<String> labels = new ArrayList<>();
        for (int minutes : RefreshSchedule.OPTIONS) labels.add(intervalLabel(minutes));
        return labels;
    }

    private void addSimpleMode(TvUi.Menu menu) {
        menu.toggle(R.string.simple_mode, ui.simple, () -> {
            library.simpleMode(!ui.simple);
            host.recreate();
        });
    }

    private void addGuide(TvUi.Menu menu) {
        menu.add(host.getString(R.string.guide), ignored -> Guide.show(host));
    }

    private void addUpdates(TvUi.Menu menu) {
        menu.add(host.getString(R.string.update_check), ignored -> updates.checkNow());
        menu.toggle(R.string.update_automatic, library.automaticChecks(), updates::toggleAutomaticChecks);
    }

    private void addPerformance(TvUi.Menu menu) {
        PerformanceMode mode = library.performance();
        List<String> labels = Arrays.asList(host.getResources().getStringArray(R.array.performance_choices));
        String summary = labels.get(mode.ordinal());
        if (mode == PerformanceMode.AUTO) {
            int effective = (host.app.lightweight() ? PerformanceMode.LIGHTWEIGHT : PerformanceMode.STANDARD).ordinal();
            summary = host.getString(R.string.performance_auto, summary, labels.get(effective));
        }
        String title = host.getString(R.string.performance_mode);
        menu.add(title, summary, ignored -> ui.choose(title, labels, mode.ordinal(), selected -> {
            PerformanceMode chosen = PerformanceMode.values()[selected];
            if (chosen == mode) return;
            library.performance(chosen);
            boolean previous = host.app.lightweight();
            host.app.applyPerformance(chosen);
            if (previous != host.app.lightweight()) host.recreate();
        }));
    }

    private void playback(TvUi.Menu menu) {
        PlayerPreferences preferences = new PlayerPreferences(host);
        Map<String,String> players = preferences.options();
        List<String> ids = new ArrayList<>(players.keySet());
        addChoice(menu, R.string.pref_player, new ArrayList<>(players.values()), ids.indexOf(preferences.preferred()),
                selected -> preferences.select(ids.get(selected)));
        new PlaybackMenu(host, preferences).fill(menu);
        menu.toggle(R.string.autoplay, library.autoplay(), library::toggleAutoplay);
        menu.toggle(R.string.pref_skip_ads, preferences.skipAds(), preferences::toggleSkipAds);
    }

    private void look(TvUi.Menu menu) {
        addSimpleMode(menu);
        PosterStyle[] styles = PosterStyle.values();
        List<String> posters = new ArrayList<>();
        for (PosterStyle style : styles) posters.add(host.getString(style.label));
        addChoice(menu, R.string.poster_layout, posters, library.posterStyle().ordinal(), selected -> {
            library.posterStyle(styles[selected]);
            host.render();
        });
        addPerformance(menu);
        addChoice(menu, R.string.language, Arrays.asList("Русский", "English"),
                "ru".equals(library.language()) ? 0 : 1, selected -> {
                    library.language(selected == 0 ? "ru" : "en");
                    host.recreate();
                });
        addChoice(menu, R.string.control_mode, Arrays.asList(host.getString(R.string.input_auto),
                host.getString(R.string.input_remote), host.getString(R.string.input_touch)),
                library.inputMode().ordinal(), selected -> {
                    library.inputMode(InputMode.values()[selected]);
                    host.recreate();
                });
    }

    private void sites(TvUi.Menu menu) {
        menu.add(host.getString(R.string.select_sources), host.sourceLabel(library.enabledSources()),
                ignored -> host.chooseSource());
        menu.add(host.getString(R.string.site_addresses),
                ignored -> SourceAddresses.open(host, () -> host.reloadSources(true)));
        ProxySettings proxy = library.proxy();
        menu.add(host.getString(R.string.proxy_title), proxy.enabled() ? proxy.protocol() : host.getString(R.string.proxy_off),
                ignored -> ProxyMenu.open(host, () -> {
                    updates.onRouteChanged();
                    host.reloadSources(true);
                }));
        menu.add(host.getString(R.string.diag_title), ignored -> new DiagnosticsDialog(host, sourceChecks).show());
    }
}
