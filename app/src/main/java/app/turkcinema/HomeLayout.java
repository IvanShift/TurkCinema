package app.turkcinema;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

/** Compact shelves above the catalogue. Classic mode keeps custom row preferences intact. */
final class HomeLayout {
    enum Row { CONTINUE, NEW, FAVORITES }
    enum Start { FIRST, LAST, LATEST, FAVORITES, HISTORY }

    private final EnumSet<Row> hidden = EnumSet.noneOf(Row.class);
    final List<Row> order = new ArrayList<>(Arrays.asList(Row.values()));
    boolean classic;
    Start start = Start.FIRST;

    List<Row> visible() {
        if (classic) return Collections.singletonList(Row.NEW);
        List<Row> visible = new ArrayList<>(order);
        visible.removeAll(hidden);
        return visible;
    }

    void move(Row row, int delta) {
        int from = order.indexOf(row);
        int to = from + delta;
        if (to >= 0 && to < order.size()) Collections.swap(order, from, to);
    }

    void toggle(Row row) {
        if (!hidden.add(row)) hidden.remove(row);
    }

    /** Persist named options in row order so reordering enum constants is harmless. */
    String encode() {
        StringBuilder out = new StringBuilder(start.name()).append(classic ? ",classic" : ",rows");
        for (Row row : order) out.append(',').append(hidden.contains(row) ? "-" : "").append(row.name());
        return out.toString();
    }

    static HomeLayout read(String encoded) {
        HomeLayout layout = new HomeLayout();
        if (encoded.isEmpty()) return layout;
        String[] parts = encoded.split(",");
        if (parts.length < 2) return layout;
        try {
            layout.start = Start.valueOf(parts[0]);
            layout.classic = "classic".equals(parts[1]);
            layout.order.clear();
            for (int i = 2; i < parts.length; i++) {
                boolean hidden = parts[i].startsWith("-");
                Row row = Row.valueOf(hidden ? parts[i].substring(1) : parts[i]);
                if (!layout.order.contains(row)) layout.order.add(row);
                if (hidden) layout.hidden.add(row);
            }
            for (Row row : Row.values()) if (!layout.order.contains(row)) layout.order.add(row);
            return layout;
        } catch (IllegalArgumentException invalid) {
            return new HomeLayout();
        }
    }
}
