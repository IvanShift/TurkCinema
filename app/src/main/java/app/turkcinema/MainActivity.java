package app.turkcinema;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.*;
import app.turkcinema.Models.Show;
import app.turkcinema.sources.Sources;
import java.util.*;
import java.util.function.Consumer;
import static app.turkcinema.TvUi.*;

/** Coordinates library navigation. Source URLs and parsing belong to the sources package. */
public final class MainActivity extends TvActivity {
    private enum Tab { HOME, SEARCH, FAVORITES, HISTORY }
    private final Map<Tab,TextView> tabs = new EnumMap<>(Tab.class);
    private Tab tab = Tab.HOME;
    private Feed feed;
    private SearchAssist searchAssist;
    private UpdateController updates;
    private Spotlight spotlight;
    private PosterGrid grid;
    private HomeShelves shelves;
    private HomeSettings home;
    private HomeLayout displayedHome;
    private HomeLayout.Start opening = HomeLayout.Start.FIRST;
    private FavoriteChecks checks;
    private FavoriteMenu favorites;
    private final RefreshClock clock = new RefreshClock(this, this::refreshCatalog);
    private TextView heading, source, genre, year, status, load, resume, libraryAction;
    private LinearLayout filters;
    private String site = "", category = "", date = "";
    private boolean reset, firstResults, interacted;
    private boolean gridHold;
    private long gridPress = -1;
    private List<Show> raw = Collections.emptyList();
    private ShowGroups groups;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        updates = new UpdateController(this, state);
        feed = new Feed(app, library, this::render);
        searchAssist = new SearchAssist(this, feed, state, this::search);
        favorites = new FavoriteMenu(this);
        checks = new FavoriteChecks(this, this::libraryChanged);
        LinearLayout screen = ui.screen();
        screen.addView(header(), FILL, ui.dp(61));
        spotlight = new Spotlight(this);
        screen.addView(spotlight, FILL, ui.dp(142));
        shelves = new HomeShelves(this, this::openShelf, show -> spotlight.show(show, ""));
        home = new HomeSettings(this, () -> {
            configureShelves();
            render();
        });
        configureShelves();
        screen.addView(shelves.view, FILL, WRAP);
        screen.addView(toolbar(), FILL, ui.dp(56));
        grid = new PosterGrid(this, item -> {
            if (!shelves.view.hasFocus()) spotlight.show(item, "");
        }, this::openGroup, this::removeFromGroup);
        screen.addView(grid, new LinearLayout.LayoutParams(FILL,0,1));
        setContentView(screen);
        opening = displayedHome.start;
        Tab start = startTab();
        tabs.get(start).requestFocus();
        activate(start, "");
        opening = HomeLayout.Start.FIRST;
        if (library.refreshMinutes() > 0) checks.refresh();
        // Android removes jobs on force-stop. Only restore a previously opted-in schedule.
        int interval = new EpisodeAlerts(this).minutes();
        if (interval > 0) EpisodeCheckJob.schedule(this, interval);
    }

    private void configureShelves() {
        displayedHome = SimpleMode.layout(ui.simple, home.layout);
        shelves.configure(displayedHome);
    }

    private Tab startTab() {
        if (opening == HomeLayout.Start.FAVORITES) return Tab.FAVORITES;
        if (opening == HomeLayout.Start.HISTORY) return Tab.HISTORY;
        if (opening == HomeLayout.Start.LAST) {
            List<Show> history = library.history();
            if (!history.isEmpty()) {
                List<Show> watching = library.continuing();
                if (!displayedHome.visible().contains(HomeLayout.Row.CONTINUE) || watching.isEmpty()
                        || !history.get(0).id().equals(watching.get(0).id())) return Tab.HISTORY;
            }
        }
        return Tab.HOME;
    }

    private void libraryChanged() {
        shelves.invalidate();
        render();
    }

    private LinearLayout header() {
        LinearLayout nav = ui.row();
        nav.setPadding(ui.dp(34),ui.dp(7),ui.dp(32),0);
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.ic_cinema);
        nav.addView(mark, ui.dp(36), ui.dp(36));
        ui.gap(nav, 6);
        nav.addView(ui.line(getString(R.string.app_name), 22, TEXT, true), ui.weight());
        tab(nav, Tab.HOME, R.string.home, () -> activate(Tab.HOME, ""));
        tab(nav, Tab.SEARCH, R.string.search, () -> searchAssist.open());
        tab(nav, Tab.FAVORITES, R.string.favorites, () -> activate(Tab.FAVORITES, ""));
        tab(nav, Tab.HISTORY, R.string.history, () -> activate(Tab.HISTORY, ""));
        tab(nav, null, R.string.settings, this::settings);
        return nav;
    }

    private void tab(LinearLayout nav, Tab section, int label, Runnable action) {
        if (ui.simple && section == Tab.HISTORY) {
            // History is nested under My shows and shares its navigation focus.
            tabs.put(Tab.HISTORY, tabs.get(Tab.FAVORITES));
            return;
        }
        boolean myShows = ui.simple && section == Tab.FAVORITES;
        TextView link = ui.button(getString(myShows ? R.string.my_series : label), action);
        ui.buttonColors(link, 0);
        if (section != null) tabs.put(section, link);
        // Keep Search after My shows in both the visual and D-pad order.
        if (ui.simple && section == Tab.SEARCH) return;
        addLink(nav, link);
        if (myShows) addLink(nav, tabs.get(Tab.SEARCH));
    }

    private void addLink(LinearLayout nav, TextView link) {
        ui.gap(nav, 4);
        nav.addView(link);
    }

    private LinearLayout toolbar() {
        LinearLayout bar = ui.row();
        bar.setPadding(ui.dp(38),0,ui.dp(34),0);
        heading = ui.line("", 20, TEXT, true);
        bar.addView(heading, ui.weight());
        resume = ui.button(getString(R.string.resume), () ->
                chooseHistory(R.string.resume, library.continuing(), this::open));
        bar.addView(resume);
        libraryAction = ui.button("", () -> {
            if (ui.simple) activate(tab == Tab.HISTORY ? Tab.FAVORITES : Tab.HISTORY, "");
            else if (tab == Tab.HISTORY) chooseHistory(R.string.history_remove, library.history(), this::confirmRemoval);
            else favorites.open(() -> {
                reset = true;
                render();
                (raw.isEmpty() ? libraryAction : grid).requestFocus();
            }, checks::refresh, (show, snapshot) -> launchDetails(HomeLayout.Row.NEW, show, snapshot));
        });
        bar.addView(libraryAction);
        filters = ui.row();
        bar.addView(filters);
        source = control(this::chooseSource);
        genre = control(() -> chooseFacet(R.string.genre, R.string.all_genres,
                Catalog.genres(raw), category, value -> category = value));
        year = control(() -> chooseFacet(R.string.year, R.string.all_years,
                Catalog.years(raw), date, value -> date = value));
        status = control(this::sourceStatus);
        if (ui.simple) {
            genre.setVisibility(View.GONE);
            year.setVisibility(View.GONE);
            status.setVisibility(View.GONE);
        }
        load = control(() -> {
            if (feed.busy()) return;
            if (!feed.canLoad() || feed.retryRefresh()) refreshCatalog();
            else feed.more();
        });
        return bar;
    }

    private TextView control(Runnable action) {
        ui.gap(filters, 7);
        TextView button = ui.button("", action);
        button.setTextSize(ui.font(14));
        button.setMaxWidth(ui.dp(ui.simple ? 204 : 146));
        filters.addView(button);
        return button;
    }

    boolean onHomeScreen() { return tab == Tab.HOME; }
    private boolean online() { return onHomeScreen() || tab == Tab.SEARCH; }

    private void search(String value) {
        String query = value.trim();
        activate(query.isEmpty() ? Tab.HOME : Tab.SEARCH, query);
    }

    private void activate(Tab next, String query) {
        tab = next;
        for (TextView link : tabs.values()) link.setSelected(link == tabs.get(tab));
        site = category = date = "";
        interacted = false;
        firstResults = reset = true;
        if (online()) {
            heading.setText(tab == Tab.HOME ? getString(R.string.show_latest) : getString(R.string.search_title, query));
            feed.start(query);
            if (onHomeScreen() && hasWindowFocus()) updates.homeFocused();
        } else {
            feed.cancel();
            heading.setText(tab == Tab.HISTORY ? getString(R.string.history) : tabs.get(tab).getText());
            render();
        }
    }

    private void refreshCatalog() {
        if (online()) feed.refresh();
        checks.refresh();
    }

    private void render() {
        if (isFinishing() || isDestroyed()) return;
        boolean hadFocus = shelves.view.hasFocus();
        spotlight.shelves(shelves.update(onHomeScreen()));
        if (hadFocus && !shelves.view.hasFocus()) tabs.get(tab).requestFocus();
        if (firstResults && !interacted && onHomeScreen() && !displayedHome.classic
                && opening != HomeLayout.Start.LATEST) {
            boolean focused = opening == HomeLayout.Start.LAST ? shelves.focusContinue() : shelves.move(1);
            if (focused) firstResults = false;
        }
        filters.setVisibility(online() ? View.VISIBLE : View.GONE);
        resume.setVisibility(tab == Tab.HOME && shelves.showContinueButton() ? View.VISIBLE : View.GONE);
        if (online()) {
            raw = feed.items();
            source.setText(getString(R.string.dropdown, site.isEmpty() ? sourceLabel(feed.sites) : feed.sites.get(site)));
            genre.setText(getString(R.string.dropdown, category.isEmpty() ? getString(R.string.genre)
                    : Catalog.genreLabel(category, library.language())));
            year.setText(getString(R.string.dropdown, date.isEmpty() ? getString(R.string.year) : date));
            status.setText(getString(R.string.status, feed.readyCount(), feed.sites.size()));
            int action = !feed.canLoad() ? R.string.refresh : feed.readyCount() > 0 ? R.string.more : R.string.retry;
            load.setText(feed.busy() ? "…" : getString(action));
            boolean cached = site.isEmpty() ? feed.readyCount() == 0 && feed.sites.keySet().stream().anyMatch(feed::cached)
                    : feed.cached(site);
            if (tab == Tab.HOME) heading.setText(cached && !feed.busy() ? R.string.cached : R.string.show_latest);
        } else if (tab == Tab.HISTORY) raw = library.history();
        else {
            raw = ui.simple ? library.favorites() : FavoriteLists.visible(library);
            heading.setText(ui.simple ? getString(R.string.favorites) : favorites.current());
        }
        libraryAction.setVisibility(tab == Tab.FAVORITES || tab == Tab.HISTORY && (ui.simple || !raw.isEmpty())
                ? View.VISIBLE : View.GONE);
        if (ui.simple) libraryAction.setText(tab == Tab.HISTORY ? R.string.favorites : R.string.history);
        else libraryAction.setText(tab == Tab.HISTORY ? R.string.history_remove
                : checks.busy() ? R.string.checking_favorites : R.string.favorite_actions);

        List<Show> filtered = Catalog.filter(raw, site, category, date);
        groups = ShowGroups.of(filtered, tab == Tab.HISTORY ? raw : library.history(),
                tab == Tab.FAVORITES ? raw : library.favorites(), reset ? null : grid.selectedShow());
        List<Show> items = groups.posters();
        grid.updateGroups(groups, tab == Tab.HISTORY, reset || !interacted);
        reset = false;
        if (items.isEmpty()) {
            if (!shelves.view.hasFocus()) spotlight.show(null, getString(emptyMessage()));
            if (getCurrentFocus() == null || grid.hasFocus())
                (tab == Tab.FAVORITES ? libraryAction : tabs.get(tab)).requestFocus();
        } else if (firstResults) {
            firstResults = false;
            if (!interacted) grid.requestFocus();
        }
    }

    private int emptyMessage() {
        if (tab == Tab.FAVORITES) return ui.simple || library.favoriteFilter() == FavoriteLists.Group.ALL
                ? R.string.no_favorites : R.string.favorite_empty;
        if (tab == Tab.HISTORY) return R.string.no_history;
        if (feed.busy()) return R.string.loading;
        if (feed.readyCount() == 0) return R.string.no_network;
        return raw.isEmpty() ? R.string.empty : R.string.no_filtered;
    }

    private String sourceLabel(Map<String, String> selected) {
        if (selected.size() == Sources.sites().size()) return getString(R.string.all_sources);
        if (selected.size() == 1) return selected.values().iterator().next();
        return getString(R.string.selected_sites, selected.size(), Sources.sites().size());
    }

    private void chooseSource() {
        Set<String> current = library.enabledSources().keySet();
        SourcePicker.open(this, Sources.sites(), current, selected -> {
            boolean changed = !selected.equals(current);
            if (changed) library.selectSources(selected);
            reloadSources(changed);
        });
    }

    private void reloadSources(boolean changed) {
        site = "";
        reset = true;
        if (changed) {
            shelves.invalidate();
            checks.clear();
            if (library.refreshMinutes() > 0) checks.refresh();
        }
        if (changed && online()) feed.start(feed.query());
        else render();
    }

    private void chooseFacet(int title, int all, List<String> options, String current, Consumer<String> change) {
        options.add(0, "");
        List<String> names = new ArrayList<>(options);
        if (title == R.string.genre) names.replaceAll(value -> Catalog.genreLabel(value,library.language()));
        names.set(0,getString(all));
        ui.choose(getString(title), names, Math.max(0, options.indexOf(current)), index -> {
            change.accept(index == 0 ? "" : options.get(index));
            reset = true;
            render();
        });
    }

    private void sourceStatus() {
        List<String> labels = new ArrayList<>();
        List<String> sites = new ArrayList<>(feed.sites.keySet());
        for (String domain : sites) {
            String problem = feed.status.get(domain);
            String line = problem == null ? getString(R.string.loading) :
                    problem.isEmpty() ? getString(R.string.loaded, Catalog.filter(raw,domain,"","").size()) :
                            getString("403".equals(problem) ? R.string.blocked : R.string.unavailable);
            if (feed.cached(domain)) line += "   ·   " + getString(R.string.cached);
            labels.add(feed.sites.get(domain) + "    ·    " + line);
        }
        labels.add(getString(R.string.refresh));
        ui.choose(getString(R.string.sources), labels, -1, index -> {
            if (index == sites.size()) refreshCatalog();
            else {
                site = sites.get(index);
                reset = true;
                render();
            }
        });
    }

    private void chooseHistory(int title, List<Show> items, Consumer<Show> action) {
        if (items.isEmpty()) return;
        if (items.size() == 1) { action.accept(items.get(0)); return; }
        List<String> titles = new ArrayList<>();
        for (Show item : items) {
            Library.Record last = library.last(item);
            titles.add(item.title + "  ·  " + ShowText.source(item) + "\n" + ShowText.progress(this, last));
        }
        ui.choose(getString(title), titles, 0, index -> action.accept(items.get(index)));
    }

    private void confirmRemoval(Show item) {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.history_remove)
                .setMessage(getString(R.string.history_confirm, item.title, ShowText.source(item)))
                .setNegativeButton(R.string.input_cancel, null)
                .setPositiveButton(R.string.history_delete, (d, which) -> {
                    library.removeHistory(item);
                    libraryChanged();
                    (raw.isEmpty() ? tabs.get(Tab.HISTORY) : grid).requestFocus();
                }).show();
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }

    private String settingLabel(int label, String value) {
        return getString(R.string.pref_value, getString(label), value);
    }

    private String toggleLabel(int label, boolean enabled) {
        return settingLabel(label, getString(enabled ? R.string.on_label : R.string.off_label));
    }

    private void settings() {
        if (!ui.simple) {
            settings(-1);
            return;
        }
        TvUi.Menu menu = ui.new Menu();
        addSimpleMode(menu);
        menu.add(getString(R.string.update_check), ignored -> updates.checkNow());
        menu.add(getString(R.string.all_settings), ignored -> settings(-1));
        menu.show(getString(R.string.settings_version, BuildConfig.VERSION_NAME), -1);
    }

    private void addSimpleMode(TvUi.Menu menu) {
        menu.add(toggleLabel(R.string.simple_mode, ui.simple), ignored -> {
            library.simpleMode(!ui.simple);
            recreate();
        });
    }

    private String intervalLabel(int minutes) {
        if (minutes == 0) return getString(R.string.refresh_manual);
        return minutes < 60 ? getString(R.string.refresh_minutes, minutes)
                : getString(R.string.refresh_hours, minutes / 60);
    }

    private void chooseInterval(int index) {
        List<String> labels = new ArrayList<>();
        for (int minutes : RefreshSchedule.OPTIONS) labels.add(intervalLabel(minutes));
        ui.choose(getString(R.string.refresh_catalogue), labels,
                RefreshSchedule.OPTIONS.indexOf(library.refreshMinutes()), selected -> {
                    int minutes = RefreshSchedule.OPTIONS.get(selected);
                    library.refreshMinutes(minutes);
                    if (minutes == 0) {
                        checks.clear();
                        render();
                    }
                    clock.resume();
                    settings(index);
                });
    }

    private void addPosterSetting(TvUi.Menu menu, int title, int current,
                                  java.util.function.IntFunction<PosterStyle> select, int... options) {
        List<String> labels = new ArrayList<>();
        for (int option : options) labels.add(getString(option));
        menu.add(settingLabel(title, labels.get(current)), index ->
                ui.choose(getString(title), labels, current, selected -> {
                    if (selected != current) {
                        library.posterStyle(select.apply(selected));
                        render();
                    }
                    settings(index);
                }));
    }

    private void settings(int focused) {
        String language = "ru".equals(library.language()) ? "Русский" : "English";
        PlayerPreferences preferences = new PlayerPreferences(this);
        Map<String,String> players = preferences.options();
        String current = preferences.preferred();
        TvUi.Menu menu = ui.new Menu();
        addSimpleMode(menu);
        menu.add(settingLabel(R.string.language, language), index ->
                ui.choose(getString(R.string.language), Arrays.asList("Русский","English"),
                        "ru".equals(library.language()) ? 0 : 1, selected -> {
                    library.language(selected == 0 ? "ru" : "en");
                    recreate();
                }));
        menu.add(toggleLabel(R.string.autoplay, library.autoplay()), index -> {
            library.toggleAutoplay();
            settings(index);
        });
        String player = players.getOrDefault(current, getString(R.string.unavailable));
        menu.add(settingLabel(R.string.pref_player, player), index -> {
            List<String> ids = new ArrayList<>(players.keySet());
            ui.choose(getString(R.string.pref_player), new ArrayList<>(players.values()),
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
        EpisodeAlertMenu.add(this, menu, this::intervalLabel);
        menu.add(getString(R.string.update_check), index -> updates.checkNow());
        menu.add(getString(R.string.change_log), index -> updates.showInstalledNotes());
        menu.add(settingLabel(R.string.select_sources, sourceLabel(library.enabledSources())), index -> chooseSource());
        menu.add(getString(R.string.site_addresses), index ->
                SourceAddresses.open(this, () -> reloadSources(true)));
        ProxySettings proxy = library.proxy();
        menu.add(settingLabel(R.string.proxy_title, proxy.enabled() ? proxy.protocol() : getString(R.string.proxy_off)),
                index -> ProxyMenu.open(this, () -> {
                    updates.onRouteChanged();
                    reloadSources(true);
                }));
        PosterStyle style = library.posterStyle();
        addPosterSetting(menu, R.string.poster_layout, style.mode.ordinal(), style::selectMode,
                R.string.poster_mixed, R.string.poster_separate, R.string.poster_uniform, R.string.poster_dense);
        addPosterSetting(menu, R.string.poster_size, style.size.ordinal(), style::selectSize,
                R.string.poster_large, R.string.poster_compact);
        menu.add(getString(R.string.storage_title), index ->
                new CacheMenu(this, grid::schedulePrefetch).open(() -> settings(index)));
        menu.add(getString(R.string.backup_title), index -> new BackupMenu(this).show());
        menu.add(getString(R.string.home_settings), index -> home.show(0));
        List<String> modes = Arrays.asList(getString(R.string.input_auto), getString(R.string.input_remote),
                getString(R.string.input_touch));
        int mode = library.inputMode().ordinal();
        menu.add(settingLabel(R.string.control_mode, modes.get(mode)), index ->
                ui.choose(getString(R.string.control_mode), modes, mode, selected -> {
                    if (selected == mode) settings(index);
                    else {
                        library.inputMode(InputMode.values()[selected]);
                        recreate();
                    }
                }));
        menu.add(getString(R.string.playback_defaults), index -> new PlaybackMenu(this, preferences).show(0));
        menu.add(getString(R.string.diag_title), index -> new DiagnosticsDialog(this).show());
        menu.add(getString(R.string.control_help), index -> new AlertDialog.Builder(this)
                .setTitle(R.string.control_help).setMessage(touchMode() ? R.string.touch_help : R.string.help_text)
                .setPositiveButton(android.R.string.ok, null).show());
        menu.show(getString(R.string.settings_version, BuildConfig.VERSION_NAME), focused);
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        EpisodeAlertMenu.permissionResult(this, request);
    }

    @Override protected void onRestart() {
        super.onRestart();
        if (new EpisodeAlerts(this).minutes() > 0) libraryChanged();
    }

    @Override protected void onResume() {
        super.onResume();
        checks.resume();
        clock.resume();
        updates.resume();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && updates != null) updates.homeFocused();
    }

    @Override protected void onPause() {
        clock.pause();
        checks.pause();
        updates.pause();
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        searchAssist.save(state);
        updates.save(state);
        super.onSaveInstanceState(state);
    }

    @Override protected void onPointerDown() { interacted = true; }

    @Override protected boolean handleKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (grid.hasFocus() && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_BUTTON_A
                || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER)) {
            // Some TV remotes deliver a long-press flag without a matching GridView callback.
            // Act on release so a held OK cannot also activate the confirmation dialog.
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                interacted = true;
                if (e.getRepeatCount() == 0) {
                    gridPress = e.getDownTime();
                    gridHold = false;
                }
                gridHold |= e.isLongPress();
            } else if (e.getAction() == KeyEvent.ACTION_UP && e.getDownTime() == gridPress) {
                gridPress = -1;
                Show item = grid.selectedShow();
                if (e.isCanceled() || item == null) return true;
                if (tab == Tab.HISTORY && (gridHold ||
                        e.getEventTime() - e.getDownTime() >= ViewConfiguration.getLongPressTimeout()))
                    removeFromGroup(item);
                else openGroup(item);
            }
            return true;
        }
        if (e.getAction() != KeyEvent.ACTION_DOWN) return super.handleKeyEvent(e);
        interacted = true;
        if (e.getKeyCode() == KeyEvent.KEYCODE_DPAD_UP) {
            if (grid.hasFocus() && grid.getSelectedItemPosition() <= 0) {
                return (online() ? source : libraryAction).requestFocus();
            }
            if ((filters.hasFocus() || resume.hasFocus()) && shelves.move(-1)) return true;
            if (shelves.view.hasFocus()) return shelves.move(-1) || tabs.get(Tab.HOME).requestFocus();
            if (libraryAction.hasFocus()) return tabs.get(tab).requestFocus();
        } else if (e.getKeyCode() == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (shelves.view.hasFocus()) return shelves.move(1) || source.requestFocus();
            if (onHomeScreen() && !grid.hasFocus() && !filters.hasFocus() && !resume.hasFocus()
                    && shelves.move(1)) return true;
        }
        return super.handleKeyEvent(e);
    }

    @Override public void onBackPressed() {
        if (grid.hasFocus() || filters.hasFocus() || resume.hasFocus()
                || shelves.view.hasFocus() || libraryAction.hasFocus()) tabs.get(tab).requestFocus();
        else if (tab != Tab.HOME) {
            tabs.get(Tab.HOME).requestFocus();
            activate(Tab.HOME, "");
        } else if (ui.simple) {
            AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle(R.string.exit_question)
                    .setNegativeButton(R.string.input_cancel, null)
                    .setPositiveButton(R.string.exit_app, (d, which) -> finish()).show();
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
        } else super.onBackPressed();
    }

    private void openGroup(Show show) {
        ShowGroups snapshot = groups;
        Show preferred = ui.simple ? SimpleMode.source(snapshot, show, library.enabledSources().keySet()) : null;
        if (preferred != null) launchDetails(null, preferred, snapshot);
        else GroupChooser.choose(this, show, snapshot, selected -> launchDetails(null, selected, snapshot));
    }

    private void removeFromGroup(Show show) {
        GroupChooser.choose(this, show, groups, this::confirmRemoval);
    }

    private void open(Show show) {
        openShelf(null, show);
    }

    private void openShelf(HomeLayout.Row row, Show show) {
        ShowGroups snapshot = row == null ? groups : shelves.groups(row);
        // Reuse known catalogue matches when a shelf only holds the watched provider.
        if (groups != null && snapshot != null && groups.variants(show).size() > snapshot.variants(show).size())
            snapshot = groups;
        ShowGroups options = snapshot;
        if (row == HomeLayout.Row.FAVORITES && snapshot != null)
            GroupChooser.choose(this, show, options, selected -> launchDetails(row, selected, options));
        else launchDetails(row, show, snapshot);
    }

    @SuppressWarnings("deprecation")
    private void launchDetails(HomeLayout.Row row, Show show, ShowGroups snapshot) {
        Intent intent = DetailActivity.intent(this, show);
        if (snapshot != null) ShowVariants.put(intent, show, snapshot);
        if (row == HomeLayout.Row.NEW) intent.putExtra("latest", true);
        if (row == HomeLayout.Row.CONTINUE) intent.putExtra("continue", true);
        startActivityForResult(intent, 1);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (BackupMenu.result(this, request, result, data)) return;
        if (searchAssist.handle(request, result, data)) return;
        shelves.invalidate();
        if (result == RESULT_OK && data != null && data.hasExtra("search")) {
            search(data.getStringExtra("search"));
        } else {
            if (data != null && data.hasExtra("item")) {
                Show opened = DetailActivity.readItem(data);
                if (opened != null) feed.remember(opened);
            }
            render();
        }
    }

    @Override protected void onDestroy() {
        updates.destroy();
        feed.cancel();
        super.onDestroy();
    }
}
