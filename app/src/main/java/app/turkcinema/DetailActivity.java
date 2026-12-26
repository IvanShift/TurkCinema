package app.turkcinema;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.Future;
import static app.turkcinema.TvUi.*;

/** Displays a single source's series and keeps the episode selection when returning from playback. */
public final class DetailActivity extends TvActivity {
    private Show item;
    private Details details;
    private Future<?> job;
    private TextView title, meta, plot, play, star, season, synopsis, message, elsewhere;
    private GridView grid;
    private final Episodes episodes = new Episodes();
    private final List<Integer> seasons = new ArrayList<>();
    private final List<Integer> visible = new ArrayList<>();
    private int startIndex;
    private int selectedSeason;

    static Intent intent(Context host, Show item) {
        return withItem(new Intent(host, DetailActivity.class), item);
    }

    private static Intent withItem(Intent intent, Show item) {
        try {
            return intent.putExtra("item", item.toJson().toString());
        } catch (JSONException invalid) { throw new IllegalArgumentException(invalid); }
    }

    static Show readItem(Intent intent) {
        String data = intent.getStringExtra("item");
        if (data == null) return null;
        try { return Show.fromJson(new JSONObject(data)); }
        catch (JSONException invalid) { return null; }
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        item = readItem(getIntent());
        if (item == null) { finish(); return; }
        layout();
        load();
    }

    private void layout() {
        LinearLayout screen = ui.screen();
        screen.setPadding(ui.dp(38), ui.dp(30), ui.dp(38), ui.dp(12));
        LinearLayout top = ui.row();
        top.setGravity(Gravity.TOP);
        ImageView poster = new ImageView(this);
        poster.setBackground(ui.box(PANEL,12,0));
        poster.setClipToOutline(true);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        app.posters.bind(poster, item);
        top.addView(poster, ui.dp(171), ui.dp(249));
        ui.gap(top,26);
        LinearLayout copy = ui.column();
        meta = ui.line("", 15, MINT, true);
        title = ui.line(item.title, 30, TEXT, true);
        plot = ui.text("", 16, MUTED, false);
        plot.setLineSpacing(0,1.14f);
        plot.setMaxLines(5);
        plot.setEllipsize(TextUtils.TruncateAt.END);
        copy.addView(meta);
        ui.gap(copy,5);
        copy.addView(title);
        ui.gap(copy,10);
        copy.addView(plot,new LinearLayout.LayoutParams(FILL,0,1));
        LinearLayout actions = ui.row();
        play = ui.button("", this::primaryAction);
        actions.addView(play);
        ui.gap(actions,8);
        star = ui.button("", () -> { library.toggle(item); updateLabels(); });
        actions.addView(star);
        ui.gap(actions,8);
        synopsis = ui.button(getString(R.string.read_more), () -> new AlertDialog.Builder(this)
                .setTitle(item.title).setMessage(item.description)
                .setPositiveButton(android.R.string.ok, null).show());
        actions.addView(synopsis);
        copy.addView(actions);
        top.addView(copy, new LinearLayout.LayoutParams(0,FILL,1));
        screen.addView(top,FILL,ui.dp(249));
        ui.gap(screen,18);
        LinearLayout toolbar = ui.row();
        season = ui.button("", this::chooseSeason);
        toolbar.addView(season);
        ui.gap(toolbar, 12);
        message = ui.line("",15,MUTED,false);
        toolbar.addView(message,ui.weight());
        elsewhere = ui.button(getString(R.string.other_sites), () -> {
            setResult(RESULT_OK, new Intent().putExtra("search",item.title));
            finish();
        });
        toolbar.addView(elsewhere);
        screen.addView(toolbar);
        ui.gap(screen,10);
        grid = new GridView(this);
        grid.setNumColumns(6);
        grid.setVerticalSpacing(ui.dp(7));
        grid.setHorizontalSpacing(ui.dp(8));
        grid.setDrawSelectorOnTop(true);
        grid.setSelector(ui.border());
        grid.setAdapter(episodes);
        grid.setOnItemClickListener((parent, view, pos, id) -> watch(visible.get(pos)));
        screen.addView(grid,new LinearLayout.LayoutParams(FILL,0,1));
        setContentView(screen);
    }

    private void load() {
        play.setText(R.string.loading);
        play.setEnabled(false);
        season.setVisibility(View.GONE);
        message.setText("");
        updateLabels();
        star.requestFocus();
        Show requested = item;
        job = app.io.submit(() -> {
            Details result;
            try { result = app.sources.details(requested); }
            catch (IOException | RuntimeException unavailable) { result = null; }
            Details loaded = result;
            runOnUiThread(() -> display(loaded));
        });
    }

