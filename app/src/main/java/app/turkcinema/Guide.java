package app.turkcinema;

import static app.turkcinema.TvUi.*;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** The documentation site. Its address is shown as text and as a code for a phone camera. */
final class Guide {
    /** Redirects to the language of the browser. After a change here, draw help_qr.png again. */
    static final String HOME = "https://ivanshift.github.io/TurkCinema/";

    private Guide() {}

    /** Skips the introduction of the site and starts with the list of chapters. */
    static String page(String language) { return HOME + ("ru".equals(language) ? "ru/" : "en/") + "#guide"; }

    static boolean contains(String url) { return url != null && url.startsWith(HOME); }

    static void show(TvActivity host) {
        TvUi ui = host.ui;
        LinearLayout card = ui.row();
        card.setPadding(ui.dp(24), ui.dp(22), ui.dp(24), ui.dp(22));
        ImageView code = new ImageView(host);
        code.setImageResource(R.drawable.help_qr);
        code.setContentDescription(host.getString(R.string.guide_code));
        card.addView(code, ui.dp(190), ui.dp(190));
        ui.gap(card, 22);

        LinearLayout side = ui.column();
        TextView title = ui.text(host.getString(R.string.guide), 22, TEXT, true);
        title.setAccessibilityHeading(true);
        side.addView(title);
        ui.gap(side, 10);
        TextView hint = ui.text(host.getString(R.string.guide_hint), 16, MUTED, false);
        hint.setLineSpacing(ui.dp(3), 1f);
        side.addView(hint);
        ui.gap(side, 10);
        side.addView(ui.text(address(), 16, MINT, true));
        ui.gap(side, 18);

        AlertDialog dialog = new AlertDialog.Builder(host).setView(card).create();
        LinearLayout actions = ui.row();
        actions.setGravity(Gravity.START);
        TextView open = ui.button(host.getString(R.string.guide_open), () -> {
            dialog.dismiss();
            host.startActivity(new Intent(host, GuideActivity.class));
        });
        actions.addView(open);
        ui.gap(actions, 10);
        actions.addView(ui.button(host.getString(R.string.guide_close), dialog::dismiss));
        side.addView(actions);
        card.addView(side, ui.weight());

        dialog.show();
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(ui.box(BG, 16, PANEL));
        window.setLayout(Math.min(ui.dp(620), (int) (host.getResources().getDisplayMetrics().widthPixels * 0.9f)), WRAP);
        open.requestFocus();
    }

    /** What a person types on another device. */
    static String address() { return HOME.substring("https://".length(), HOME.length() - 1); }

    /** Other sites belong in a browser, which a TV may not have. */
    static void browse(TvActivity host, Uri url) {
        try {
            host.startActivity(new Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(host, R.string.guide_no_browser, Toast.LENGTH_LONG).show();
        }
    }
}
