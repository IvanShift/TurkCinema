package app.turkcinema;

import android.app.AlertDialog;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import app.turkcinema.updates.Release;
import app.turkcinema.updates.ReleaseNotes;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static app.turkcinema.TvUi.*;

/** One remote-friendly reader for GitHub update offers and the installed release. */
final class ReleaseDialog {
    private ReleaseDialog() {}

    static AlertDialog offer(MainActivity host, Release release, Runnable accept, Runnable later) {
        String title = host.getString(R.string.update_available, release.version);
        String info = host.getString(R.string.update_offer, BuildConfig.VERSION_NAME,
                release.size / (1024.0 * 1024.0));
        return show(host, title, info, release.notes, accept, later);
    }

    static AlertDialog installed(MainActivity host) {
        StringBuilder markdown = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                host.getAssets().open("release.md"), StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null; ) markdown.append(line).append('\n');
        } catch (IOException unavailable) {
            markdown.setLength(0);
        }
        String title = host.getString(R.string.app_name) + " " + BuildConfig.VERSION_NAME;
        return show(host, title, "", ReleaseNotes.parse(markdown.toString()), null, null);
    }

    private static AlertDialog show(MainActivity host, String title, String info,
                                    ReleaseNotes notes, Runnable accept, Runnable later) {
        TvUi ui = host.ui;
        DisplayMetrics screen = host.getResources().getDisplayMetrics();
        LinearLayout card = ui.column();
        int inset = ui.dp(24);
        card.setPadding(inset, ui.dp(20), inset, ui.dp(18));
        LinearLayout header = ui.row();
        ImageView icon = new ImageView(host);
        icon.setImageResource(R.drawable.ic_cinema);
        header.addView(icon, ui.dp(44), ui.dp(44));
        ui.gap(header, 12);
        LinearLayout heading = ui.column();
        heading.addView(ui.text(title, 21, TEXT, true));
        if (!info.isEmpty()) heading.addView(ui.text(info, 14, MUTED, false));
        header.addView(heading, ui.weight());
        card.addView(header);
        ui.gap(card, 16);

        LinearLayout section = ui.row();
        section.addView(ui.text(host.getString(R.string.update_changes), 18, MINT, true), ui.weight());
        TextView hint = ui.line(host.getString(R.string.update_scroll), 14, MUTED, false);
        hint.setVisibility(View.INVISIBLE);
        section.addView(hint);
        card.addView(section);
        ui.gap(card, 8);

        String changes = notes.text(host.library.language());
        if (TextUtils.isEmpty(changes)) changes = host.getString(R.string.update_missing_notes);
        TextView body = ui.text(changes, 17, TEXT, false);
        body.setLineSpacing(ui.dp(4), 1f);
        body.setPadding(0, 0, ui.dp(12), ui.dp(3));
        ScrollView scroll = new ScrollView(host);
        scroll.setFocusable(false);
        scroll.setScrollbarFadingEnabled(false);
        scroll.addView(body, FILL, WRAP);
        scroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                hint.setVisibility(v.canScrollVertically(1) || v.canScrollVertically(-1)
                        ? View.VISIBLE : View.INVISIBLE));
        card.addView(scroll, new LinearLayout.LayoutParams(FILL, 0, 1));
        ui.gap(card, 14);

        AlertDialog dialog = new AlertDialog.Builder(host).setView(card).create();
        LinearLayout actions = ui.row();
        actions.addView(ui.text(accept == null ? "" : host.getString(R.string.update_confirm),
                14, MUTED, false), ui.weight());
        if (accept != null) {
            actions.addView(ui.button(host.getString(R.string.update_later), () -> {
                later.run();
                dialog.dismiss();
            }));
            ui.gap(actions, 10);
        }
        TextView primary = ui.button(host.getString(accept == null ? android.R.string.ok : R.string.update_install), () -> {
            dialog.dismiss();
            if (accept != null) accept.run();
        });
        primary.setMinWidth(ui.dp(90));
        actions.addView(primary);
        card.addView(actions);

        // Up and Down scroll without moving focus away from the fixed action buttons.
        dialog.setOnKeyListener((d, key, event) -> {
            if (key != KeyEvent.KEYCODE_DPAD_UP && key != KeyEvent.KEYCODE_DPAD_DOWN) return false;
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                int direction = key == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1;
                scroll.scrollBy(0, direction * body.getLineHeight() * 2);
            }
            return true;
        });
        dialog.show();
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(ui.box(BG, 16, PANEL));
        window.setLayout(Math.min(ui.dp(650), (int) (screen.widthPixels * 0.87f)),
                Math.min(ui.dp(386), (int) (screen.heightPixels * 0.84f)));
        primary.requestFocus();
        return dialog;
    }
}
