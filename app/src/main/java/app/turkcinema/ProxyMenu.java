package app.turkcinema;

import android.app.AlertDialog;
import android.widget.Toast;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Future;
import java.util.function.Consumer;

/** Keep edits and connection tests separate from the active network configuration. */
final class ProxyMenu {
    private static final List<ProxySettings.Type> TYPES = Arrays.asList(
            ProxySettings.Type.HTTP, ProxySettings.Type.HTTPS, ProxySettings.Type.SOCKS);
    private static final List<String> LABELS = Arrays.asList("HTTP (CONNECT)", "HTTPS (TLS)", "SOCKS5");
    private final MainActivity host;
    private final Runnable reload;
    private final ProxySettings saved;
    private ProxySettings.Type type;
    private String address = "";

    static void open(MainActivity host, Runnable reload) {
        new ProxyMenu(host, reload).show(0);
    }

    private ProxyMenu(MainActivity host, Runnable reload) {
        this.host = host;
        this.reload = reload;
        saved = host.library.proxy();
        if (saved.enabled()) select(saved);
        else type = ProxySettings.Type.HTTP;
    }

    private void select(ProxySettings value) {
        type = value.type;
        String url = value.url();
        address = url.substring(url.indexOf("://") + 3);
    }

    private String label(int name, String value) {
        return host.getString(R.string.pref_value, host.getString(name), value);
    }

    private void show(int focus) {
        if (host.isFinishing() || host.isDestroyed()) return;
        int selected = TYPES.indexOf(type);
        TvUi.Menu menu = host.ui.new Menu();
        menu.add(label(R.string.proxy_type, LABELS.get(selected)), row ->
                host.ui.choose(host.getString(R.string.proxy_type), LABELS, selected, index -> {
                    type = TYPES.get(index);
                    show(row);
                }).setOnCancelListener(d -> show(row)));
        menu.add(label(R.string.proxy_address, address.isEmpty() ? host.getString(R.string.proxy_empty) : address),
                this::edit);
        menu.add(host.getString(R.string.proxy_test), row -> withAddress(row, value -> test(value, row)));
        menu.add(host.getString(R.string.proxy_save), row -> withAddress(row, value -> confirm(value, row)));
        if (saved.enabled()) menu.add(host.getString(R.string.proxy_disable), row -> apply(ProxySettings.disabled()));
        menu.add(host.getString(R.string.input_cancel), row -> { });
        menu.show(label(R.string.proxy_title, host.getString(saved.enabled() ? R.string.on_label : R.string.proxy_off)), focus);
    }

    // A pasted scheme selects its own type. A bare address uses the type in the menu.
    private ProxySettings parse(String input) {
        String value = input.trim();
        return ProxySettings.parse(value.contains("://") ? value : type.name() + "://" + value);
    }

    private void edit(int row) {
        SearchKeyboard.proxy(host, address, input -> {
            ProxySettings next = parse(input);
            if (next == null) {
                // Never echo rejected input. It may contain private credentials.
                new AlertDialog.Builder(host).setTitle(R.string.proxy_address).setMessage(R.string.proxy_invalid)
                        .setPositiveButton(R.string.site_change, (d, w) -> edit(row))
                        .setNegativeButton(R.string.input_cancel, (d, w) -> show(row))
                        .setOnCancelListener(d -> show(row)).show();
                return;
            }
            select(next);
            show(row);
        }).setOnCancelListener(d -> show(row));
    }

    private void withAddress(int row, Consumer<ProxySettings> action) {
        ProxySettings selected = parse(address);
        if (selected == null) edit(row);
        else action.accept(selected);
    }

    private void test(ProxySettings selected, int row) {
        AlertDialog progress = new AlertDialog.Builder(host).setTitle(R.string.proxy_test)
                .setMessage(R.string.proxy_testing).setNegativeButton(R.string.input_cancel, null).show();
        progress.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
        Future<?> job = host.app.checkProxy(selected, ok -> {
            if (!progress.isShowing() || host.isFinishing() || host.isDestroyed()) return;
            progress.setMessage(host.getString(ok ? R.string.proxy_success : R.string.proxy_failure));
            progress.getButton(AlertDialog.BUTTON_NEGATIVE).setText(android.R.string.ok);
        });
        progress.setOnDismissListener(d -> {
            job.cancel(true);
            show(row);
        });
    }

    private void confirm(ProxySettings selected, int row) {
        String message = selected.url() + "\n\n" + host.getString(R.string.proxy_external_warning);
        if (!host.app.webProxy.supported()) message += "\n\n" + host.getString(R.string.proxy_web_unavailable);
        AlertDialog dialog = new AlertDialog.Builder(host).setTitle(R.string.proxy_title).setMessage(message)
                .setPositiveButton(R.string.proxy_save, (d, w) -> apply(selected))
                .setNegativeButton(R.string.input_cancel, (d, w) -> show(row))
                .setOnCancelListener(d -> show(row)).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).requestFocus();
    }

    private void apply(ProxySettings value) {
        host.app.useProxy(value);
        reload.run();
        Toast.makeText(host, value.enabled() ? R.string.proxy_enabled : R.string.proxy_disabled, Toast.LENGTH_SHORT).show();
    }
}
