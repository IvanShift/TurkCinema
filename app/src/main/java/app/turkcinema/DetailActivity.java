package app.turkcinema;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import static app.turkcinema.TvUi.*;

/** Displays a single source's series and keeps the episode selection when returning from playback. */
public final class DetailActivity extends TvActivity {
    private Show item;
    private final DetailPlaylist playlist = new DetailPlaylist();
    private final DetailLoader loader = new DetailLoader(this);
    private DetailActions commands;
    private String continuation;
    private boolean focusLatest, replayRequested;
    private List<Show> others;
    private NewEpisodes fresh;
    private boolean refreshOnResume = true, initialFocus = true;
    private final RefreshClock clock = new RefreshClock(this, this::refreshWhenDue);
    private TextView title, meta, plot, play, star, season, synopsis, message, elsewhere;
    private GridView grid;
    private TextView back;
    private final Episodes episodes = new Episodes();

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
        Intent request = getIntent();
        item = readItem(request);
        if (item == null) { finish(); return; }
        commands = new DetailActions(this, playlist);
        EpisodeNotifications.dismiss(this, item);
        // The alert may have come from another site that lists the same show.
        others = ShowVariants.read(request, item, app.sources, library.enabledSources().keySet());
        for (Show other : others) EpisodeNotifications.dismiss(this, other);
        focusLatest = request.getBooleanExtra("latest", false);
        replayRequested = request.getBooleanExtra("replay", false);
        if (saved == null && request.getBooleanExtra("continue", false)) continuation = item.id();
        layout();
        updateHeader();
        play.setEnabled(false);
        season.setVisibility(View.GONE);
        star.requestFocus();
    }

    private void layout() {
        LinearLayout screen = ui.screen();
        screen.setPadding(ui.dp(38), ui.dp(30), ui.dp(38), ui.dp(12));
        LinearLayout top = ui.row();
        top.setGravity(Gravity.TOP);
        ImageView poster = ui.poster(PANEL, 12, null);
        app.posters.bind(poster, item);
        // A wide poster fills a lower frame instead of floating between two empty bands.
        boolean wide = app.posters.wide(item);
        if (wide) poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        top.addView(poster, ui.dp(171), ui.dp(wide ? 114 : 249));
        ui.gap(top,26);
        LinearLayout copy = ui.column();
        meta = ui.line("", 15, MINT, true);
        title = ui.line(item.title, 30, TEXT, true);
        plot = ui.text("", 16, MUTED, false);
        plot.setLineSpacing(0,1.14f);
        plot.setMaxLines(5);
        plot.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout caption = ui.row();
        caption.addView(meta, ui.weight());
        back = ui.button(getString(R.string.touch_player_back), this::finish);
        back.setVisibility(touchMode() ? View.VISIBLE : View.GONE);
        caption.addView(back);
        copy.addView(caption);
        ui.gap(copy,5);
        copy.addView(title);
        ui.gap(copy,10);
        copy.addView(plot,new LinearLayout.LayoutParams(FILL,0,1));
        LinearLayout actions = ui.row();
        play = ui.button("", this::primaryAction);
        actions.addView(play);
        ui.gap(actions,8);
        star = ui.button("", commands::toggleFavorite);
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
        ui.gap(toolbar, 8);
        toolbar.addView(ui.button(getString(R.string.refresh), this::refreshWhenDue));
        ui.gap(toolbar, 8);
        toolbar.addView(ui.button(getString(R.string.series_actions), () -> commands.open(item, TvUi.cursor(grid))));
        ui.gap(toolbar, 12);
        message = ui.line("",15,MUTED,false);
        toolbar.addView(message,ui.weight());
        elsewhere = ui.button(getString(R.string.other_sites), () -> {
            Intent query = new Intent(this, MainActivity.class).putExtra(MainActivity.SEARCH, item.title);
            setResult(RESULT_OK, query);
            // Opened from a notification or the TV home screen, there is no catalogue waiting underneath.
            if (getCallingActivity() == null) startActivity(query.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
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
        grid.setOnItemClickListener((parent, view, pos, id) -> {
            DetailSelection selection = playlist.selection();
            if (selection != null && selection.episodeAt(pos) != null) watch(selection.visible.get(pos));
        });
        grid.setOnItemLongClickListener((parent, view, pos, id) -> {
            DetailSelection selection = playlist.selection();
            if (selection == null) return true;
            Episode target = selection.episodeAt(pos);
            if (target != null && target.confirmed()) commands.confirmWatched(target, false);
            return true;
        });
        screen.addView(grid,new LinearLayout.LayoutParams(FILL,0,1));
        setContentView(screen);
    }

    void watched() {
        playlist.remember(null);
        restoreCurrent();
        grid.requestFocus();
    }

    private void refreshWhenDue() {
        if (loader.busy()) return;
        clock.reset();
        boolean first = playlist.selection() == null;
        if (first) {
            play.setText(R.string.loading);
            message.setText("");
        } else message.setText(R.string.loading);
        loader.load(item, first);
    }

    /** Cached coordinates are placeholders only. Playback and favorite tracking require fresh details. */
    void preview(Details saved) {
        if (playlist.selection() != null) return;
        item = saved.show;
        updateHeader();
        if (saved.episodes.isEmpty()) return;
        playlist.preview(saved, library.last(item));
        fresh = library.newEpisodes(item, others);
        grid.setEnabled(false);
        grid.setFocusable(false);
        episodes.notifyDataSetChanged();
        message.setText(getString(R.string.pref_value, getString(R.string.season, playlist.rows().season),
                getString(R.string.cached)));
    }

    void display(Details result) {
        DetailSelection selection = playlist.selection();
        if (result != null && playlist.clearPreview()) {
            grid.setEnabled(true);
            grid.setFocusable(true);
            episodes.notifyDataSetChanged();
        }
        if (selection != null && !selection.accepts(result)) {
            message.setText(R.string.detail_refresh_failed);
            return;
        }
        // Consume the shortcut once, only on delivery of fresh source data.
        String requested = continuation;
        continuation = null;
        boolean moveFocus = initialFocus && star.hasFocus();
        initialFocus = false;
        if (result != null) {
            item = result.show;
            library.observe(result);
            setResult(RESULT_OK, withItem(new Intent(),item));
            updateHeader();
        }
        play.setEnabled(true);
        if (result == null || result.episodes.isEmpty()) {
            message.setText(result == null ? R.string.load_failed : R.string.no_episodes);
            play.setText(R.string.retry);
            if (moveFocus) elsewhere.requestFocus();
            return;
        }
        if (selection != null) {
            restoreSelection(result);
            return;
        }
        Episode target = focusLatest ? firstNew(result) : null;
        playlist.remember(target);
        showSeason(result, 0, target);
        if (requested != null) {
            Library.Record record = library.last(item);
            int index = DetailSelection.shortcut(result, requested, record, replayRequested);
            if (index >= 0) {
                play.requestFocus();
                watch(index, replayRequested);
                return;
            }
        }
        if (moveFocus) {
            if (playlist.selection().targetFound) grid.requestFocus();
            else play.requestFocus();
        }
    }

    /** After several releases, continue with the earliest one. The latest would spoil the others. */
    private Episode firstNew(Details result) {
        NewEpisodes released = library.newEpisodes(item, others);
        Episode first = null;
        if (released != null) for (Episode episode : result.episodes)
            if (released.contains(episode) && (first == null || episode.number < first.number)) first = episode;
        return first;
    }

    void favoritesChanged() {
        DetailSelection selection = playlist.selection();
        if (selection != null && library.favorite(item)) library.observe(selection.details);
        updateHeader();
    }

    void updateHeader() {
        title.setText(item.title);
        meta.setText(ShowText.metadata(item, library.language()));
        plot.setText(item.description.isEmpty() ? getString(R.string.no_plot) : item.description);
        synopsis.setVisibility(item.description.isEmpty() ? View.GONE : View.VISIBLE);
        commands.bind(item, star);
    }

    private void restoreCurrent() {
        DetailSelection current = playlist.selection();
        if (current != null) restoreSelection(current.details);
    }

    private void restoreSelection(Details result) {
        // Read the cursor on delivery: the viewer can navigate during a refresh.
        DetailSelection selection = playlist.selection();
        showSeason(result, selection.season, selection.episodeAt(TvUi.cursor(grid)));
    }

    private void showSeason(Details details, int selected, Episode focus) {
        int offset = selected != 0 && focus != null ? TvUi.offset(grid) : 0;
        Library.Record record = library.last(item);
        fresh = library.newEpisodes(item, others);
        DetailSelection selection = playlist.select(details, record, selected, focus);
        season.setVisibility(View.VISIBLE);
        String name = getString(R.string.season, selection.season);
        season.setText(selection.seasons.size() > 1 ? getString(R.string.dropdown, name) : name);
        int start = playlist.primary(touchMode());
        Episode episode = details.episodes.get(start);
        boolean resume = playlist.resuming(start) || library.position(item,episode) > 0;
        String action = getString(playlist.replaying(start) ? R.string.player_replay
                : resume ? R.string.resume : R.string.player_play);
        play.setText(getString(R.string.play_label, action, episode.number));
        String info = record == null ? getString(R.string.episode_count, details.episodes.size())
                : ShowText.progress(this,record);
        if (details.episodes.stream().anyMatch(e -> Episode.PROVISIONAL.equals(e.label))) {
            info += "   ·   " + getString(R.string.provisional);
        }
        message.setText(info);
        episodes.notifyDataSetChanged();
        TvUi.restore(grid, selection.position, offset);
    }

    private void chooseSeason() {
        DetailSelection selection = playlist.selection();
        List<Integer> seasons = selection.seasons;
        if (seasons.size() < 2) { grid.requestFocus(); return; }
        List<String> labels = new ArrayList<>();
        for (int value : seasons) labels.add(getString(R.string.season,value));
        ui.choose(getString(R.string.episodes), labels, seasons.indexOf(selection.season), index -> {
            // The refresh clock may have replaced the playlist while the dialog was open.
            int selected = seasons.get(index);
            DetailSelection current = playlist.selection();
            if (!current.seasons.contains(selected)) return;
            showSeason(current.details, selected, null);
            grid.requestFocus();
        });
    }

    private void primaryAction() {
        if (playlist.selection() == null) refreshWhenDue();
        else watch(playlist.primary(touchMode()));
    }

    private void watch(int index) {
        watch(index, false);
    }

    private void watch(int index, boolean replay) {
        Details details = playlist.selection().details;
        playFrom(details, index, replay ? 0 : library.position(item, details.episodes.get(index)));
    }

    void playFrom(Details details, int index, long position) {
        if (!playlist.start(details, index)) return;
        refreshOnResume = true;
        PlayerActivity.open(this, details, index, position);
    }

    @Override protected void onPointerDown() {
        initialFocus = false;
        continuation = null;
    }

    @Override protected void onInputModeChanged() {
        if (back != null) back.setVisibility(touchMode() ? View.VISIBLE : View.GONE);
        restoreCurrent();
    }

    @Override protected boolean handleKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) onPointerDown();
        return super.handleKeyEvent(event);
    }

    @Override protected void onResume() {
        super.onResume();
        if (item == null) return;
        if (refreshOnResume) {
            refreshOnResume = false;
            restoreCurrent();
            refreshWhenDue();
        }
        clock.resume();
    }

    @Override protected void onPause() {
        continuation = null;
        clock.pause();
        if (loader.cancel()) refreshOnResume = true;
        super.onPause();
    }

    private final class Episodes extends BaseAdapter {
        @Override public int getCount() { return playlist.rows() == null ? 0 : playlist.rows().visible.size(); }
        @Override public Episode getItem(int position) { return playlist.rows().episodeAt(position); }
        @Override public long getItemId(int position) { return playlist.rows().visible.get(position); }
        @Override public View getView(int position, View recycled, ViewGroup parent) {
            TextView label = (TextView) recycled;
            if (label == null) {
                label = ui.line("",15,TEXT,true);
                label.setGravity(Gravity.CENTER);
                label.setLayoutParams(new AbsListView.LayoutParams(FILL, ui.dp(touchMode() ? 49 : 43)));
            }
            Episode episode = getItem(position);
            boolean marked = touchMode() && playlist.marked(episode);
            boolean released = fresh != null && fresh.contains(episode);
            label.setBackground(ui.box(marked || released ? 0xFF213B39 : PANEL, 10, marked ? MINT : 0));
            long resume = library.position(item,episode);
            boolean watched = library.watched(item, episode), tentative = resume == 0 && !episode.label.isEmpty();
            // Unwatched episodes stand out. Finished and unverified ones step back without disappearing.
            label.setTextColor(resume > 0 ? MINT : ui.contrast(watched || tentative ? MUTED : TEXT));
            String name = getString(R.string.episode,episode.number);
            String text = name;
            if (watched) text += "  ✓";
            else if (tentative) text += "  " + episode.label;
            else if (released) text = "●  " + name;
            label.setText(resume > 0 ? getString(R.string.watched_time,name,PlayerRules.time(resume)) : text);
            label.setContentDescription(released && resume == 0
                    ? name + ", " + getString(R.string.episode_badge) : null);
            return label;
        }
    }
}
