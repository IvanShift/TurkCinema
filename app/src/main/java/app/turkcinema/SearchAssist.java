package app.turkcinema;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.function.Consumer;

/** Adds local suggestions, history and optional system speech input to the search keyboard only. */
final class SearchAssist {
    private static final int VOICE = 170;
    private static final String DRAFT = "voiceSearchDraft";

    private final MainActivity host;
    private final TvUi ui;
    private final Feed feed;
    private final SearchHistory history;
    private final Consumer<String> runSearch;
    private String draft;

    SearchAssist(MainActivity host, Feed feed, Bundle state, Consumer<String> runSearch) {
        this.host = host;
        ui = host.ui;
        this.feed = feed;
        this.runSearch = runSearch;
        history = new SearchHistory(host);
        if (state != null) draft = state.getString(DRAFT);
    }

    void open() { show(feed.query(), false); }

    private void show(String input, boolean confirm) {
        SearchKeyboard.open(host, input, this::submit, this, confirm);
    }

    private void submit(String text) {
        history.remember(text);
        runSearch.accept(text);
    }

    void attach(LinearLayout content, LinearLayout top, EditText query, Dialog keyboard) {
        SearchIndex index = feed.searchIndex();
        List<String> recent = history.recent();
        LinearLayout row = ui.row();
        LinearLayout suggestions = ui.row();
        row.addView(suggestions, ui.weight());
        Runnable update = () -> {
            suggestions.removeAllViews();
            List<String> labels = index.suggest(query.getText().toString(), recent, 3);
            if (labels.isEmpty())
                suggestions.addView(ui.line(host.getString(R.string.search_prompt), 15, TvUi.MUTED, false));
            for (String label : labels) {
                if (suggestions.getChildCount() > 0) ui.gap(suggestions, 7);
                suggestions.addView(ui.button(label, () -> {
                    keyboard.dismiss();
                    submit(label);
                }), ui.weight());
            }
        };
        if (!recent.isEmpty()) {
            ui.gap(row, 7);
            TextView more = ui.button(host.getString(R.string.search_recent), () ->
                    new AlertDialog.Builder(host).setTitle(R.string.search_recent)
                            .setItems(recent.toArray(new String[0]), (d, i) -> {
                                keyboard.dismiss();
                                submit(recent.get(i));
                            })
                            .setNegativeButton(R.string.input_cancel, null)
                            .setNeutralButton(R.string.search_clear, (d, i) -> {
                                history.clear();
                                showAfterClear(keyboard, query);
                            }).show());
            row.addView(more);
        }
        content.addView(row, TvUi.FILL, ui.dp(46));
        ui.gap(content, 7);
        query.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { update.run(); }
        });
        update.run();

        // Only hand control to a system recognizer when explicitly requested by the viewer.
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        if (intent.resolveActivity(host.getPackageManager()) != null) {
            ui.gap(top, 10);
            top.addView(ui.button(host.getString(R.string.search_voice), () -> {
                keyboard.dismiss();
                draft = query.getText().toString();
                String language = host.getResources().getConfiguration().getLocales().get(0).toLanguageTag();
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
                try {
                    host.startActivityForResult(intent, VOICE);
                } catch (ActivityNotFoundException | SecurityException unavailable) {
                    Toast.makeText(host, R.string.search_unavailable, Toast.LENGTH_SHORT).show();
                    handle(VOICE, Activity.RESULT_CANCELED, null);
                }
            }), TvUi.WRAP, ui.dp(46));
        }
    }

    private void showAfterClear(Dialog keyboard, EditText query) {
        keyboard.dismiss();
        show(query.getText().toString(), false);
    }

    void save(Bundle state) { if (draft != null) state.putString(DRAFT, draft); }

    boolean handle(int request, int result, Intent data) {
        if (request != VOICE) return false;
        String input = draft == null ? "" : draft;
        draft = null;
        if (result == Activity.RESULT_OK) {
            List<String> phrases = data == null ? null : data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (phrases != null) for (String phrase : phrases) {
                if (phrase == null || phrase.trim().isEmpty()) continue;
                // Confirm the transcript on the keyboard before submitting it to any provider.
                show(phrase.trim(), true);
                return true;
            }
            Toast.makeText(host, R.string.search_empty, Toast.LENGTH_SHORT).show();
        }
        show(input, false);
        return true;
    }
}
