package app.turkcinema;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** Shared TV typography, dimensions and focus states. Every actionable view has a high-contrast focus. */
final class TvUi {
    static final int BG = 0xFF0D1017, TEXT = 0xFFF4F6FA, MINT = 0xFF6CF0C2,
            PANEL = 0xFF1B2230, MUTED = 0xFFAFB9CC;
    static final int FILL = -1, WRAP = -2;
    private static final int[] FOCUSED = {android.R.attr.state_focused};
    private static final int[] PRESSED = {android.R.attr.state_pressed};
    private static final int[] SELECTED = {android.R.attr.state_selected};
    private static final int[] NORMAL = {};
    private final Activity host;
    private final float density;
    final boolean simple;

    TvUi(Activity host) {
        this.host = host;
        simple = host instanceof TvActivity && ((TvActivity) host).library.simpleMode();
        density = host.getResources().getDisplayMetrics().density;
    }

    int dp(float value) { return Math.round(value * density); }
    float font(float sp) { return simple ? SimpleMode.font(sp) : sp; }
    int contrast(int color) { return simple && (color == MUTED || color == TEXT) ? 0xFFFFFFFF : color; }

    /** Poster titles can touch any edge. Reserve cropping for the decorative backdrop. */
    ImageView poster(int background, int radius, View placeholder) {
        ImageView image = poster(placeholder);
        framePoster(image, background, host instanceof TvActivity activity && activity.app.lightweight() ? 0 : radius);
        return image;
    }

    void framePoster(ImageView image, int background, int radius) {
        if (radius > 0) image.setBackground(box(background, radius, 0));
        else image.setBackgroundColor(background);
        image.setClipToOutline(radius > 0);
    }

    ImageView poster(View placeholder) {
        ImageView image = new ImageView(host) {
            @Override public void setImageBitmap(Bitmap bitmap) {
                super.setImageBitmap(bitmap);
                // A recycled card can receive a cached image, a reset, or a later download.
                if (placeholder != null) placeholder.setVisibility(bitmap == null ? VISIBLE : GONE);
            }
        };
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return image;
    }

    LinearLayout row() {
        LinearLayout line = new LinearLayout(host);
        line.setGravity(Gravity.CENTER_VERTICAL);
        return line;
    }

