package app.turkcinema;

import android.app.Activity;
import android.app.Dialog;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;
import java.util.function.Consumer;

/** The field never takes focus, so a TV without an input method can still search. */
final class SearchKeyboard {
    private static final String RUSSIAN = "абвгдеёжзийклмнопрстуфхцчшщъыьэюя";
    private static final String LATIN = "abcdefghijklmnopqrstuvwxyzçğıöşü'";
    private static final String NUMBERS = "1234567890-";
    private static final int COLUMNS = NUMBERS.length();

    private final Activity host;
    private final TvUi ui;
    private final Dialog dialog;
    private final EditText query;
    private final TextView[] letters = new TextView[RUSSIAN.length()];
    private final TextView layout;
    private boolean russian;
    private boolean typing;

    static void open(Activity activity, String initialQuery, Consumer<String> onSearch) {
        new SearchKeyboard(activity, initialQuery, onSearch);
    }

    private SearchKeyboard(Activity activity, String initialQuery, Consumer<String> onSearch) {
        host = activity;
        ui = new TvUi(activity);
        russian = "ru".equals(activity.getResources().getConfiguration().getLocales().get(0).getLanguage());
        dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout content = ui.column();
        int inset = ui.dp(20);
        content.setPadding(inset, inset, inset, inset);
        LinearLayout top = ui.row();
        query = new EditText(activity);
        query.setSingleLine(true);
        query.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        query.setShowSoftInputOnFocus(false);
        query.setFocusable(false);
        query.setCursorVisible(false);
        query.setTextSize(20);
        query.setHint(R.string.keyboard_hint);
        query.setHintTextColor(TvUi.MUTED);
        query.setTextColor(TvUi.TEXT);
        query.setBackground(ui.box(TvUi.PANEL, 10, 0));
        query.setPadding(ui.dp(14), 0, ui.dp(14), 0);
        query.setText(initialQuery);
        query.setSelection(query.length());
        top.addView(query, new LinearLayout.LayoutParams(0, ui.dp(46), 1));
        ui.gap(top, 10);
        TextView search = ui.button(activity.getString(R.string.keyboard_search), () -> {
            dialog.dismiss();
            onSearch.accept(query.getText().toString().trim());
        });
        search.setSelected(true);
        search.setId(View.generateViewId());
        top.addView(search, ui.dp(150), ui.dp(46));
        content.addView(top);
        ui.gap(content, 14);

        for (int start = 0; start < letters.length; start += COLUMNS) {
            LinearLayout row = ui.row();
            for (int i = start; i < start + COLUMNS; i++) {
                int index = i;
                TextView key = addKey(row, "", () -> query.append(alphabet(), index, index + 1));
                letters[index] = key;
                if (start == 0) {
                    // Return from Search to the same column that was used to reach it.
                    key.setId(View.generateViewId());
                    key.setNextFocusUpId(search.getId());
                    key.setOnFocusChangeListener((view, focused) -> {
                        if (focused) search.setNextFocusDownId(view.getId());
                    });
                }
            }
            content.addView(row);
        }
        LinearLayout numbers = ui.row();
        for (int i = 0; i < COLUMNS; i++) {
            String label = String.valueOf(NUMBERS.charAt(i));
            addKey(numbers, label, () -> query.append(label));
        }
        content.addView(numbers);
        ui.gap(content, 8);
        LinearLayout actions = ui.row();
        layout = addKey(actions, "", () -> {
            russian = !russian;
            updateLabels();
        });
        addKey(actions, activity.getString(R.string.keyboard_space), () -> query.append(" "));
        addKey(actions, activity.getString(R.string.keyboard_delete),
                () -> query.onKeyDown(KeyEvent.KEYCODE_DEL, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL)));
        addKey(actions, activity.getString(R.string.keyboard_clear), () -> query.setText(""));
        content.addView(actions);
        updateLabels();

        dialog.setContentView(content);
        dialog.setOnKeyListener((d, code, event) -> {
            if (code == KeyEvent.KEYCODE_SEARCH || code == KeyEvent.KEYCODE_NUMPAD_ENTER
                    || (typing && code == KeyEvent.KEYCODE_ENTER)) {
                if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) search.performClick();
                return true;
            }
            if (code == KeyEvent.KEYCODE_DEL || code == KeyEvent.KEYCODE_SPACE || event.isPrintingKey()) {
                typing = true;
                query.dispatchKeyEvent(event);
                return true;
            }
            if (!KeyEvent.isModifierKey(code)) typing = false;
            return false;
        });
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(ui.box(TvUi.BG, 18, 0));
        dialog.show();
        int width = activity.getResources().getDisplayMetrics().widthPixels;
        window.setLayout(Math.min(ui.dp(740), width - ui.dp(48)), TvUi.WRAP);
        letters[0].requestFocus();
    }

    private TextView addKey(LinearLayout row, String label, Runnable action) {
        if (row.getChildCount() == 0) row.setGravity(Gravity.TOP | Gravity.START);
        else ui.gap(row, 7);
        TextView key = ui.button(label, action);
        key.setTextSize(17);
        key.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ui.dp(44), 1);
        params.topMargin = ui.dp(7);
        row.addView(key, params);
        return key;
    }

    private String alphabet() {
        return russian ? RUSSIAN : LATIN;
    }

    private void updateLabels() {
        String chars = alphabet().toUpperCase(Locale.ROOT);
        for (int i = 0; i < letters.length; i++) {
            // Turkish dotless i would otherwise look identical to the English I key.
            letters[i].setText(alphabet().charAt(i) == 'ı' ? "ı" : String.valueOf(chars.charAt(i)));
        }
        layout.setText(russian ? "EN" : "РУС");
        layout.setContentDescription(host.getString(russian ? R.string.keyboard_english : R.string.keyboard_russian));
    }
}
