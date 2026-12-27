package app.turkcinema;

import app.turkcinema.Models.Show;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiConsumer;

/** Favorites stay starred when moved between lists. The first filter includes all of them. */
final class FavoriteMenu {
    private final TvActivity host;
    private final Library library;
    private final List<String> groups, orders;

    FavoriteMenu(TvActivity host) {
        this.host = host;
        library = host.library;
        groups = Arrays.asList(host.getResources().getStringArray(R.array.favorite_groups));
        orders = Arrays.asList(host.getResources().getStringArray(R.array.favorite_orders));
    }

    String current() { return groups.get(library.favoriteFilter().ordinal()); }

    void open(Runnable changed, Runnable refresh, BiConsumer<Show, ShowGroups> openLatest) {
        TvUi.Menu menu = host.ui.new Menu();
        String filter = host.getString(R.string.favorite_filter);
        String sort = host.getString(R.string.favorite_order);
        String move = host.getString(R.string.favorite_move);
        int currentOrder = library.favoriteOrder().ordinal();
        menu.add(filter + " · " + current(), ignored -> host.ui.choose(filter, groups,
                library.favoriteFilter().ordinal(), index -> {
                    library.filterFavorites(FavoriteLists.Group.values()[index]);
                    changed.run();
                }));
        menu.add(sort + " · " + orders.get(currentOrder), ignored -> host.ui.choose(sort, orders,
                currentOrder, index -> {
                    library.orderFavorites(FavoriteLists.Sort.values()[index]);
                    changed.run();
                }));
        List<Show> all = library.favorites();
        List<Show> arrivals = FavoriteLists.arrivals(library, all, library.enabledSources().keySet());
        if (!arrivals.isEmpty()) {
            ShowGroups pending = ShowGroups.of(arrivals, library.continuing(), all, null);
            List<Show> shows = pending.posters();
            String title = host.getString(R.string.alert_count, shows.size());
            menu.add(title, ignored -> {
                List<String> labels = new ArrayList<>();
                for (Show item : shows) labels.add(item.title + " · " + ShowText.source(item));
                host.ui.choose(title, labels, 0, i -> openLatest.accept(shows.get(i), pending));
            });
        }
        if (!all.isEmpty()) menu.add(move, ignored -> {
            List<String> labels = new ArrayList<>();
            for (Show item : all) labels.add(item.title + " · " + ShowText.source(item)
                    + "\n" + groups.get(library.category(item).ordinal()));
            host.ui.choose(move, labels, 0, i -> move(all.get(i), changed));
        });
        menu.add(host.getString(R.string.refresh), ignored -> refresh.run());
        menu.show(host.getString(R.string.favorite_actions), 0);
    }

    void move(Show item, Runnable changed) {
        host.ui.choose(item.title, groups.subList(1, groups.size()), library.category(item).ordinal() - 1,
                index -> {
                    library.classify(item, FavoriteLists.Group.values()[index + 1]);
                    changed.run();
                });
    }
}
