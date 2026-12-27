package app.turkcinema;

import android.annotation.SuppressLint;
import android.content.Context;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One dialog snapshot. Track indices are scoped to a Media3 TrackGroup and cannot be reused across streams. */
@SuppressLint("UnsafeOptInUsageError")
final class PlayerTracks {
    final List<String> labels = new ArrayList<>();
    private final List<String> keys = new ArrayList<>();
    private final List<TrackSelectionOverride> options = new ArrayList<>();
    private final int type;
    int selected;

    PlayerTracks(Context context, Tracks tracks, boolean captions) {
        type = captions ? C.TRACK_TYPE_TEXT : C.TRACK_TYPE_AUDIO;
        labels.add(context.getString(captions ? R.string.off_label : R.string.player_auto));
        Locale locale = context.getResources().getConfiguration().getLocales().get(0);
        for (Tracks.Group group : tracks.getGroups()) {
            if (group.getType() != type) continue;
            for (int i = 0; i < group.length; i++) {
                if (!group.isTrackSupported(i)) continue;
                options.add(new TrackSelectionOverride(group.getMediaTrackGroup(), i));
                if (group.isTrackSelected(i)) selected = options.size();
                Format format = group.getTrackFormat(i);
                if (!captions) keys.add(AudioChoice.key(format.language, format.label));
                String title = format.label == null ? "" : format.label.trim();
                if (format.language != null && !"und".equals(format.language)) {
                    String language = Locale.forLanguageTag(format.language).getDisplayLanguage(locale);
                    if (!language.isEmpty() && !language.equalsIgnoreCase(title))
                        title = title.isEmpty() ? language : language + " · " + title;
                }
                String number = context.getString(R.string.playback_track, options.size());
                labels.add(title.isEmpty() ? number : number + " · " + title);
            }
        }
    }

    int preferred(String key) { return AudioChoice.find(keys, key); }
    String key(int index) { return index == 0 ? "" : keys.get(index - 1); }

    boolean available() { return options.size() >= (type == C.TRACK_TYPE_TEXT ? 1 : 2); }

    // Adaptive playback can issue a new snapshot while a track dialog is open.
    boolean matches(PlayerTracks current) {
        return current != null && current.type == type && current.options.equals(options);
    }

    TrackSelectionParameters select(TrackSelectionParameters current, int index) {
        var builder = current.buildUpon().clearOverridesOfType(type)
                .setTrackTypeDisabled(type, type == C.TRACK_TYPE_TEXT && index == 0);
        if (index > 0) builder.setOverrideForType(options.get(index - 1));
        return builder.build();
    }
}
