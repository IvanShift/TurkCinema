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
    private static final String HOST = "abcdefghijklmnopqrstuvwxyz.:/";
    private static final String[] SUFFIXES = {".com", ".ru", ".net", ".tv"};
    private static final String NUMBERS = "1234567890-";
    private static final int COLUMNS = NUMBERS.length();

    private final Activity host;
    private final TvUi ui;
    private final Dialog dialog;
    private final EditText query;
    private final TextView[] letters = new TextView[RUSSIAN.length()];
    private final TextView layout;
    private final boolean address;
    private final boolean proxy;
    private final int keyHeight;
    private final int keyGap;
    private boolean russian;
    private boolean typing;

    static void open(Activity activity, String initialQuery, Consumer<String> onSearch, SearchAssist assist,
                     boolean confirm) {
        new SearchKeyboard(activity, initialQuery, R.string.keyboard_hint, onSearch, assist, confirm);
    }

    static void address(Activity activity, String host, Consumer<String> save) {
        new SearchKeyboard(activity, host, R.string.site_hint, save, null, false);
    }

    static Dialog proxy(Activity activity, String host, Consumer<String> apply) {
        return new SearchKeyboard(activity, host, R.string.proxy_hint, apply, null, false).dialog;
    }

    private SearchKeyboard(Activity activity, String initialQuery, int hint, Consumer<String> onSearch,
                           SearchAssist assist, boolean confirm) {
        host = activity;
        address = hint != R.string.keyboard_hint;
        proxy = hint == R.string.proxy_hint;
        ui = new TvUi(activity);
        russian = "ru".equals(activity.getResources().getConfiguration().getLocales().get(0).getLanguage());
        dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout content = ui.column();
        int screen = activity.getResources().getDisplayMetrics().heightPixels;
        boolean compact = assist != null && screen < ui.dp(460);
        int inset = ui.dp(compact ? 10 : 20);
        keyGap = ui.dp(compact ? 4 : 7);
        // The suggestion strip must not push Delete or Cancel below a short tablet screen.
        keyHeight = compact ? Math.max(ui.dp(28), Math.min(ui.dp(44), (screen - ui.dp(194)) / 5)) : ui.dp(44);
        content.setPadding(inset, inset, inset, inset);
        LinearLayout top = ui.row();
        query = new EditText(activity);
        query.setSingleLine(true);
        query.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        query.setShowSoftInputOnFocus(false);
        boolean touch = activity instanceof TvActivity && ((TvActivity) activity).touchMode();
        query.setFocusable(touch);
        query.setCursorVisible(touch);
        query.setTextSize(ui.font(20));
        query.setHint(hint);
        query.setHintTextColor(TvUi.MUTED);
        query.setTextColor(TvUi.TEXT);
        query.setBackground(ui.box(TvUi.PANEL, 10, 0));
        query.setPadding(ui.dp(14), 0, ui.dp(14), 0);
        query.setText(initialQuery);
        query.setSelection(query.length());
        top.addView(query, new LinearLayout.LayoutParams(0, ui.dp(46), 1));
        if (assist != null) assist.attach(content, top, query, dialog);
        ui.gap(top, 10);
        TextView search = ui.button(activity.getString(address ? R.string.site_save : R.string.keyboard_search), () -> {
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
                TextView key = addKey(row, "", () -> insert(symbol(index)));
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
            addKey(numbers, label, () -> insert(label));
        }
        content.addView(numbers);
        ui.gap(content, 8);
        LinearLayout actions = ui.row();
        layout = address ? null : addKey(actions, "", () -> {
            russian = !russian;
            updateLabels();
        });
        if (address) addKey(actions, activity.getString(R.string.input_cancel), dialog::cancel);
        else addKey(actions, activity.getString(R.string.keyboard_space), () -> insert(" "));
        addKey(actions, activity.getString(R.string.keyboard_delete),
                () -> query.onKeyDown(KeyEvent.KEYCODE_DEL, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL)));
        addKey(actions, activity.getString(R.string.keyboard_clear), () -> query.setText(""));
        if (touch && !address) addKey(actions, activity.getString(R.string.input_cancel), dialog::dismiss);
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
        (confirm ? search : letters[0]).requestFocus();
    }

    private TextView addKey(LinearLayout row, String label, Runnable action) {
        if (row.getChildCount() == 0) row.setGravity(Gravity.TOP | Gravity.START);
        else ui.gap(row, 7);
        TextView key = ui.button(label, action);
        key.setTextSize(ui.font(17));
        key.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, keyHeight, 1);
        params.topMargin = keyGap;
        row.addView(key, params);
        return key;
    }

    private void insert(String text) {
        int start = query.getSelectionStart(), end = query.getSelectionEnd();
        if (start < 0 || end < 0) query.append(text);
        else query.getText().replace(Math.min(start, end), Math.max(start, end), text);
    }

    private String symbol(int index) {
        if (proxy && index == HOST.length() + 2) return "[";
        if (proxy && index == HOST.length() + 3) return "]";
        if (address && index >= HOST.length()) return SUFFIXES[index - HOST.length()];
        String keys = address ? HOST : russian ? RUSSIAN : LATIN;
        return String.valueOf(keys.charAt(index));
    }

    private void updateLabels() {
        for (int i = 0; i < letters.length; i++) {
            // Turkish dotless i would otherwise look identical to the English I key.
            String key = symbol(i);
            letters[i].setText(address || key.equals("ı") ? key : key.toUpperCase(Locale.ROOT));
        }
        if (address) return;
        layout.setText(russian ? "EN" : "РУС");
        layout.setContentDescription(host.getString(russian ? R.string.keyboard_english : R.string.keyboard_russian));
    }
}
