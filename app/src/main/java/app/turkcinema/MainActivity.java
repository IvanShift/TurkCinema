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
import static app.turkcinema.TvUi.*;

/** Coordinates library navigation. Source URLs and parsing belong to the sources package. */
public final class MainActivity extends TvActivity {
    private enum Tab { HOME, SEARCH, FAVORITES, HISTORY }
    private final Map<Tab,TextView> tabs = new EnumMap<>(Tab.class);
    private Tab tab = Tab.HOME;
    private Feed feed;
    private UpdateController updates;
    private Spotlight spotlight;
    private PosterGrid grid;
    private TextView heading, source, genre, year, status, load, resume;
    private LinearLayout filters;
    private String site = "", category = "", date = "";
    private boolean reset, firstResults, interacted;
    private List<Show> raw = Collections.emptyList();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        updates = new UpdateController(this, state);
        feed = new Feed(app, library, this::render);
        LinearLayout screen = ui.screen();
        screen.addView(header(), FILL, ui.dp(61));
        spotlight = new Spotlight(this);
        screen.addView(spotlight, FILL, ui.dp(142));
        screen.addView(toolbar(), FILL, ui.dp(56));
        grid = new PosterGrid(this, item -> spotlight.show(item, ""), this::open);
        screen.addView(grid, new LinearLayout.LayoutParams(FILL,0,1));
        setContentView(screen);
        tabs.get(Tab.HOME).requestFocus();
        activate(Tab.HOME, "");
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
        tab(nav, Tab.SEARCH, R.string.search, () -> SearchKeyboard.open(this, feed.query(), this::search));
        tab(nav, Tab.FAVORITES, R.string.favorites, () -> activate(Tab.FAVORITES, ""));
        tab(nav, Tab.HISTORY, R.string.history, () -> activate(Tab.HISTORY, ""));
        tab(nav, null, R.string.settings, this::settings);
        return nav;
    }

    private void tab(LinearLayout nav, Tab section, int label, Runnable action) {
        TextView link = ui.button(getString(label), action);
        ui.buttonColors(link, 0);
        if (section != null) tabs.put(section, link);
        ui.gap(nav, 4);
        nav.addView(link);
    }

    private LinearLayout toolbar() {
        LinearLayout bar = ui.row();
        bar.setPadding(ui.dp(38),0,ui.dp(34),0);
        heading = ui.line("", 20, TEXT, true);
        bar.addView(heading, ui.weight());
        resume = ui.button(getString(R.string.resume), this::continueWatching);
        bar.addView(resume);
        filters = ui.row();
        bar.addView(filters);
        source = control(this::chooseSource);
        genre = control(() -> chooseFacet(R.string.genre, R.string.all_genres,
                Catalog.genres(raw), category, value -> category = value));
        year = control(() -> chooseFacet(R.string.year, R.string.all_years,
                Catalog.years(raw), date, value -> date = value));
        status = control(this::sourceStatus);
        load = control(() -> {
            if (feed.busy()) return;
            if (!feed.canLoad()) feed.start(feed.query());
            else feed.more();
        });
        return bar;
    }

    private TextView control(Runnable action) {
        ui.gap(filters, 7);
        TextView button = ui.button("", action);
        button.setTextSize(14);
        button.setMaxWidth(ui.dp(146));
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
        for (Tab key : tabs.keySet()) tabs.get(key).setSelected(key == tab);
        site = category = date = "";
        interacted = false;
        firstResults = reset = true;
        if (online()) {
            heading.setText(tab == Tab.HOME ? getString(R.string.show_latest) : getString(R.string.search_title, query));
            feed.start(query);
            if (onHomeScreen() && hasWindowFocus()) updates.homeFocused();
        } else {
            feed.cancel();
            heading.setText(tabs.get(tab).getText());
            render();
        }
    }

    private void render() {
        if (isFinishing() || isDestroyed()) return;
        filters.setVisibility(online() ? View.VISIBLE : View.GONE);
        resume.setVisibility(tab == Tab.HOME && !library.continuing().isEmpty() ? View.VISIBLE : View.GONE);
        if (online()) {
            raw = feed.items();
            source.setText(getString(R.string.dropdown, site.isEmpty() ? sourceLabel(feed.sites) : feed.sites.get(site)));
            genre.setText(getString(R.string.dropdown, category.isEmpty() ? getString(R.string.genre)
                    : Catalog.genreLabel(category, library.language())));
            year.setText(getString(R.string.dropdown, date.isEmpty() ? getString(R.string.year) : date));
            status.setText(getString(R.string.status, feed.readyCount(), feed.sites.size()));
            int action = !feed.canLoad() ? R.string.refresh : feed.readyCount() > 0 ? R.string.more : R.string.retry;
            load.setText(feed.busy() ? "…" : getString(action));
            boolean cached = site.isEmpty() ? feed.readyCount() == 0 && !raw.isEmpty() : feed.cached(site);
            if (tab == Tab.HOME) heading.setText(cached && !feed.busy() ? R.string.cached : R.string.show_latest);
        } else raw = tab == Tab.HISTORY ? library.history() : library.favorites();

        List<Show> items = Catalog.filter(raw, site, category, date);
        grid.update(items, tab == Tab.HISTORY, reset || !interacted);
        reset = false;
        if (items.isEmpty()) {
            spotlight.show(null, getString(emptyMessage()));
            if (getCurrentFocus() == null || grid.hasFocus()) tabs.get(tab).requestFocus();
        } else if (firstResults) {
            firstResults = false;
            if (!interacted) grid.requestFocus();
        }
    }

    private int emptyMessage() {
        if (tab == Tab.FAVORITES) return R.string.no_favorites;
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
            if (!online()) return;
            site = "";
            reset = true;
            if (changed) feed.start(feed.query());
            else render();
        });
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
            if (index == sites.size()) feed.start(feed.query());
            else {
                site = sites.get(index);
                reset = true;
                render();
            }
        });
    }

    private void continueWatching() {
        List<Show> items = library.continuing();
        if (items.size() == 1) { open(items.get(0)); return; }
        List<String> titles = new ArrayList<>();
        for (Show item : items) {
            Library.Record last = library.last(item);
            titles.add(item.title + "  ·  " + ShowText.source(item) + "\n" + ShowText.progress(this, last));
        }
        ui.choose(getString(R.string.resume), titles, 0, index -> open(items.get(index)));
    }

    private String settingLabel(int label, String value) {
        return getString(R.string.pref_value, getString(label), value);
    }

    private String toggleLabel(int label, boolean enabled) {
        return settingLabel(label, getString(enabled ? R.string.on_label : R.string.off_label));
    }

    private void settings() {
        settings(-1);
    }

    private void settings(int focused) {
        String language = "ru".equals(library.language()) ? "Русский" : "English";
        PlayerPreferences preferences = new PlayerPreferences(this);
        Map<String,String> players = preferences.options();
        String current = preferences.preferred();
        List<String> choices = Arrays.asList(settingLabel(R.string.language, language),
                toggleLabel(R.string.autoplay, library.autoplay()),
                settingLabel(R.string.pref_player, players.getOrDefault(current, getString(R.string.unavailable))),
                toggleLabel(R.string.pref_skip_ads, preferences.skipAds()),
                getString(R.string.update_check),
                toggleLabel(R.string.update_automatic, library.automaticChecks()),
                getString(R.string.update_changes),
                settingLabel(R.string.sources, sourceLabel(library.enabledSources())),
                getString(R.string.controls));
        ui.choose(getString(R.string.settings_version, BuildConfig.VERSION_NAME), choices, focused, index -> {
            if (index == 0) {
                ui.choose(getString(R.string.language),Arrays.asList("Русский","English"),
                        "ru".equals(library.language()) ? 0 : 1, selected -> {
                    library.language(selected == 0 ? "ru" : "en");
                    recreate();
                });
            } else if (index == 1) {
                library.toggleAutoplay();
                settings(index);
            } else if (index == 2) {
                List<String> ids = new ArrayList<>(players.keySet());
                ui.choose(getString(R.string.pref_player), new ArrayList<>(players.values()),
                        ids.indexOf(current), selected -> {
                    preferences.select(ids.get(selected));
                    settings(index);
                });
            } else if (index == 3) {
                preferences.toggleSkipAds();
                settings(index);
            } else if (index == 4) {
                updates.checkNow();
            } else if (index == 5) {
                library.toggleChecks();
                updates.onPreferenceChanged();
                settings(index);
            } else if (index == 6) {
                updates.showInstalledNotes();
            } else if (index == 7) {
                chooseSource();
            } else new AlertDialog.Builder(this).setTitle(R.string.controls).setMessage(R.string.help_text)
                    .setPositiveButton(android.R.string.ok,null).show();
        });
    }

    @Override protected void onResume() {
        super.onResume();
        updates.resume();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && updates != null) updates.homeFocused();
    }

    @Override protected void onPause() {
        updates.pause();
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        updates.save(state);
        super.onSaveInstanceState(state);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN) interacted = true;
        if (grid.hasFocus() && e.getAction() == KeyEvent.ACTION_DOWN
                && e.getKeyCode() == KeyEvent.KEYCODE_DPAD_UP && grid.getSelectedItemPosition() < grid.getNumColumns()) {
            (online() ? source : tabs.get(tab)).requestFocus();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override public void onBackPressed() {
        if (grid.hasFocus() || filters.hasFocus() || resume.hasFocus()) tabs.get(tab).requestFocus();
        else if (tab != Tab.HOME) {
            tabs.get(Tab.HOME).requestFocus();
            activate(Tab.HOME, "");
        } else super.onBackPressed();
    }

    @SuppressWarnings("deprecation")
    private void open(Show show) {
        startActivityForResult(DetailActivity.intent(this, show), 1);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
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
        feed.cancel();
        super.onDestroy();
    }
}
