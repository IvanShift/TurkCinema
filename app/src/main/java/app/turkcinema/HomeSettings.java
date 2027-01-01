package app.turkcinema;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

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

    private String name(Row row) { return host.getString(label(row)).replace('\n', ' '); }

    private void apply() {
        prefs.edit().putString(KEY, layout.encode()).apply();
        changed.run();
    }

    void fill(TvUi.Menu menu, IntConsumer follow) {
        if (host.ui.simple) addSimple(menu);
        else arrange(menu, follow);
        if (PlayNext.supported(host)) menu.toggle(R.string.home_tv_continue, host.library.tvContinue(), () -> {
            host.library.toggleTvContinue();
            PlayNext.sync(host.app);
        });
    }

    /** Simple mode has one arrangement. Without this line the saved choice would look ignored. */
    private void addSimple(TvUi.Menu menu) {
        menu.add(host.getString(R.string.home_appearance), host.getString(R.string.home_rows),
                ignored -> new AlertDialog.Builder(host).setTitle(R.string.simple_mode)
                        .setMessage(R.string.home_simple)
                        .setPositiveButton(android.R.string.ok, null).show());
    }

    /** A moved row takes the highlight along. */
    private void arrange(TvUi.Menu menu, IntConsumer follow) {
        menu.add(host.getString(R.string.home_appearance),
                host.getString(layout.classic ? R.string.home_classic : R.string.home_rows), ignored -> {
                    layout.classic = !layout.classic;
                    apply();
                });
        menu.add(host.getString(R.string.home_start), host.getString(startLabel(layout.start)), ignored -> {
            List<String> choices = new ArrayList<>();
            for (Start start : Start.values()) choices.add(host.getString(startLabel(start)));
            host.ui.choose(host.getString(R.string.home_start), choices, layout.start.ordinal(), selection -> {
                layout.start = Start.values()[selection];
                apply();
            });
        });
        if (layout.classic) return;
        for (Row row : layout.order) {
            boolean shown = layout.visible().contains(row);
            menu.add(name(row), host.getString(shown ? R.string.on_label : R.string.off_label),
                    index -> customize(row, shown, step -> follow.accept(index + step)));
        }
    }

    private void customize(Row row, boolean visible, IntConsumer moved) {
        TvUi.Menu menu = host.ui.new Menu();
        menu.add(host.getString(visible ? R.string.home_hide : R.string.home_show), ignored -> {
            layout.toggle(row);
            apply();
        });
        for (int step : new int[]{-1, 1}) {
            int place = layout.order.indexOf(row) + step;
            if (place < 0 || place >= layout.order.size()) continue;
            menu.add(host.getString(step < 0 ? R.string.home_up : R.string.home_down), ignored -> {
                layout.move(row, step);
                moved.accept(step);
                apply();
            });
        }
        menu.show(name(row), 0);
    }
}
