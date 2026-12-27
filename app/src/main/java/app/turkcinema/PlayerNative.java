package app.turkcinema;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.ViewGroup;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.datasource.okhttp.OkHttpDataSource;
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
final class PlayerNative extends PlayerEngine {
    private final PlayerView view;
    private final ExoPlayer exo;
    private TrackSelectionParameters automatic;
    private PlayerTracks audio, captions;
    private final PlayerPreferences preferences;
    private boolean choseAudio;
    private final TreeMap<Integer, TrackSelectionOverride> heights = new TreeMap<>();
    private final PlayerQuality quality;
    private int renderedWidth, renderedHeight;
    private boolean firstFrame;

    PlayerNative(Context context, ViewGroup container, Stream stream,
                 long position, boolean play, PlayerPreferences preferences, Runnable onTracks) {
        this.preferences = preferences;
        PlaybackPolicy policy = preferences.quality();
        CinemaApp app = (CinemaApp) context.getApplicationContext();
        String agent = "TurkCinema/1 (Android TV)";
        HttpDataSource.Factory http = app.mediaProxy == null
                ? new DefaultHttpDataSource.Factory().setUserAgent(agent)
                : new OkHttpDataSource.Factory(app.mediaProxy).setUserAgent(agent);
        if (PlayerRules.https(stream.referer)) {
            http.setDefaultRequestProperties(Collections.singletonMap("Referer", stream.referer));
        }
        view = new PlayerView(context);
        quality = new PlayerQuality(stream.label, policy);
        exo = new ExoPlayer.Builder(context)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(context).setDataSourceFactory(http))
                .setAudioAttributes(AudioAttributes.DEFAULT, true)
                .setHandleAudioBecomingNoisy(true)
                .build();
        configure(() -> prepare(context, container, stream, position, play, policy, onTracks));
    }

    private void prepare(Context context, ViewGroup container, Stream stream, long position,
                         boolean play, PlaybackPolicy policy, Runnable onTracks) {
        // A labelled fallback playlist can itself be adaptive. Keep the requested rendition.
        automatic = exo.getTrackSelectionParameters();
        var initial = automatic.buildUpon();
        if (PlayerQuality.fixed(stream.label) || policy == PlaybackPolicy.STANDARD) {
            initial.setMinVideoSize(0, quality.preferred()).setMaxVideoSize(Integer.MAX_VALUE, quality.preferred());
        } else if (policy.limit > 0) initial.setMaxVideoSize(Integer.MAX_VALUE, policy.limit);
        else if (policy == PlaybackPolicy.SAVER) initial.setForceLowestBitrate(true);
        else if (policy == PlaybackPolicy.MAXIMUM) initial.setForceHighestSupportedBitrate(true);
        exo.setTrackSelectionParameters(initial.build());
        view.setUseController(false);
        view.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
        container.addView(view);
        view.setPlayer(exo);
        view.requestFocus();
        exo.addListener(new Player.Listener() {
            @Override public void onRenderedFirstFrame() { if (!closed()) firstFrame = true; }
            @Override public void onVideoSizeChanged(VideoSize size) {
                if (closed() || size.height <= 0 || renderedHeight == size.height && renderedWidth == size.width) return;
                renderedWidth = size.width;
                renderedHeight = size.height;
                onTracks.run();
            }

            @Override public void onTracksChanged(Tracks tracks) {
                // A stop or error can temporarily clear the tracks needed for recovery.
                if (closed() || tracks.getGroups().isEmpty()) return;
                audio = new PlayerTracks(context, tracks, false);
                captions = new PlayerTracks(context, tracks, true);
                if (!tracks.containsType(C.TRACK_TYPE_VIDEO)) {
                    onTracks.run();
                    return;
                }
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
                quality.tracks(heights.navigableKeySet());
                int preferred = choseAudio || !audio.available() ? 0 : audio.preferred(preferences.audioKey());
                if (preferred > 0) {
                    choseAudio = true;
                    automatic = audio.select(automatic, preferred);
                }
                if (preferred > 0 || heights.size() > 1) applyQuality();
                onTracks.run();
            }
        });
        exo.setMediaItem(MediaItem.fromUri(stream.url), position);
        exo.setPlayWhenReady(play);
        exo.prepare();
    }

    boolean failed() { return exo.getPlayerError() != null; }

    boolean transportFailed() {
        PlaybackException error = exo.getPlayerError();
        return error != null && (error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                || error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT);
    }

    boolean staleLink() {
        PlaybackException error = exo.getPlayerError();
        if (error == null || !(error.getCause() instanceof HttpDataSource.InvalidResponseCodeException http))
            return false;
        return http.responseCode == 403 || http.responseCode == 404 || http.responseCode == 410;
    }

    int renderedHeight() { return renderedHeight; }

    String dimensions() {
        return renderedWidth > 0 ? renderedWidth + " × " + renderedHeight
                : renderedHeight > 0 ? renderedHeight + "p" : "";
    }

    void speed(int percent) { exo.setPlaybackSpeed(percent / 100f); }

    PlayerTracks tracks(boolean subtitles) {
        PlayerTracks list = subtitles ? captions : audio;
        return list != null && list.available() ? list : null;
    }

    void selectTrack(PlayerTracks list, int index) {
        if (list == null || !list.matches(audio) && !list.matches(captions)) return;
        if (list.matches(audio)) {
            choseAudio = true;
            preferences.audioKey(list.key(index));
        }
        // Keep audio and text choices when the video rendition changes.
        automatic = list.select(automatic, index);
        applyQuality();
    }

    boolean waitingForFrame() {
        return !firstFrame && exo.getCurrentTracks().containsType(C.TRACK_TYPE_VIDEO);
    }
    boolean ready() {
        if (exo.getPlaybackState() != Player.STATE_READY) return false;
        if (firstFrame || !exo.getPlayWhenReady()) return true;
        Tracks tracks = exo.getCurrentTracks();
        return tracks.containsType(C.TRACK_TYPE_AUDIO) && !tracks.containsType(C.TRACK_TYPE_VIDEO);
    }
    boolean ended() { return exo.getPlaybackState() == Player.STATE_ENDED; }
    boolean playing() { return exo.getPlayWhenReady() && !ended(); }
    long position() { return Math.max(0, exo.getCurrentPosition()); }
    long duration() { return Math.max(0, exo.getDuration()); }
    boolean canSkipIntro() {
        return firstFrame && ready() && !exo.isPlayingAd() && !exo.isCurrentMediaItemLive()
                && exo.isCurrentMediaItemSeekable() && IntroMarker.limit(duration()) >= IntroMarker.MIN_MS;
    }
    void setPlaying(boolean play) { exo.setPlayWhenReady(play); }
    void seek(long ms) { if (exo.isCurrentMediaItemSeekable()) exo.seekTo(ms); }

    void resize(int size) {
        view.setResizeMode(size == 0 ? AspectRatioFrameLayout.RESIZE_MODE_FIT :
                size == 1 ? AspectRatioFrameLayout.RESIZE_MODE_ZOOM : AspectRatioFrameLayout.RESIZE_MODE_FILL);
    }

    String qualityLabel() {
        if (heights.size() < 2) return null;
        return quality.height() == 0 ? view.getContext().getString(R.string.player_auto) : quality.height() + "p";
    }

    Map<String, Integer> qualities() {
        Map<String, Integer> choices = new LinkedHashMap<>();
        choices.put(view.getContext().getString(R.string.player_auto), 0);
        for (Integer height : heights.descendingKeySet()) choices.put(height + "p", height);
        return choices;
    }

    void selectQuality(int height) {
        if (height != 0 && !heights.containsKey(height)) return;
        quality.select(height);
        applyQuality();
    }

    private void applyQuality() {
        TrackSelectionOverride track = heights.get(quality.height());
        var params = track == null ? automatic : automatic.buildUpon().setOverrideForType(track).build();
        if (!params.equals(exo.getTrackSelectionParameters())) exo.setTrackSelectionParameters(params);
    }

    String lowerLabel() {
        int lower = quality.nextHeight(heights.navigableKeySet(), renderedHeight);
        return lower > 0 ? lower + "p" : null;
    }

    boolean retryLower() {
        if (!quality.retryLower(heights.navigableKeySet(), renderedHeight)) return false;
        // stop() retains the item, position and play intent, even on a buffering timeout.
        exo.stop();
        firstFrame = false;
        applyQuality();
        exo.prepare();
        return true;
    }

    @Override void dispose() {
        try {
            view.setPlayer(null);
        } finally {
            try { exo.release(); }
            finally { if (view.getParent() instanceof ViewGroup parent) parent.removeView(view); }
        }
    }
}
