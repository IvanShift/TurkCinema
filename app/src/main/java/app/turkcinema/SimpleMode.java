package app.turkcinema;

import app.turkcinema.Models.Show;
import java.util.Set;

/** Temporary presentation rules. The personal layout and per-site progress remain untouched. */
final class SimpleMode {
    private SimpleMode() {}

    static HomeLayout layout(boolean enabled, HomeLayout personal) {
        if (!enabled) return personal;
        HomeLayout layout = new HomeLayout();
        layout.toggle(HomeLayout.Row.FAVORITES);
        return layout;
    }

    static float font(float sp) {
        return sp < 16 ? sp + 3 : sp < 23 ? sp + 2 : sp;
    }

    /** Return null to request a choice. Never use this for deletion or other library edits. */
    static Show source(ShowGroups groups, Show card, Set<String> enabled) {
        for (Show item : groups.variants(card)) {
            if (item.year.isEmpty() || !item.year.equals(card.year)) return null;
        }
        Show selected = groups.latest(card);
        if (selected == null) selected = groups.favorite(card);
        if (selected == null) selected = card;
        return enabled.contains(selected.source) ? selected : null;
    }
}
