package app.turkcinema;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.ViewGroup;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

import app.turkcinema.Models.Stream;

@SuppressLint("UnsafeOptInUsageError")
final class PlayerNative {
    private final PlayerView view;
    private final ExoPlayer exo;
    private final TreeMap<Integer, TrackSelectionOverride> heights = new TreeMap<>();
    private int quality;

    PlayerNative(Context context, ViewGroup container, Stream stream,
                 long position, boolean play, Runnable onTracks) {
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent("TurkCinema/1 (Android TV)");
        if (PlayerRules.https(stream.referer)) {
            http.setDefaultRequestProperties(Collections.singletonMap("Referer", stream.referer));
        }
        exo = new ExoPlayer.Builder(context)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(context).setDataSourceFactory(http))
                .setAudioAttributes(AudioAttributes.DEFAULT, true)
                .setHandleAudioBecomingNoisy(true)
                .build();
        view = new PlayerView(context);
        view.setUseController(false);
        view.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
        container.addView(view);
        view.setPlayer(exo);
        view.requestFocus();
        exo.addListener(new Player.Listener() {
            @Override public void onTracksChanged(Tracks tracks) {
                heights.clear();
                for (Tracks.Group group : tracks.getGroups()) {
                    if (group.getType() != C.TRACK_TYPE_VIDEO) continue;
                    for (int i = 0; i < group.length; i++) {
                        int height = group.getTrackFormat(i).height;
                        if (height > 0 && group.isTrackSupported(i)) {
                            heights.putIfAbsent(height, new TrackSelectionOverride(group.getMediaTrackGroup(), i));
                        }
                    }
                }
                if (!heights.containsKey(quality)) quality = 0;
                onTracks.run();
            }
        });
        exo.setMediaItem(MediaItem.fromUri(stream.url), position);
        exo.setPlayWhenReady(play);
        exo.prepare();
    }

    boolean failed() { return exo.getPlayerError() != null; }
    boolean ready() { return exo.getPlaybackState() == Player.STATE_READY; }
    boolean ended() { return exo.getPlaybackState() == Player.STATE_ENDED; }
    boolean playing() { return exo.getPlayWhenReady() && !ended(); }
    long position() { return Math.max(0, exo.getCurrentPosition()); }
    long duration() { return Math.max(0, exo.getDuration()); }
    void setPlaying(boolean play) { exo.setPlayWhenReady(play); }
    void seek(long ms) { if (exo.isCurrentMediaItemSeekable()) exo.seekTo(ms); }

    void resize(int size) {
        view.setResizeMode(size == 0 ? AspectRatioFrameLayout.RESIZE_MODE_FIT :
                size == 1 ? AspectRatioFrameLayout.RESIZE_MODE_ZOOM : AspectRatioFrameLayout.RESIZE_MODE_FILL);
    }

    String qualityLabel() {
        if (heights.size() < 2) return null;
        return quality == 0 ? view.getContext().getString(R.string.player_auto) : quality + "p";
    }

    Map<String, Integer> qualities() {
        Map<String, Integer> choices = new LinkedHashMap<>();
        choices.put(view.getContext().getString(R.string.player_auto), 0);
        for (Integer height : heights.descendingKeySet()) choices.put(height + "p", height);
        return choices;
    }

    void selectQuality(int height) {
        if (height != 0 && !heights.containsKey(height)) return;
        quality = height;
        var builder = exo.getTrackSelectionParameters().buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO);
        if (height != 0) builder.setOverrideForType(heights.get(height));
        exo.setTrackSelectionParameters(builder.build());
    }

    void release() {
        view.setPlayer(null);
        exo.release();
        ((ViewGroup) view.getParent()).removeView(view);
    }
}
