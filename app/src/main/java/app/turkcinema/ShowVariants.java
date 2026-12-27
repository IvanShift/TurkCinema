package app.turkcinema;

import android.content.Intent;
import app.turkcinema.Models.Show;
import app.turkcinema.sources.Sources;
import org.json.JSONArray;
import org.json.JSONException;
import java.util.*;

/** Pass only the alternate catalogue pages. A matching title is never proof of episode equivalence. */
final class ShowVariants {
    private static final String EXTRA = "catalogueVariants";
    private static final int MAX_CHARS = 16000, LIMIT = 12;

    private ShowVariants() {}

    static Intent forward(Intent origin, Intent player) {
        String json = origin.getStringExtra(EXTRA);
        if (json != null && json.length() <= MAX_CHARS) player.putExtra(EXTRA, json);
        return player;
    }

    static Intent put(Intent intent, Show selected, ShowGroups groups) {
        List<Show> variants = groups.variants(selected);
        if (variants.size() > 1) intent.putExtra(EXTRA, encode(variants));
        return intent;
    }

    static List<Show> read(Intent intent, Show selected, Sources sources, Set<String> enabled) {
        return decode(intent.getStringExtra(EXTRA), selected, sources, enabled);
    }

    static String encode(List<Show> variants) {
        if (variants.size() > LIMIT) return "";
        JSONArray data = new JSONArray();
        try {
            for (Show show : variants) {
                Show brief = new Show(show.source, show.url, show.title, show.poster, "", show.year, "",
                        show.originalTitle, "");
                data.put(brief.toJson());
            }
            String value = data.toString();
            return value.length() > MAX_CHARS ? "" : value;
        } catch (JSONException invalid) { return ""; }
    }

    static List<Show> decode(String json, Show selected, Sources sources, Set<String> enabled) {
        if (json == null || json.isEmpty() || json.length() > MAX_CHARS) return Collections.emptyList();
        List<Show> candidates = new ArrayList<>();
        candidates.add(selected);
        boolean attached = false;
        try {
            JSONArray data = new JSONArray(json);
            if (data.length() > LIMIT) return Collections.emptyList();
            for (int i = 0; i < data.length(); i++) {
                Show show = Show.fromJson(data.getJSONObject(i));
                if (show.id().equals(selected.id())) attached = true;
                else if (enabled.contains(show.source) && !sources.pageUrl(show).isEmpty()) candidates.add(show);
            }
        } catch (JSONException invalid) { return Collections.emptyList(); }
        if (!attached) return Collections.emptyList();
        List<Show> none = Collections.emptyList();
        ShowGroups current = ShowGroups.of(candidates, none, none, selected);
        List<Show> alternatives = new ArrayList<>(current.variants(selected));
        alternatives.remove(selected);
        return alternatives;
    }
}
