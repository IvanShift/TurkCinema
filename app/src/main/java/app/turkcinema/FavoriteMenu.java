package app.turkcinema;

import android.app.AlertDialog;
import app.turkcinema.Models.Show;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

    String heart(LinkedFavorites links) {
        int count = links.items.size(), selected = links.selected().size();
        if (count == 1) return host.getString(selected == 1 ? R.string.marked : R.string.mark);
        if (selected > 0 && selected < count)
            return host.getString(R.string.favorite_partial, selected, count);
        return host.getString(selected == count ? R.string.favorite_all : R.string.favorite_add_all, count);
    }

    void toggle(LinkedFavorites links, Runnable changed) {
        Runnable action = () -> edit(links, links::toggle, changed);
        if (links.items.size() == 1 || !links.all()) {
            action.run();
            return;
        }
        AlertDialog dialog = new AlertDialog.Builder(host)
                .setTitle(links.items.get(0).title)
                .setMessage(host.getString(R.string.favorite_remove_all, links.items.size()))
                .setNegativeButton(R.string.input_cancel, null)
                .setPositiveButton(android.R.string.ok, (d, which) -> action.run()).show();
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }

    void sources(LinkedFavorites links, Runnable changed) {
        Map<String, String> names = new LinkedHashMap<>();
        for (Show item : links.items) names.put(item.source, ShowText.source(item));
        SourcePicker.open(host, R.string.favorite_sites, names, links.selected(), true,
                selected -> edit(links, () -> links.apply(selected), changed));
    }

    private void edit(LinkedFavorites links, Runnable action, Runnable changed) {
        List<Show> before = links.saved();
        action.run();
        for (Show item : before)
            if (!library.favorite(item)) EpisodeNotifications.dismiss(host, item);
        List<Show> added = links.saved();
        added.removeAll(before);
        new EpisodeAlerts(host).inherit(before, added);
        changed.run();
        if (before.isEmpty() && !added.isEmpty()) EpisodeAlertMenu.offer(host);
    }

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
        ShowGroups pending = ShowGroups.arrivals(library);
        List<Show> shows = pending.posters();
        if (!shows.isEmpty()) {
            String title = host.getString(R.string.alert_count, shows.size());
            menu.add(title, ignored -> {
                List<String> labels = new ArrayList<>();
                for (Show item : shows) labels.add(item.title + "\n" + ShowText.shortArrivals(host,
                        library.newEpisodes(item, pending.variants(item))) + "  ·  " + ShowText.source(item));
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
