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
import app.turkcinema.sources.SnapshotPolicy;
import app.turkcinema.sources.Sources;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;
import static app.turkcinema.TvUi.*;

/** Displays a single source's series and keeps the episode selection when returning from playback. */
public final class DetailActivity extends TvActivity {
    private Show item;
    private FavoriteMenu favorites;
    private LinkedFavorites linked;
    private DetailSelection selection;
    private DetailSelection preview;
    private Future<?> job;
    private int generation;
    private String continuation;
    private boolean refreshOnResume = true, initialFocus = true;
    private final RefreshClock clock = new RefreshClock(this, this::refreshWhenDue);
    private TextView title, meta, plot, play, star, season, synopsis, message, elsewhere;
    private GridView grid;
    private TextView back;
    private Episode touched;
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
        item = readItem(getIntent());
        if (item == null) { finish(); return; }
        favorites = new FavoriteMenu(this);
        EpisodeNotifications.dismiss(this, item);
        if (saved == null && getIntent().getBooleanExtra("continue", false)) continuation = item.id();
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
        top.addView(poster, ui.dp(171), ui.dp(249));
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
        star = ui.button("", this::toggleFavorite);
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
        toolbar.addView(ui.button(getString(R.string.series_actions), this::seriesActions));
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
        grid.setOnItemClickListener((parent, view, pos, id) -> {
            if (selection != null) watch(selection.visible.get(pos));
        });
        grid.setOnItemLongClickListener((parent, view, pos, id) -> {
            if (selection == null) return true;
            Episode target = selection.episodeAt(pos);
            if (target != null && target.confirmed()) confirmWatched(target, false);
            return true;
        });
        screen.addView(grid,new LinearLayout.LayoutParams(FILL,0,1));
        setContentView(screen);
    }

    private void seriesActions() {
        TvUi.Menu menu = ui.new Menu();
        sourceActions(menu);
        if (library.favorite(item)) {
            String label = getString(R.string.favorite_move);
            if (linked.items.size() > 1) label += " · " + ShowText.source(item);
            menu.add(label, ignored -> favorites.move(item, this::updateHeader));
        } else if (linked.items.size() == 1) menu.add(getString(R.string.mark), ignored -> toggleFavorite());
        EpisodeAlertMenu.favorite(this, menu, linked.saved());
        List<Episode> confirmed = new ArrayList<>();
        if (selection != null) {
            for (int index : selection.visible) {
                Episode episode = selection.details.episodes.get(index);
                if (episode.confirmed()) confirmed.add(episode);
            }
        }
        if (!confirmed.isEmpty()) {
            menu.add(getString(R.string.watched_episode), ignored -> {
                List<String> labels = new ArrayList<>();
                for (Episode e : confirmed) labels.add(getString(R.string.episode, e.number)
                        + (library.watched(item, e) ? "  ✓" : ""));
                int cursor = confirmed.indexOf(selection.episodeAt(TvUi.cursor(grid)));
                ui.choose(getString(R.string.watched_episode), labels, Math.max(0, cursor),
                        index -> confirmWatched(confirmed.get(index), false));
            });
            menu.add(getString(R.string.watched_season), ignored -> confirmWatched(confirmed.get(0), true));
        }
        menu.show(item.title, 0);
    }

    private void sourceActions(TvUi.Menu menu) {
        if (linked.items.size() == 1) return;
        LinkedFavorites snapshot = linked;
        if (!snapshot.all()) menu.add(getString(R.string.variant_follow, snapshot.items.size()),
                ignored -> favorites.toggle(snapshot, this::favoritesChanged));
        menu.add(getString(R.string.favorite_sites),
                ignored -> favorites.sources(snapshot, this::favoritesChanged));
        if (selection == null) return;
        Details target = selection.details;
        for (Show other : snapshot.items) {
            if (other.id().equals(item.id())) continue;
            Library.Record saved = library.last(other);
            int index = library.transferIndex(target, saved);
            if (index < 0) continue;
            String from = ShowText.source(other) + " · " + ShowText.progress(this, saved);
            menu.add(getString(R.string.variant_resume, from), ignored ->
                    new AlertDialog.Builder(this).setTitle(item.title)
                            .setMessage(getString(R.string.variant_warning, from, ShowText.source(item)))
                            .setNegativeButton(R.string.input_cancel, null)
                            .setPositiveButton(android.R.string.ok, (d, which) -> {
                                if (selection != null && selection.details == target) {
                                    refreshOnResume = true;
                                    touched = target.episodes.get(index);
                                    PlayerActivity.open(this, target, index, saved.position);
                                }
                            }).show());
        }
    }

    private void confirmWatched(Episode target, boolean season) {
        Details snapshot = selection.details;
        String label = season ? getString(R.string.season, target.season)
                : getString(R.string.short_episode, target.season, target.number);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(item.title + " · " + label)
                .setMessage(season ? R.string.watched_confirm_season : R.string.watched_confirm_episode)
                .setNegativeButton(R.string.input_cancel, null)
                .setPositiveButton(android.R.string.ok, (d, which) -> {
                    library.markWatched(snapshot, target, season);
                    touched = null;
                    restoreSelection(selection.details);
                    grid.requestFocus();
                }).show();
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }

    private void refreshWhenDue() {
        if (job != null) return;
        clock.reset();
        if (selection == null) {
            play.setText(R.string.loading);
            message.setText("");
        } else message.setText(R.string.loading);
        int request = ++generation;
        Show requested = item;
        boolean first = selection == null;
        int interval = library.refreshMinutes();
        Sources sources = app.sources;
        job = app.io.submit(() -> {
            CatalogCache cache = new CatalogCache(app);
            String host = sources.address(requested.source);
            if (first) {
                Details saved = cache.details(host, requested, interval);
                if (saved != null) runOnUiThread(() -> preview(request, saved));
            }
            try (SnapshotPolicy policy = new SnapshotPolicy(() -> cache.discardDetails(host, requested))) {
                Details loaded = sources.details(requested);
                runOnUiThread(() -> display(request, loaded));
                if (policy.allowed() && loaded.show.id().equals(requested.id())) cache.storeDetails(host, loaded);
            } catch (IOException | RuntimeException unavailable) {
                runOnUiThread(() -> display(request, null));
            }
        });
    }

    /** Cached coordinates are placeholders only. Playback and favorite tracking require fresh details. */
    private void preview(int request, Details saved) {
        if (request != generation || job == null || selection != null || isFinishing() || isDestroyed()) return;
        item = saved.show;
        updateHeader();
        if (saved.episodes.isEmpty()) return;
        Library.Record record = library.last(item);
        int resume = record == null ? -1 : saved.resumeIndex(record.season, record.number, record.completed);
        preview = new DetailSelection(saved, resume, 0, null);
        grid.setEnabled(false);
        grid.setFocusable(false);
        episodes.notifyDataSetChanged();
        message.setText(getString(R.string.pref_value, getString(R.string.season, preview.season),
                getString(R.string.cached)));
    }

    private void display(int request, Details result) {
        if (request != generation || job == null || isFinishing() || isDestroyed()) return;
        job = null;
        if (preview != null && result != null) {
            preview = null;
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
        Episode latest = getIntent().getExtras().getBoolean("latest", false) ? library.newEpisode(item) : null;
        touched = latest;
        showSeason(result, 0, latest);
        if (requested != null) {
            Library.Record record = library.last(item);
            boolean replay = getIntent().getBooleanExtra("replay", false);
            int index = DetailSelection.shortcut(result, requested, record, replay);
            if (index >= 0) {
                play.requestFocus();
                watch(index, replay);
                return;
            }
        }
        if (moveFocus) {
            if (selection.targetFound) grid.requestFocus();
            else play.requestFocus();
        }
    }

    private void toggleFavorite() {
        favorites.toggle(linked, this::favoritesChanged);
    }

    private void favoritesChanged() {
        if (selection != null && library.favorite(item)) library.observe(selection.details);
        updateHeader();
    }

    private void updateHeader() {
        title.setText(item.title);
        meta.setText(ShowText.metadata(item, library.language()));
        plot.setText(item.description.isEmpty() ? getString(R.string.no_plot) : item.description);
        synopsis.setVisibility(item.description.isEmpty() ? View.GONE : View.VISIBLE);
        java.util.Set<String> enabled = library.enabledSources().keySet();
        linked = LinkedFavorites.of(library, item, ShowVariants.read(getIntent(), item, app.sources, enabled), enabled);
        star.setText(favorites.heart(linked));
        star.setSelected(linked.all());
    }

    private void restoreSelection(Details result) {
        // Read the cursor on delivery: the viewer can navigate during a refresh.
        showSeason(result, selection.season, selection.episodeAt(TvUi.cursor(grid)));
    }

    private void showSeason(Details details, int selected, Episode focus) {
        int offset = selected != 0 && focus != null ? TvUi.offset(grid) : 0;
        Library.Record record = library.last(item);
        int next = record == null ? -1 : details.resumeIndex(record.season,record.number,record.completed);
        int replay = next < 0 && record != null && record.completed
                ? details.resumeIndex(record.season, record.number, false) : -1;
        selection = new DetailSelection(details, next >= 0 ? next : replay, selected, focus);
        season.setVisibility(View.VISIBLE);
        String name = getString(R.string.season, selection.season);
        season.setText(selection.seasons.size() > 1 ? getString(R.string.dropdown, name) : name);
        int start = primaryIndex();
        Episode episode = details.episodes.get(start);
        boolean resume = next == start || library.position(item,episode) > 0;
        String action = getString(replay == start ? R.string.player_replay : resume ? R.string.resume : R.string.player_play);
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
        List<Integer> seasons = selection.seasons;
        if (seasons.size() < 2) { grid.requestFocus(); return; }
        List<String> labels = new ArrayList<>();
        for (int value : seasons) labels.add(getString(R.string.season,value));
        ui.choose(getString(R.string.episodes), labels, seasons.indexOf(selection.season), index -> {
            // The refresh clock may have replaced the playlist while the dialog was open.
            int selected = seasons.get(index);
            if (!selection.seasons.contains(selected)) return;
            showSeason(selection.details, selected, null);
            grid.requestFocus();
        });
    }

    private int primaryIndex() {
        if (touchMode() && touched != null && selection.season == touched.season) {
            int match = selection.details.resumeIndex(touched.season, touched.number, false);
            if (match >= 0 && selection.details.episodes.get(match).confirmed()) return match;
        }
        return selection.primary;
    }

    private void primaryAction() {
        if (selection == null) refreshWhenDue();
        else watch(primaryIndex());
    }

    private void watch(int index) {
        watch(index, false);
    }

    private void watch(int index, boolean replay) {
        refreshOnResume = true;
        Details details = selection.details;
        touched = details.episodes.get(index);
        PlayerActivity.open(this, details, index, replay ? 0 : library.position(item, touched));
    }

    @Override protected void onPointerDown() {
        initialFocus = false;
        continuation = null;
    }

    @Override protected void onInputModeChanged() {
        if (back != null) back.setVisibility(touchMode() ? View.VISIBLE : View.GONE);
        if (selection != null) restoreSelection(selection.details);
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
            if (selection != null) restoreSelection(selection.details);
            refreshWhenDue();
        }
        clock.resume();
    }

    @Override protected void onPause() {
        continuation = null;
        clock.pause();
        if (job != null) {
            generation++;
            job.cancel(true);
            job = null;
            refreshOnResume = true;
        }
        super.onPause();
    }

    private final class Episodes extends BaseAdapter {
        private DetailSelection rows() { return selection == null ? preview : selection; }
        @Override public int getCount() { return rows() == null ? 0 : rows().visible.size(); }
        @Override public Episode getItem(int position) { return rows().episodeAt(position); }
        @Override public long getItemId(int position) { return rows().visible.get(position); }
        @Override public View getView(int position, View recycled, ViewGroup parent) {
            TextView label = (TextView) recycled;
            if (label == null) {
                label = ui.line("",15,TEXT,true);
                label.setGravity(Gravity.CENTER);
                label.setLayoutParams(new AbsListView.LayoutParams(FILL, ui.dp(touchMode() ? 49 : 43)));
            }
            Episode episode = getItem(position);
            boolean marked = touchMode() && touched != null && touched.season == episode.season
                    && touched.number == episode.number;
            label.setBackground(ui.box(marked ? 0xFF213B39 : PANEL, 10, marked ? MINT : 0));
            long resume = library.position(item,episode);
            label.setTextColor(resume > 0 ? MINT : TEXT);
            String name = getString(R.string.episode,episode.number);
            if (library.watched(item, episode)) name += "  ✓";
            else if (resume == 0 && !episode.label.isEmpty()) name += "  " + episode.label;
            label.setText(resume > 0 ? getString(R.string.watched_time,name,PlayerRules.time(resume)) : name);
            return label;
        }
    }
}
