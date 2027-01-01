package app.turkcinema;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.*;
import app.turkcinema.Models.Show;
import app.turkcinema.sources.Sources;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;
import static app.turkcinema.TvUi.*;

/** Coordinates library navigation. Source URLs and parsing belong to the sources package. */
public final class MainActivity extends TvActivity {
    static final String SEARCH = "search";
    private static final String TAB = "tab", SETTINGS = "settings";
    private static final int MAX_QUERY = 300;
    private enum Tab { HOME, SEARCH, FAVORITES, HISTORY }
    private final Map<Tab,TextView> tabs = new EnumMap<>(Tab.class);
    private Tab tab = Tab.HOME;
    private Feed feed;
    private CatalogueTasks catalogueTasks;
    private SearchAssist searchAssist;
    private UpdateController updates;
    private SettingsMenu settings;
    private Spotlight spotlight;
    private PosterGrid grid;
    private HomeShelves shelves;
    private ShowNavigation navigation;
    private HistoryMenu historyMenu;
    private HomeSettings home;
    private HomeLayout displayedHome;
    private HomeLayout.Start opening = HomeLayout.Start.FIRST;
    private FavoriteChecks checks;
    private SourceChecks sourceChecks;
    private FavoriteMenu favorites;
    private final RefreshClock clock = new RefreshClock(this, this::refreshCatalog);
    private TextView heading, source, genre, year, status, load, resume, libraryAction, notice;
    private LinearLayout filters;
    private String site = "", category = "", date = "";
    private boolean reset, firstResults, interacted, awaitingNetwork;
    private PlayerConnection connection;
    private final CardPress cardPress = new CardPress();
    private List<Show> raw = Collections.emptyList();
    private ShowGroups groups, arrivals;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        catalogueTasks = new CatalogueTasks(app.catalogue, this::runOnUiThread);
        updates = new UpdateController(this, state);
        feed = new Feed(app, library, this::render, added -> {
            if (library.refreshMinutes() > 0) checks.enqueue(added);
            else libraryChanged();
        });
        searchAssist = new SearchAssist(this, feed, state, this::search);
        favorites = new FavoriteMenu(this);
        historyMenu = new HistoryMenu(this, () -> {
            libraryChanged();
            (raw.isEmpty() ? tabs.get(Tab.HISTORY) : grid).requestFocus();
        });
        checks = new FavoriteChecks(this, this::libraryChanged);
        sourceChecks = new SourceChecks(this);
        LinearLayout screen = ui.screen();
        screen.addView(header(), FILL, ui.dp(61));
        spotlight = new Spotlight(this);
        screen.addView(spotlight, FILL, ui.dp(142));
        navigation = new ShowNavigation(this, feed, this::search, this::afterHide);
        shelves = new HomeShelves(this, this::openShelf,
                (row, item) -> spotlight.shelf(row, item, shelves.groups(row)), this::continueMenu);
        home = new HomeSettings(this, () -> {
            configureShelves();
            render();
        });
        configureShelves();
        screen.addView(shelves.view, FILL, WRAP);
        screen.addView(toolbar(), FILL, ui.dp(56));
        grid = new PosterGrid(this, item -> {
            if (!shelves.view.hasFocus()) spotlight.show(item, groups);
        }, this::openPoster, this::historyActions);
        FrameLayout results = new FrameLayout(this);
        results.addView(grid, FILL, FILL);
        notice = ui.text("", 17, MUTED, false);
        notice.setGravity(Gravity.CENTER);
        notice.setPadding(ui.dp(120), 0, ui.dp(120), ui.dp(24));
        results.addView(notice, FILL, FILL);
        screen.addView(results, new LinearLayout.LayoutParams(FILL,0,1));
        setContentView(screen);
        connection = new PlayerConnection(this, this::connectionChanged);
        settings = new SettingsMenu(this, updates, sourceChecks, home, grid::schedulePrefetch);
        countArrivals();
        open(state);
        // A change of language or mode recreates the screen under the open settings.
        int section = state == null ? 0 : state.getInt(SETTINGS);
        if (section != 0) settings.show(section);
        if (library.refreshMinutes() > 0) checks.refresh();
        // Android removes jobs on force-stop. Only restore a previously opted-in schedule.
        int interval = new EpisodeAlerts(this).minutes();
        if (interval > 0) EpisodeCheckJob.schedule(this, interval);
    }

    /** A mode or language change recreates the screen. Only a real launch uses the launch setting. */
    private void open(Bundle state) {
        String query = state == null ? getIntent().getStringExtra(SEARCH) : state.getString(SEARCH);
        Tab start;
        if (query != null && !query.isBlank() && query.length() <= MAX_QUERY) start = Tab.SEARCH;
        else if (state == null) {
            opening = displayedHome.start;
            start = startTab();
        } else {
            Tab saved = (Tab) state.getSerializable(TAB);
            start = saved == null || saved == Tab.SEARCH ? Tab.HOME : saved;
        }
        tabs.get(start).requestFocus();
        activate(start, start == Tab.SEARCH ? query.trim() : "");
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
        countArrivals();
        render();
    }

    /** Name the number of shows with new episodes where it is visible from every tab. */
    private void countArrivals() {
        arrivals = ShowGroups.arrivals(library);
        int count = arrivals.posters().size();
        String name = getString(R.string.favorites);
        TvUi.label(tabs.get(Tab.FAVORITES), count == 0 ? name : getString(R.string.tab_count, name, count));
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
        tab(nav, null, R.string.settings, () -> settings.show(0));
        return nav;
    }

    private void tab(LinearLayout nav, Tab section, int label, Runnable action) {
        if (ui.simple && section == Tab.HISTORY) {
            // History is nested under Favorites and shares its navigation focus.
            tabs.put(Tab.HISTORY, tabs.get(Tab.FAVORITES));
            return;
        }
        boolean simpleFavorites = ui.simple && section == Tab.FAVORITES;
        TextView link = ui.button(getString(label), action);
        ui.buttonColors(link, 0);
        if (section != null) tabs.put(section, link);
        // Keep Search after Favorites in both the visual and D-pad order.
        if (ui.simple && section == Tab.SEARCH) return;
        addLink(nav, link);
        if (simpleFavorites) addLink(nav, tabs.get(Tab.SEARCH));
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
                chooseHistory(R.string.resume, library.continuing(), show -> navigation.details(null, show, groups)));
        bar.addView(resume);
        libraryAction = ui.button("", () -> {
            if (ui.simple) activate(tab == Tab.HISTORY ? Tab.FAVORITES : Tab.HISTORY, "");
            else if (tab == Tab.HISTORY) chooseHistory(R.string.history_remove, library.history(), historyMenu::confirmOne);
            else favorites.open(() -> {
                reset = true;
                render();
                (raw.isEmpty() ? libraryAction : grid).requestFocus();
            }, checks::refresh, (show, snapshot) -> navigation.details(HomeLayout.Row.NEW, show, snapshot));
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
        sourceChecks.visibilityChanged();
        for (TextView link : tabs.values()) link.setSelected(link == tabs.get(tab));
        site = category = date = "";
        if (interacted) opening = HomeLayout.Start.FIRST;
        interacted = false;
        firstResults = reset = true;
        if (online()) {
            heading.setText(tab == Tab.HOME ? getString(R.string.show_latest) : getString(R.string.search_title, query));
            feed.start(query);
            if (onHomeScreen() && hasWindowFocus()) updates.homeFocused();
        } else {
            feed.cancel();
            heading.setText(tab == Tab.HISTORY ? R.string.history : R.string.favorites);
            render();
        }
    }

    private void refreshCatalog() {
        if (online()) feed.refresh();
        checks.refresh();
    }

    /** A TV often opens the app before Wi-Fi is ready. Load the empty catalogue once a route appears. */
    private void connectionChanged() {
        if (connection.link() == PlayerRecovery.Link.OFFLINE) awaitingNetwork = true;
        else if (awaitingNetwork && !feed.busy()) {
            awaitingNetwork = false;
            if (!online() || feed.readyCount() > 0) return;
            if (library.refreshMinutes() > 0) refreshCatalog();
            else feed.refresh();
        }
    }

    void render() {
        if (isFinishing() || isDestroyed()) return;
        boolean hadFocus = shelves.view.hasFocus();
        spotlight.shelves(shelves.update(onHomeScreen(), arrivals));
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

        Show focused = reset ? null : grid.selectedShow();
        catalogueTasks.cancel();
        if (!online() || raw.isEmpty()) {
            present(ShowGroups.of(raw, tab == Tab.HISTORY ? raw : library.history(),
                    tab == Tab.FAVORITES ? raw : library.favorites(), focused));
            return;
        }

        // Freeze the UI state before handing off. A later refresh or filter supersedes this job.
        List<Show> page = raw;
        Supplier<List<Show>> alternatives = feed.alternatives(page);
        Set<String> sites = feed.sites.keySet();
        String selected = site, genre = category, yearFilter = date;
        catalogueTasks.submit(() -> ShowGroups.catalogue(page, alternatives.get(),
                library.history(), library.favorites(), focused, sites, selected, genre, yearFilter), this::present);
    }

    private void present(ShowGroups ready) {
        if (isFinishing() || isDestroyed()) return;
        groups = ready;
        List<Show> items = groups.posters();
        grid.updateGroups(groups, arrivals, tab == Tab.HISTORY, reset || !interacted);
        reset = false;
        // Requests that started offline can fail after the route has returned.
        if (awaitingNetwork && !feed.busy()) grid.post(this::connectionChanged);
        TvUi.label(notice, items.isEmpty() ? getString(emptyMessage()) : "");
        if (items.isEmpty()) {
            if (!shelves.view.hasFocus()) spotlight.show(null, groups);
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

    String sourceLabel(Map<String, String> selected) {
        if (selected.size() == Sources.sites().size()) return getString(R.string.all_sources);
        if (selected.size() == 1) return selected.values().iterator().next();
        return getString(R.string.selected_sites, selected.size(), Sources.sites().size());
    }

    void chooseSource() {
        Set<String> current = library.enabledSources().keySet();
        SourcePicker.open(this, Sources.sites(), current, selected -> {
            boolean changed = !selected.equals(current);
            if (changed) library.selectSources(selected);
            reloadSources(changed);
        });
    }

    void reloadSources(boolean changed) {
        site = "";
        reset = true;
        if (changed) {
            shelves.invalidate();
            countArrivals();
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

    void refreshIntervalChanged(int minutes) {
        if (minutes == 0) {
            checks.clear();
            render();
        }
        clock.resume();
    }

    @Override protected void onRestart() {
        super.onRestart();
        if (new EpisodeAlerts(this).minutes() > 0) libraryChanged();
    }

    private void refreshPerformance() {
        if (isFinishing() || isDestroyed() || grid == null) return;
        spotlight.refreshPerformance();
        grid.refreshPerformance();
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (grid != null && PerformanceMode.pressure(level)) grid.post(this::refreshPerformance);
    }

    @Override protected void onStart() {
        super.onStart();
        connection.start();
        connectionChanged();
    }

    @Override protected void onStop() {
        connection.stop();
        super.onStop();
    }

    @Override protected void onResume() {
        super.onResume();
        refreshPerformance();
        sourceChecks.resume();
        checks.resume();
        clock.resume();
        updates.resume();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (sourceChecks != null) sourceChecks.visibilityChanged();
        if (focused && updates != null) updates.homeFocused();
    }

    @Override protected void onPause() {
        sourceChecks.pause();
        clock.pause();
        checks.pause();
        updates.pause();
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putSerializable(TAB, tab);
        state.putInt(SETTINGS, settings.shown());
        if (tab == Tab.SEARCH) state.putString(SEARCH, feed.query());
        searchAssist.save(state);
        updates.save(state);
        super.onSaveInstanceState(state);
    }

    @Override protected void onPointerDown() { interacted = true; }

    @Override protected void onInputModeChanged() {
        if (shelves != null) shelves.inputChanged();
    }

    @Override protected boolean handleKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (RemoteKeys.isConfirm(code)) {
            boolean poster = grid.hasFocus();
            if (poster && reset) return true;
            Show item = poster ? grid.selectedShow() : shelves.focusedContinuation();
            if (item != null) {
                interacted = true;
                String target = (poster ? tab.name() : "continue") + ":" + item.id();
                CardPress.Action action = cardPress.handle(e, target);
                if (action != CardPress.Action.NONE) {
                    boolean held = action == CardPress.Action.MENU;
                    if (!poster && held) continueMenu(item);
                    else if (!poster) openShelf(HomeLayout.Row.CONTINUE, item);
                    else if (held && tab == Tab.HISTORY) historyActions(item);
                    else openPoster(item);
                }
                return true;
            }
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
        } else if (e.getKeyCode() == KeyEvent.KEYCODE_DPAD_RIGHT && shelves.atEnd()) return true;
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

    // A tab or filter can change while the previous grid is still visible.
    private void openPoster(Show show) {
        if (!reset && groups != null) navigation.group(show, groups);
    }

    private void historyActions(Show show) {
        if (!reset && tab == Tab.HISTORY) historyMenu.open(show, groups, navigation);
    }

    private void continueMenu(Show show) {
        navigation.menu(show, shelves.groups(HomeLayout.Row.CONTINUE));
    }

    private void afterHide() {
        libraryChanged();
        if (!touchMode() && !shelves.focusContinue() && !shelves.move(1)) {
            if (raw.isEmpty() || !grid.requestFocus()) tabs.get(Tab.HOME).requestFocus();
        }
    }

    private void openShelf(HomeLayout.Row row, Show show) {
        navigation.shelf(row, show, shelves.groups(row), groups);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (BackupMenu.result(this, request, result, data)) return;
        if (searchAssist.handle(request, result, data)) return;
        shelves.invalidate();
        countArrivals();
        if (result == RESULT_OK && data != null && data.hasExtra(SEARCH)) {
            search(data.getStringExtra(SEARCH));
        } else {
            if (data != null && data.hasExtra("item")) {
                Show opened = DetailActivity.readItem(data);
                if (opened != null) feed.remember(opened);
            }
            render();
        }
    }

    @Override protected void onDestroy() {
        settings.close();
        updates.destroy();
        catalogueTasks.cancel();
        feed.cancel();
        super.onDestroy();
    }
}
