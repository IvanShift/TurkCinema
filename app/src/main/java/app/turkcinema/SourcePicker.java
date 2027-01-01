package app.turkcinema;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import static app.turkcinema.TvUi.*;

/** The checkboxes hold a draft until Apply. Dismissing the dialog discards it. */
final class SourcePicker {
    private SourcePicker() {}

    static void open(TvActivity host, Map<String, String> sites, Set<String> selected,
                     Consumer<Set<String>> apply) {
        open(host, R.string.sources, sites, selected, false, apply);
    }

    static void open(TvActivity host, int heading, Map<String, String> sites, Set<String> selected,
                     boolean allowEmpty, Consumer<Set<String>> apply) {
        TvUi ui = host.ui;
        Dialog dialog = new Dialog(host);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = ui.column();
        card.setPadding(ui.dp(24), ui.dp(20), ui.dp(24), ui.dp(20));
        LinearLayout header = ui.row();
        TextView title = ui.line(host.getString(heading), 22, TEXT, true);
        title.setAccessibilityHeading(true);
        header.addView(title, ui.weight());
        TextView count = ui.line("", 17, MINT, true);
        header.addView(count);
        card.addView(header);
        ui.gap(card, 6);
        TextView hint = ui.line("", 15, MUTED, false);
        hint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        card.addView(hint);
        ui.gap(card, 8);

        LinearLayout list = ui.column();
        ScrollView scroll = new ScrollView(host);
        scroll.setFocusable(false);
        scroll.addView(list, FILL, WRAP);
        card.addView(scroll, new LinearLayout.LayoutParams(FILL, WRAP, 1));
        CheckBox all = row(host, list, host.getString(R.string.all_sources));
        Map<String, CheckBox> rows = new LinkedHashMap<>();
        for (Map.Entry<String, String> site : sites.entrySet()) {
            CheckBox item = row(host, list, site.getValue());
            item.setChecked(selected.contains(site.getKey()));
            rows.put(site.getKey(), item);
        }

        Set<String> draft = new LinkedHashSet<>();
        TextView confirm = ui.button(host.getString(R.string.source_picker_apply), () -> {
            if (!allowEmpty && draft.isEmpty()) return;
            dialog.dismiss();
            apply.accept(new LinkedHashSet<>(draft));
        });
        confirm.setTextSize(ui.font(17));
        confirm.setMinHeight(ui.dp(46));
        ui.gap(card, 14);
        card.addView(confirm);
        Runnable refresh = () -> {
            draft.clear();
            rows.forEach((domain, item) -> {
                if (item.isChecked()) draft.add(domain);
            });
            all.setChecked(!draft.isEmpty() && draft.size() == rows.size());
            count.setText(host.getString(R.string.source_picker_count, draft.size(), rows.size()));
            boolean valid = allowEmpty || !draft.isEmpty();
            hint.setText(!valid ? R.string.source_picker_required :
                    host.touchMode() ? R.string.touch_source_hint : R.string.source_picker_hint);
            hint.setTextColor(valid ? MUTED : MINT);
            confirm.setEnabled(valid);
            confirm.setSelected(valid);
            confirm.setAlpha(valid ? 1f : 0.5f);
        };
        all.setOnClickListener(v -> {
            for (CheckBox item : rows.values()) item.setChecked(all.isChecked());
            refresh.run();
        });
        for (CheckBox item : rows.values()) item.setOnClickListener(v -> refresh.run());
        refresh.run();

        // Keep the action reachable without scrolling through the entire provider list.
        dialog.setOnKeyListener((d, key, event) -> {
            int step = switch (key) {
                case KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_LEFT -> -1;
                case KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT -> 1;
                default -> 0;
            };
            if (step == 0) return false;
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                View focus = dialog.getCurrentFocus();
                int index = focus == confirm ? list.getChildCount() : list.indexOfChild(focus);
                int size = list.getChildCount() + (confirm.isEnabled() ? 1 : 0);
                int next = Math.floorMod(index + step, size);
                (next == list.getChildCount() ? confirm : list.getChildAt(next)).requestFocus();
            }
            return true;
        });
        dialog.setContentView(card);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(ui.box(BG, 16, PANEL));
        dialog.show();
        int width = host.getResources().getDisplayMetrics().widthPixels;
        window.setLayout(Math.min(ui.dp(424), width - ui.dp(48)), WRAP);
        all.requestFocus();
    }

    private static CheckBox row(TvActivity host, LinearLayout list, String name) {
        TvUi ui = host.ui;
        CheckBox item = new CheckBox(host);
        item.setText(name);
        item.setTextSize(ui.font(17));
        item.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        item.setPadding(ui.dp(10), 0, ui.dp(12), 0);
        item.setFocusable(true);
        ui.buttonColors(item, PANEL);
        item.setButtonTintList(new ColorStateList(new int[][] {
                {android.R.attr.state_focused}, {android.R.attr.state_checked}, {}
        }, new int[] {BG, MINT, MUTED}));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(FILL, ui.dp(46));
        p.topMargin = ui.dp(6);
        list.addView(item, p);
        return item;
    }
}
