package app.turkcinema;

import android.app.AlertDialog;
import app.turkcinema.Models.Show;
import java.util.Collections;
import java.util.List;

/** Hold the exact History snapshot until the viewer confirms a specific deletion. */
final class HistoryMenu {
    private final TvActivity host;
    private final Runnable removed;

    HistoryMenu(TvActivity host, Runnable removed) {
        this.host = host;
        this.removed = removed;
    }

    void open(Show show, ShowGroups history, ShowNavigation navigation) {
        List<Show> records = history.variants(show);
        TvUi.Menu menu = host.ui.new Menu();
        menu.add(host.getString(R.string.continue_details), ignored -> navigation.group(show, history));
        menu.add(host.getString(R.string.history_remove), ignored -> confirm(records));
        if (records.size() > 1) {
            menu.add(host.getString(R.string.history_one_source),
                    ignored -> GroupChooser.choose(host, show, history, this::confirmOne));
        }
        menu.show(show.title, 0);
    }

    void confirmOne(Show show) { confirm(Collections.singletonList(show)); }

    private void confirm(List<Show> records) {
        Show first = records.get(0);
        String message = records.size() == 1
                ? host.getString(R.string.history_confirm, first.title, ShowText.source(first))
                : host.getString(R.string.history_confirm_group, first.title, records.size());
        AlertDialog dialog = new AlertDialog.Builder(host)
                .setTitle(R.string.history_remove)
                .setMessage(message)
                .setNegativeButton(R.string.input_cancel, null)
                .setPositiveButton(R.string.history_delete, (d, which) -> {
                    for (Show item : records) host.library.removeHistory(item);
                    removed.run();
                }).show();
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }
}
