package app.turkcinema;

import android.app.Dialog;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static app.turkcinema.TvUi.*;

/** Sections on the left and their settings on the right. The panel stays open and reads every value again. */
final class SettingsPanel {
    private final TvActivity host;
    private final TvUi ui;
    private final Dialog dialog;
    private final LinearLayout sections, content;
    private final ScrollView scroll;
    private final List<Integer> names = new ArrayList<>();
    private final List<Consumer<TvUi.Menu>> fillers = new ArrayList<>();
    private int current, next = -1;

    SettingsPanel(TvActivity host, String heading) {
        this.host = host;
        ui = host.ui;
        sections = ui.column();
        content = ui.column();
        scroll = new ScrollView(host);
        scroll.setFocusable(false);
        scroll.addView(content, FILL, WRAP);
        dialog = new Dialog(host) {
            @Override public void onWindowFocusChanged(boolean focused) {
                super.onWindowFocusChanged(focused);
                // The dialog of a single setting has just closed, perhaps with a new value.
                if (focused) refresh();
            }

            @Override public void onBackPressed() {
                if (content.hasFocus()) sections.getChildAt(current).requestFocus();
                else super.onBackPressed();
            }
        };
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = ui.column();
        card.setPadding(ui.dp(24), ui.dp(20), ui.dp(24), ui.dp(20));
        TextView title = ui.line(heading, 22, TEXT, true);
        title.setAccessibilityHeading(true);
        card.addView(title);
        ui.gap(card, 14);
        LinearLayout columns = ui.row();
        columns.setGravity(Gravity.TOP);
        ScrollView index = new ScrollView(host);
        index.setFocusable(false);
        index.addView(sections, FILL, WRAP);
        columns.addView(index, ui.dp(ui.simple ? 232 : 204), FILL);
        ui.gap(columns, 18);
        columns.addView(scroll, new LinearLayout.LayoutParams(0, FILL, 1));
        card.addView(columns, new LinearLayout.LayoutParams(FILL, 0, 1));
        dialog.setContentView(card);
        dialog.getWindow().setBackgroundDrawable(ui.box(BG, 16, PANEL));
    }

    void section(int name, Consumer<TvUi.Menu> filler) {
        int index = names.size();
        names.add(name);
        fillers.add(filler);
        TextView link = ui.button(host.getString(name), () -> {
            // A mouse neither moves the focus nor counts as touch.
            if (index != current) open(index);
            else if (!sections.isInTouchMode()) content.getChildAt(0).requestFocus();
        });
        link.setId(View.generateViewId());
        link.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        link.setTextSize(ui.font(16));
        link.setMinHeight(ui.dp(42));
        ui.buttonColors(link, 0);
        link.setOnFocusChangeListener((v, focused) -> { if (focused && index != current) open(index); });
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(FILL, WRAP);
        place.bottomMargin = ui.dp(4);
        sections.addView(link, place);
    }

    /** Names survive a change of language or mode, while the position of a section may not. */
    void show(int name) {
        current = Math.max(0, names.indexOf(name));
        bound(sections);
        open(current);
        dialog.show();
        DisplayMetrics screen = host.getResources().getDisplayMetrics();
        dialog.getWindow().setLayout(Math.min(ui.dp(800), screen.widthPixels - ui.dp(48)),
                Math.min(ui.dp(436), screen.heightPixels - ui.dp(32)));
        sections.getChildAt(current).requestFocus();
    }

    int shown() { return dialog.isShowing() ? names.get(current) : 0; }

    void close() { dialog.dismiss(); }

    /** Keep the highlight on a setting that changes its place. */
    void follow(int index) { next = index; }

    private void open(int index) {
        mark(false);
        current = index;
        mark(true);
        refresh();
        scroll.scrollTo(0, 0);
    }

    /** The first key after a touch focuses the default view. It must not open another section. */
    private void mark(boolean open) {
        sections.getChildAt(current).setSelected(open);
        sections.getChildAt(current).setFocusedByDefault(open);
    }

    /** Rows are reused. Removing the focused one would send the focus to another section. */
    private void refresh() {
        TvUi.Menu menu = ui.new Menu();
        fillers.get(current).accept(menu);
        int count = menu.size();
        while (content.getChildCount() < count) content.addView(row());
        boolean focused = content.hasFocus();
        int cursor = next >= 0 ? next : content.indexOfChild(content.getFocusedChild());
        next = -1;
        for (int i = 0; i < count; i++) bind(content.getChildAt(i), menu, i);
        if (focused) content.getChildAt(Math.max(0, Math.min(cursor, count - 1))).requestFocus();
        while (content.getChildCount() > count) content.removeViewAt(count);
        bound(content);
        sections.getChildAt(current).setNextFocusRightId(content.getChildAt(0).getId());
    }

    /** Up and Down stay inside a column. Otherwise the last setting would jump to a section. */
    private static void bound(LinearLayout column) {
        for (int i = 0; i < column.getChildCount(); i++) {
            View view = column.getChildAt(i);
            view.setNextFocusUpId(i == 0 ? view.getId() : View.NO_ID);
            view.setNextFocusDownId(i == column.getChildCount() - 1 ? view.getId() : View.NO_ID);
        }
    }

    private View row() {
        LinearLayout row = ui.row();
        row.setId(View.generateViewId());
        row.setFocusable(true);
        row.setMinimumHeight(ui.dp(44));
        row.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(8));
        row.setBackground(ui.states(PANEL));
        TextView label = ui.text("", 16, TEXT, false), value = ui.text("", 15, MINT, true);
        label.setTextColor(ui.ink(ui.contrast(TEXT)));
        value.setTextColor(ui.ink(MINT));
        value.setGravity(Gravity.END);
        value.setMaxWidth(ui.dp(250));
        for (TextView text : new TextView[]{label, value}) {
            text.setDuplicateParentStateEnabled(true);
            text.setMaxLines(2);
            text.setEllipsize(TextUtils.TruncateAt.END);
        }
        row.addView(label, ui.weight());
        ui.gap(row, 14);
        row.addView(value);
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(FILL, WRAP);
        place.bottomMargin = ui.dp(6);
        row.setLayoutParams(place);
        return row;
    }

    private void bind(View view, TvUi.Menu menu, int index) {
        LinearLayout row = (LinearLayout) view;
        label((TextView) row.getChildAt(0), menu.label(index));
        label((TextView) row.getChildAt(2), menu.value(index));
        row.setNextFocusLeftId(sections.getChildAt(current).getId());
        row.setOnClickListener(v -> {
            menu.run(index);
            if (dialog.isShowing()) refresh();
        });
    }
}
