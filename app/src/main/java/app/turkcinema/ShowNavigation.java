package app.turkcinema;

import android.content.Intent;
import android.widget.Toast;

import app.turkcinema.HomeLayout.Row;
import app.turkcinema.Models.Show;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Navigation and explicit user actions for catalogue cards and home shelves. */
final class ShowNavigation {
    private final TvActivity host;
    private final Feed feed;
    private final Consumer<String> search;
    private final Runnable hidden;

    ShowNavigation(TvActivity host, Feed feed, Consumer<String> search, Runnable hidden) {
        this.host = host;
        this.feed = feed;
        this.search = search;
        this.hidden = hidden;
    }

    void group(Show show, ShowGroups snapshot) {
        Show preferred = host.ui.simple
                ? SimpleMode.source(snapshot, show, host.library.enabledSources().keySet()) : null;
        if (preferred != null) details(null, preferred, snapshot);
        else GroupChooser.choose(host, show, snapshot, selected -> details(null, selected, snapshot));
    }

    void shelf(Row row, Show show, ShowGroups shelf, ShowGroups catalogue) {
        // The catalogue may have other sources that have never been watched.
        ShowGroups options = catalogue != null && (shelf == null
                || catalogue.variants(show).size() > shelf.variants(show).size()) ? catalogue : shelf;
        if (row == Row.FAVORITES && options != null) group(show, options);
        else details(row, show, options);
    }

    /** Source selection can use known alternatives. Hiding always targets just the visible card. */
    void menu(Show show, ShowGroups shelf, List<Show> catalogue) {
        Library library = host.library;
        Library.Record last = library.last(show);
        if (last == null || shelf == null) return;
        Set<String> enabled = library.enabledSources().keySet();
        List<Show> variants = shelf.variants(show);
        ShowGroups options = sources(show, catalogue, library.history(), library.favorites(), enabled);
        TvUi.Menu menu = host.ui.new Menu();
        menu.add(host.getString(R.string.continue_details), ignored -> details(null, show, options));
        menu.add(host.getString(R.string.continue_replay, last.number),
                ignored -> launch(Row.CONTINUE, show, options, true));
        menu.add(host.getString(R.string.continue_source), ignored -> {
            Runnable find = () -> search.accept(show.title);
            if (enabled.contains(show.source))
                GroupChooser.choose(host, show, options, selected -> details(null, selected, options), find);
            else find.run();
        });
        menu.add(host.getString(R.string.continue_hide), ignored -> {
            library.hideContinuing(variants);
            hidden.run();
            Toast.makeText(host, R.string.continue_hidden, Toast.LENGTH_SHORT).show();
        });
        menu.show(show.title, -1);
    }

    static ShowGroups sources(Show show, List<Show> catalogue, List<Show> history, List<Show> favorites,
                              Set<String> enabled) {
        List<Show> known = SearchIndex.combine(enabled, catalogue, history, favorites);
        return ShowGroups.of(known, history, favorites, show);
    }

    void details(Row row, Show show, ShowGroups snapshot) {
        launch(row, show, snapshot, false);
    }

    @SuppressWarnings("deprecation")
    private void launch(Row row, Show show, ShowGroups snapshot, boolean replay) {
        Intent intent = DetailActivity.intent(host, show);
        // Catalogue tiles already carry the exact provider set, including the active filters.
        // Personal shelves may still need additional sources for their detail actions.
        Set<String> active = host.library.enabledSources().keySet();
        if (active.contains(show.source) && (snapshot == null || (!snapshot.catalogueCard(show) && !snapshot.covers(show, active)))) {
            List<Show> pages = feed.known(active);
            if (snapshot != null) pages = SearchIndex.combine(active, snapshot.variants(show), pages);
            snapshot = sources(show, pages, host.library.history(), host.library.favorites(), active);
        }
        if (snapshot != null) ShowVariants.put(intent, show, snapshot);
        if (row == Row.NEW) intent.putExtra("latest", true);
        if (row == Row.CONTINUE) intent.putExtra("continue", true);
        if (replay) intent.putExtra("replay", true);
        host.startActivityForResult(intent, 1);
    }
}
