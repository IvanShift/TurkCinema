package app.turkcinema;

import android.app.AlertDialog;

import app.turkcinema.sources.Sources;
import java.util.ArrayList;
import java.util.List;

/** Use the same keyboard on TV boxes with no system input method and on touchscreens. */
final class SourceAddresses {
    private final TvActivity host;
    private final Runnable reload;

    private SourceAddresses(TvActivity host, Runnable reload) {
        this.host = host;
        this.reload = reload;
    }

    static void open(TvActivity host, Runnable reload) {
        new SourceAddresses(host, reload).list(0);
    }

    private void list(int selected) {
        List<String> ids = new ArrayList<>(Sources.sites().keySet());
        List<String> labels = new ArrayList<>();
        for (String id : ids) {
            labels.add(Sources.name(id) + "   ·   " + host.app.sources.address(id));
        }
        host.ui.choose(host.getString(R.string.site_addresses), labels, selected,
                index -> edit(ids.get(index), index));
    }

    private void edit(String id, int index) {
        String current = host.app.sources.address(id), standard = host.app.lists.standard(id);
        AlertDialog.Builder dialog = new AlertDialog.Builder(host)
                .setTitle(Sources.name(id))
                .setMessage(host.getString(R.string.site_explain, current, standard))
                .setPositiveButton(R.string.site_change, (d, w) -> keyboard(id, index, current))
                .setNegativeButton(R.string.input_cancel, (d, w) -> list(index));
        if (!standard.equals(current)) {
            // A published list can change the default while this dialog is open.
            dialog.setNeutralButton(R.string.site_default, (d, w) -> save(id, index, host.app.lists.standard(id)));
        }
        showEditor(dialog);
    }

    private static void showEditor(AlertDialog.Builder builder) {
        AlertDialog dialog = builder.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).requestFocus();
    }

    private void keyboard(String id, int index, String current) {
        SearchKeyboard.address(host, current, input -> {
            String next = Sources.normalizeAddress(input);
            if (next == null || !host.app.sources.acceptsAddress(id, next)) {
                showEditor(new AlertDialog.Builder(host).setTitle(Sources.name(id)).setMessage(R.string.site_invalid)
                        .setPositiveButton(R.string.site_change, (d, w) -> keyboard(id, index, input))
                        .setNegativeButton(R.string.input_cancel, (d, w) -> list(index)));
                return;
            }
            // Saving without an edit is not a choice of this address.
            if (next.equals(current)) list(index);
            else save(id, index, next);
        });
    }

    private void save(String id, int index, String domain) {
        if (!domain.equals(host.app.sources.address(id))) {
            host.library.sourceAddress(id, domain, host.app.lists.standard(id));
            host.app.configureSources(host.library);
            reload.run();
        }
        list(index);
    }
}
