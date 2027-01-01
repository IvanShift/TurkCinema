package app.turkcinema;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;

import static app.turkcinema.TvUi.*;

/** Episodes of one season. Each tile tells how much is left without opening it. */
final class EpisodeTiles extends BaseAdapter {
    private final TvActivity host;
    private final TvUi ui;
    private final DetailPlaylist playlist;
    private Show show;
    private Library.Record last;
    private NewEpisodes fresh;

    EpisodeTiles(TvActivity host, DetailPlaylist playlist) {
        this.host = host;
        this.ui = host.ui;
        this.playlist = playlist;
    }

    void update(Show show, Library.Record last, NewEpisodes fresh) {
        this.show = show;
        this.last = last;
        this.fresh = fresh;
        notifyDataSetChanged();
    }

    @Override public int getCount() { return playlist.rows() == null ? 0 : playlist.rows().visible.size(); }
    @Override public Episode getItem(int position) { return playlist.rows().episodeAt(position); }
    @Override public long getItemId(int position) { return playlist.rows().visible.get(position); }

    private static final class Tile extends LinearLayout {
        final TextView name, detail;
        final ProgressLine line;

        Tile(TvActivity host) {
            super(host);
            TvUi ui = host.ui;
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER);
            setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
            name = ui.line("", 15, TEXT, true);
            detail = ui.line("", 12, MUTED, false);
            line = new ProgressLine(host);
            addView(name);
            addView(detail);
            LayoutParams place = new LayoutParams(FILL, ui.dp(3));
            place.topMargin = ui.dp(4);
            addView(line, place);
        }
    }

    @Override public View getView(int position, View recycled, ViewGroup parent) {
        Tile tile = (Tile) recycled;
        if (tile == null) {
            tile = new Tile(host);
            tile.setLayoutParams(new AbsListView.LayoutParams(FILL,
                    ui.dp((ui.simple ? 62 : 54) + (host.touchMode() ? 4 : 0))));
        }
        Episode episode = getItem(position);
        long resume = host.library.position(show, episode);
        boolean watched = host.library.watched(show, episode);
        boolean released = fresh != null && fresh.contains(episode);
        ContinueProgress progress = resume <= 0 ? null
                : ContinueProgress.of(resume, host.library.length(show, episode, last));
        boolean provisional = Episode.PROVISIONAL.equals(episode.label);
        String detail = resume > 0 ? ShowText.left(host, resume, progress)
                : watched ? host.getString(R.string.done_label)
                : !provisional && !episode.label.isEmpty() ? episode.label
                : released ? host.getString(R.string.episode_new) : "";
        boolean marked = host.touchMode() && playlist.marked(episode);
        boolean known = resume > 0 || released && !watched;
        tile.setBackground(ui.box(marked || released ? 0xFF213B39 : PANEL, 10, marked ? MINT : 0));
        // Unwatched episodes stand out. Finished and unverified ones step back without disappearing.
        tile.name.setTextColor(ui.contrast(!known && (provisional || !detail.isEmpty()) ? MUTED : TEXT));
        String name = host.getString(R.string.episode, episode.number);
        label(tile.name, provisional && !known ? name + "  ·  " + episode.label : name);
        tile.detail.setTextColor(ui.contrast(known ? MINT : MUTED));
        label(tile.detail, detail);
        tile.detail.setVisibility(detail.isEmpty() ? View.GONE : View.VISIBLE);
        tile.line.show(progress);
        tile.setContentDescription(detail.isEmpty() ? tile.name.getText() : tile.name.getText() + ", " + detail);
        return tile;
    }
}
