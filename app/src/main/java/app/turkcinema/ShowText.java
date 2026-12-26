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
        return Sources.sites().getOrDefault(item.source, item.source);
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

    static String shortProgress(Context context, Library.Record record) {
        String episode = context.getString(R.string.short_episode, record.season, record.number);
        return record.completed ? episode + "  ✓" : episode;
    }
}
