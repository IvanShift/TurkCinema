package app.turkcinema;

import app.turkcinema.Models.Show;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Snapshot all choices before opening a dialog. Later network responses cannot change its selection. */
final class GroupChooser {
    private GroupChooser() {}

    static void choose(TvActivity host, Show card, ShowGroups groups, Consumer<Show> action) {
        choose(host, card, groups, action, null);
    }

    static void choose(TvActivity host, Show card, ShowGroups groups, Consumer<Show> action, Runnable search) {
        List<Show> variants = groups.variants(card);
        if (variants.size() < 2 && search == null) {
            action.accept(card);
            return;
        }
        List<String> labels = new ArrayList<>();
        Show latest = groups.latest(card);
        int selected = 0;
        for (Show item : variants) {
            String label = ShowText.source(item);
            if (!item.year.isEmpty()) label += "  ·  " + item.year;
            if (host.library.favorite(item)) label += "  ♥";
            if (item == latest) {
                selected = labels.size();
                label += "  ·  " + host.getString(R.string.variant_last);
            } else if (latest == null && item.id().equals(card.id())) selected = labels.size();
            Library.Record record = host.library.last(item);
            if (record != null) label += "\n" + ShowText.progress(host, record);
            labels.add(label);
        }
        if (search != null) labels.add(host.getString(R.string.other_sites));
        host.ui.choose(host.getString(R.string.variant_choose, card.title), labels, selected, index -> {
            if (index < variants.size()) action.accept(variants.get(index));
            else if (search != null) search.run();
        });
    }
}