    private void display(Details result) {
        if (isFinishing() || isDestroyed()) return;
        details = result;
        if (result != null) {
            item = result.show;
            setResult(RESULT_OK, withItem(new Intent(),item));
        }
        updateLabels();
        play.setEnabled(true);
        if (details == null || details.episodes.isEmpty()) {
            message.setText(details == null ? R.string.load_failed : R.string.no_episodes);
            play.setText(R.string.retry);
            if (star.hasFocus()) elsewhere.requestFocus();
            return;
        }
        Set<Integer> unique = new LinkedHashSet<>();
        for (Episode episode : details.episodes) unique.add(episode.season);
        seasons.addAll(unique);
        season.setVisibility(View.VISIBLE);
        selectSeason(details.episodes.get(startIndex).season);
        if (star.hasFocus()) play.requestFocus();
    }

    private void updateLabels() {
        title.setText(item.title);
        meta.setText(ShowText.metadata(item, library.language()));
        plot.setText(item.description.isEmpty() ? getString(R.string.no_plot) : item.description);
        synopsis.setVisibility(item.description.isEmpty() ? View.GONE : View.VISIBLE);
        boolean marked = library.favorite(item);
        star.setText(marked ? R.string.marked : R.string.mark);
        star.setSelected(marked);
        if (details == null || details.episodes.isEmpty()) return;
        Library.Record record = library.last(item);
        int next = record == null ? -1 : details.resumeIndex(record.season,record.number,record.completed);
        startIndex = selectedSeason == 0 ? Math.max(0,next) : details.startInSeason(selectedSeason,next);
        Episode episode = details.episodes.get(startIndex);
        boolean resume = next == startIndex || library.position(item,episode) > 0;
        String action = getString(resume ? R.string.resume : R.string.player_play);
        play.setText(getString(R.string.play_label, action, episode.number));
        String info = record == null ? getString(R.string.episode_count, details.episodes.size())
                : ShowText.progress(this,record);
        if (details.episodes.stream().anyMatch(e -> Episode.PROVISIONAL.equals(e.label))) {
            info += "   ·   " + getString(R.string.provisional);
        }
        message.setText(info);
        episodes.notifyDataSetChanged();
    }

    private void selectSeason(int selected) {
        selectedSeason = selected;
        String name = getString(R.string.season, selected);
        season.setText(seasons.size() > 1 ? getString(R.string.dropdown, name) : name);
        visible.clear();
        for (int i = 0; i < details.episodes.size(); i++)
            if (details.episodes.get(i).season == selected) visible.add(i);
        updateLabels();
        grid.setSelection(Math.max(0, visible.indexOf(startIndex)));
    }

    private void chooseSeason() {
        if (seasons.size() < 2) { grid.requestFocus(); return; }
        List<String> labels = new ArrayList<>();
        for (int value : seasons) labels.add(getString(R.string.season,value));
        ui.choose(getString(R.string.episodes), labels, seasons.indexOf(episodes.getItem(0).season),
                index -> { selectSeason(seasons.get(index)); grid.requestFocus(); });
    }

    private void primaryAction() {
        if (details == null || details.episodes.isEmpty()) load();
        else watch(startIndex);
    }

    private void watch(int index) {
        PlayerActivity.open(this, details, index, library.position(item, details.episodes.get(index)));
    }

    @Override protected void onResume() {
        super.onResume();
        if (details != null) updateLabels();
    }

    @Override protected void onDestroy() {
        if (job != null) job.cancel(true);
        super.onDestroy();
    }

    private final class Episodes extends BaseAdapter {
        @Override public int getCount() { return visible.size(); }
        @Override public Episode getItem(int position) { return details.episodes.get(visible.get(position)); }
        @Override public long getItemId(int position) { return visible.get(position); }
        @Override public View getView(int position, View recycled, ViewGroup parent) {
            TextView label = (TextView) recycled;
            if (label == null) {
                label = ui.line("",15,TEXT,true);
                label.setGravity(Gravity.CENTER);
                label.setBackground(ui.box(PANEL,10,0));
                label.setLayoutParams(new AbsListView.LayoutParams(FILL,ui.dp(43)));
            }
            Episode episode = getItem(position);
            long resume = library.position(item,episode);
            label.setTextColor(resume > 0 ? MINT : TEXT);
            String name = getString(R.string.episode,episode.number);
            if (resume == 0 && !episode.label.isEmpty()) name += "  " + episode.label;
            label.setText(resume > 0 ? getString(R.string.watched_time,name,PlayerRules.time(resume)) : name);
            return label;
        }
    }
}