    LinearLayout column() {
        LinearLayout layout = new LinearLayout(host);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    /** Repaint the full background when older TV renderers recycle a frame during navigation. */
    LinearLayout screen() {
        LinearLayout layout = column();
        layout.setBackgroundColor(BG);
        return layout;
    }

    TextView text(String label, float sp, int color, boolean bold) {
        TextView view = new TextView(host);
        view.setText(label);
        view.setTextColor(contrast(color));
        view.setTextSize(font(sp));
        view.setIncludeFontPadding(false);
        view.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return view;
    }

    TextView line(String label, float sp, int color, boolean bold) {
        TextView view = text(label, sp, color, bold);
        view.setMaxLines(1);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    /** Reassigning the same text still asks a TextView to measure its layout again. */
    static void label(TextView view, String value) {
        if (!TextUtils.equals(view.getText(), value)) view.setText(value);
    }

    GradientDrawable box(int fill, float radius, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setCornerRadius(dp(radius));
        drawable.setColor(fill);
        if (stroke != 0) drawable.setStroke(dp(simple ? 4 : 2.5f), stroke);
        return drawable;
    }

    StateListDrawable border() {
        StateListDrawable draw = new StateListDrawable();
        draw.addState(FOCUSED, box(0, 10, MINT));
        draw.addState(SELECTED, box(0, 10, 0xAA6CF0C2));
        draw.addState(NORMAL, box(0, 10, 0));
        return draw;
    }

    TextView button(String label, Runnable onClick) {
        TextView v = line(label, 15, TEXT, true);
        v.setMinHeight(dp(host instanceof TvActivity && ((TvActivity) host).touchMode() ? 46 : 35));
        v.setPadding(dp(14), dp(6), dp(14), dp(6));
        v.setGravity(Gravity.CENTER);
        v.setFocusable(true);
        v.setOnClickListener(ignored -> onClick.run());
        buttonColors(v, PANEL);
        return v;
    }

    void buttonColors(TextView v, int fill) {
        v.setBackground(states(fill));
        v.setTextColor(ink(contrast(TEXT)));
    }

    StateListDrawable states(int fill) {
        StateListDrawable draw = new StateListDrawable();
        draw.addState(PRESSED, box(MINT, 10, 0));
        draw.addState(FOCUSED, box(MINT, 10, 0));
        draw.addState(SELECTED, box(0xFF213B39, 10, 0));
        draw.addState(NORMAL, box(fill, 10, 0));
        return draw;
    }

    /** Text on top of {@link #states}. */
    static ColorStateList ink(int normal) {
        return new ColorStateList(new int[][]{PRESSED,FOCUSED,SELECTED,NORMAL}, new int[]{BG,BG,MINT,normal});
    }

    LinearLayout.LayoutParams weight() { return new LinearLayout.LayoutParams(0, WRAP, 1f); }

    // A touch scroll has no D-pad selection. Anchor the first visible row instead.
    static int cursor(GridView grid) {
        int selected = grid.getSelectedItemPosition();
        return selected >= 0 ? selected : grid.getFirstVisiblePosition();
    }

    static int offset(GridView grid) {
        View first = grid.getChildAt(0);
        return first == null ? 0 : first.getTop() - grid.getPaddingTop();
    }

    static void restore(GridView grid, int position, int offset) {
        if (!grid.isInTouchMode()) {
            grid.setSelection(position);
            return;
        }
        // An empty GridView has no row height until its first layout. Android 9
        // otherwise ignores a jump to a new episode near the bottom of the list.
        grid.post(() -> {
            if (grid.isAttachedToWindow() && grid.isInTouchMode() && position < grid.getCount()
                    && (grid.getFirstVisiblePosition() != position || offset(grid) != offset)) {
                grid.smoothScrollToPositionFromTop(position, offset, 120);
                if (position >= grid.getCount() - grid.getNumColumns()) {
                    grid.postDelayed(() -> {
                        if (grid.isAttachedToWindow() && grid.isInTouchMode()
                                && position >= grid.getLastVisiblePosition() && position < grid.getCount()) {
                            grid.scrollListBy(grid.getHeight());
                        }
                    }, 240);
                }
            }
        });
    }
    void gap(LinearLayout row, int amount) {
        row.addView(new View(host), dp(amount), dp(amount));
    }

    /** Bind each action to its label so adding a setting never shifts another action. */
    final class Menu {
        private final List<String> labels = new ArrayList<>(), values = new ArrayList<>();
        private final List<IntConsumer> actions = new ArrayList<>();

        void add(String label, IntConsumer action) { add(label, "", action); }

        void add(String label, String value, IntConsumer action) {
            labels.add(label);
            values.add(value);
            actions.add(action);
        }

        void toggle(int label, boolean enabled, Runnable action) {
            add(host.getString(label), host.getString(enabled ? R.string.on_label : R.string.off_label),
                    ignored -> action.run());
        }

        int size() { return labels.size(); }
        String label(int index) { return labels.get(index); }
        String value(int index) { return values.get(index); }
        void run(int index) { actions.get(index).accept(index); }

        /** Actions are not alternatives, so they carry no radio marks. */
        AlertDialog show(String title, int focused) {
            String[] lines = new String[size()];
            for (int i = 0; i < lines.length; i++) lines[i] = value(i).isEmpty() ? label(i)
                    : host.getString(R.string.pref_value, label(i), value(i));
            return focus(new AlertDialog.Builder(host).setTitle(title)
                    .setItems(lines, (d, index) -> run(index)).create(), focused);
        }
    }

    private static AlertDialog focus(AlertDialog dialog, int position) {
        dialog.show();
        dialog.getListView().requestFocus();
        dialog.getListView().setSelection(Math.max(0, position));
        return dialog;
    }

    AlertDialog choose(String title, List<String> labels, int position, IntConsumer selected) {
        return focus(new AlertDialog.Builder(host).setTitle(title)
                .setSingleChoiceItems(labels.toArray(new String[0]), position, (d, index) -> {
                    d.dismiss();
                    selected.accept(index);
                }).create(), position);
    }
}
