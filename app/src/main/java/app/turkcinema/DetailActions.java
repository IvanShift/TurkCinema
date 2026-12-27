package app.turkcinema;

import android.app.AlertDialog;
import android.widget.TextView;
import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Bind the favorite button and build the per-show menus from the current source selection. */
final class DetailActions {
    private final DetailActivity host;
    private final DetailPlaylist playlist;
    private final FavoriteMenu favorites;
    private LinkedFavorites linked;

    DetailActions(DetailActivity host, DetailPlaylist playlist) {
        this.host = host;
        this.playlist = playlist;
        favorites = new FavoriteMenu(host);
    }

    void bind(Show item, TextView star) {
        Set<String> enabled = host.library.enabledSources().keySet();
        List<Show> candidates = ShowVariants.read(host.getIntent(), item, host.app.sources, enabled);
        linked = LinkedFavorites.of(host.library, item, candidates, enabled);
        star.setText(favorites.heart(linked));
        star.setSelected(linked.all());
    }

    void toggleFavorite() {
        favorites.toggle(linked, host::favoritesChanged);
    }

    void open(Show item, int cursor) {
        DetailSelection selection = playlist.selection();
        LinkedFavorites snapshot = linked;
        TvUi.Menu menu = host.ui.new Menu();
        sourceActions(menu, snapshot, item, selection);
        if (host.library.favorite(item)) {
            String label = host.getString(R.string.favorite_move);
            if (snapshot.items.size() > 1) label += " · " + ShowText.source(item);
            menu.add(label, ignored -> favorites.move(item, host::updateHeader));
        } else if (snapshot.items.size() == 1) menu.add(host.getString(R.string.mark), ignored -> toggleFavorite());
        EpisodeAlertMenu.favorite(host, menu, snapshot.saved());
        List<Episode> confirmed = playlist.confirmed();
        if (!confirmed.isEmpty()) {
            menu.add(host.getString(R.string.watched_episode), ignored -> {
                List<String> labels = new ArrayList<>();
                for (Episode e : confirmed) labels.add(host.getString(R.string.episode, e.number)
                        + (host.library.watched(item, e) ? "  ✓" : ""));
                int selected = confirmed.indexOf(selection.episodeAt(cursor));
                host.ui.choose(host.getString(R.string.watched_episode), labels, Math.max(0, selected),
                        index -> confirmWatched(confirmed.get(index), false));
            });
            menu.add(host.getString(R.string.watched_season), ignored -> confirmWatched(confirmed.get(0), true));
        }
        menu.show(item.title, 0);
    }

    private void sourceActions(TvUi.Menu menu, LinkedFavorites snapshot, Show item, DetailSelection selection) {
        if (snapshot.items.size() == 1) return;
        if (!snapshot.all()) menu.add(host.getString(R.string.variant_follow, snapshot.items.size()),
                ignored -> favorites.toggle(snapshot, host::favoritesChanged));
        menu.add(host.getString(R.string.favorite_sites),
                ignored -> favorites.sources(snapshot, host::favoritesChanged));
        if (selection == null) return;
        Details target = selection.details;
        for (Show other : snapshot.items) {
            if (other.id().equals(item.id())) continue;
            Library.Record saved = host.library.last(other);
            int index = host.library.transferIndex(target, saved);
            if (index < 0) continue;
            String from = ShowText.source(other) + " · " + ShowText.progress(host, saved);
            menu.add(host.getString(R.string.variant_resume, from), ignored ->
                    new AlertDialog.Builder(host).setTitle(item.title)
                            .setMessage(host.getString(R.string.variant_warning, from, ShowText.source(item)))
                            .setNegativeButton(R.string.input_cancel, null)
                            .setPositiveButton(android.R.string.ok,
                                    (d, which) -> host.playFrom(target, index, saved.position)).show());
        }
    }

    void confirmWatched(Episode target, boolean season) {
        Details snapshot = playlist.selection().details;
        String label = season ? host.getString(R.string.season, target.season)
                : host.getString(R.string.short_episode, target.season, target.number);
        AlertDialog dialog = new AlertDialog.Builder(host).setTitle(snapshot.show.title + " · " + label)
                .setMessage(season ? R.string.watched_confirm_season : R.string.watched_confirm_episode)
                .setNegativeButton(R.string.input_cancel, null)
                .setPositiveButton(android.R.string.ok, (d, which) -> {
                    host.library.markWatched(snapshot, target, season);
                    host.watched();
                }).show();
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }
}
