package app.turkcinema;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

import static app.turkcinema.HomeLayout.Row;
import static app.turkcinema.HomeLayout.Start;

/** Changes to shelf visibility and ordering are immediate. The start section applies next launch. */
final class HomeSettings {
    private static final String KEY = "homeLayout";
    private final TvActivity host;
    private final SharedPreferences prefs;
    private final Runnable changed;
    final HomeLayout layout;

    HomeSettings(TvActivity host, Runnable changed) {
        this.host = host;
        this.changed = changed;
        prefs = host.getSharedPreferences(Library.SETTINGS, Context.MODE_PRIVATE);
        Object stored = prefs.getAll().get(KEY);
        layout = HomeLayout.read(stored instanceof String ? (String) stored : "");
    }

    static int label(Row row) {
        return switch (row) {
            case CONTINUE -> R.string.home_continue;
            case NEW -> R.string.episode_updates;
            case FAVORITES -> R.string.favorites;
        };
    }

    private int startLabel(Start start) {
        return switch (start) {
            case FIRST -> R.string.home_first;
            case LAST -> R.string.home_last;
            case LATEST -> R.string.show_latest;
            case FAVORITES -> R.string.favorites;
            case HISTORY -> R.string.history;
        };
    }

    private String value(int title, int option) {
        return host.getString(R.string.pref_value, host.getString(title).replace('\n', ' '), host.getString(option));
    }

    private void apply(int index) {
        prefs.edit().putString(KEY, layout.encode()).apply();
        changed.run();
        show(index);
    }

    void show(int focused) {
        TvUi.Menu menu = host.ui.new Menu();
        menu.add(value(R.string.home_appearance, layout.classic ? R.string.home_classic : R.string.home_rows),
                index -> {
                    layout.classic = !layout.classic;
                    apply(index);
                });
        menu.add(value(R.string.home_start, startLabel(layout.start)), index -> {
            List<String> choices = new ArrayList<>();
            for (Start start : Start.values()) choices.add(host.getString(startLabel(start)));
            host.ui.choose(host.getString(R.string.home_start), choices, layout.start.ordinal(), selection -> {
                layout.start = Start.values()[selection];
                apply(index);
            });
        });
        if (!layout.classic) {
            for (Row row : layout.order) {
                boolean shown = layout.visible().contains(row);
                menu.add(value(label(row), shown ? R.string.on_label : R.string.off_label),
                        index -> customize(row, shown, index));
            }
        }
        if (PlayNext.supported(host)) {
            boolean shown = host.library.tvContinue();
            menu.add(value(R.string.home_tv_continue, shown ? R.string.on_label : R.string.off_label), index -> {
                host.library.toggleTvContinue();
                PlayNext.sync(host.app);
                show(index);
            });
        }
        menu.show(host.getString(R.string.home_settings), focused);
    }

    private void customize(Row row, boolean visible, int index) {
        TvUi.Menu menu = host.ui.new Menu();
        menu.add(host.getString(visible ? R.string.home_hide : R.string.home_show), ignored -> {
            layout.toggle(row);
            apply(index);
        });
        if (layout.order.indexOf(row) > 0)
            menu.add(host.getString(R.string.home_up), ignored -> {
                layout.move(row, -1);
                apply(index - 1);
            });
        if (layout.order.indexOf(row) < layout.order.size() - 1)
            menu.add(host.getString(R.string.home_down), ignored -> {
                layout.move(row, 1);
                apply(index + 1);
            });
        menu.show(host.getString(label(row)).replace('\n', ' '), 0);
    }
}
