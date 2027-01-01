package app.turkcinema;

import android.content.Context;
import android.text.TextUtils;
import app.turkcinema.Models.Show;
import app.turkcinema.sources.Sources;
import java.util.ArrayList;
import java.util.List;

/** Consistent metadata for posters, spotlight and the detail page. */
final class ShowText {
    private ShowText() {}

    static String source(Show item) {
        return Sources.name(item.source);
    }

    static String providers(Context context, Show item, ShowGroups groups) {
        int count = groups == null ? 1 : groups.siteCount(item);
        return count > 1 ? context.getString(R.string.variant_count, count) : source(item);
    }

    static String metadata(Show item, String language) {
        List<String> values = new ArrayList<>();
        if (!item.year.isEmpty()) values.add(item.year);
        if (!item.genres.isEmpty()) values.add(Catalog.genreLabel(item.genres, language));
        values.add(source(item));
        return TextUtils.join("   ·   ", values);
    }

    static String progress(Context context, Library.Record record) {
        String text = context.getString(R.string.player_season, record.season, record.number);
        if (record.completed) return text + "   ·   " + context.getString(R.string.done_label);
        return record.position > 0 ? text + "   ·   " + PlayerRules.time(record.position) : text;
    }

    static String badge(Context context, int count) {
        return count == 1 ? context.getString(R.string.episode_badge)
                : context.getString(R.string.episode_badge_count, count);
    }

    static String arrivals(Context context, NewEpisodes fresh) {
        return fresh.count() == 1 ? context.getString(R.string.player_season, fresh.season, fresh.last)
                : context.getString(R.string.episode_range, fresh.season, fresh.first, fresh.last);
    }

    static String shortArrivals(Context context, NewEpisodes fresh) {
        return fresh.count() == 1 ? context.getString(R.string.short_episode, fresh.season, fresh.last)
                : context.getString(R.string.short_range, fresh.season, fresh.first, fresh.last);
    }

    static String cardProgress(Context context, Library.Record record) {
        return episodeLabel(context, record, R.string.poster_episode);
    }

    static String shortProgress(Context context, Library.Record record) {
        return episodeLabel(context, record, R.string.short_episode);
    }

    /** Continue names the playable target. History still describes what was actually watched. */
    static String continuation(Context context, Library.Record record) {
        if (record.completed) return upcoming(context, record, R.string.player_season);
        String label = progress(context, record);
        ContinueProgress progress = ContinueProgress.of(record);
        return progress == null ? label : label + "  ·  " + context.getString(R.string.continue_remaining,
                progress.percentLabel(), progress.minutes);
    }

    /** The same target on a card, which shows the remaining time on its own line. */
    static String target(Context context, Library.Record record) {
        return record.completed ? upcoming(context, record, R.string.short_episode)
                : context.getString(R.string.player_season, record.season, record.number);
    }

    private static String upcoming(Context context, Library.Record record, int format) {
        return record.nextEpisode == 0 ? context.getString(R.string.continue_check)
                : context.getString(R.string.continue_next,
                        context.getString(format, record.season, record.nextEpisode));
    }

    static String left(Context context, long position, ContinueProgress progress) {
        return progress == null ? PlayerRules.time(position)
                : context.getString(R.string.episode_left, progress.minutes);
    }

    private static String episodeLabel(Context context, Library.Record record, int format) {
        String episode = context.getString(format, record.season, record.number);
        return record.completed ? episode + "  ✓" : episode;
    }
}
