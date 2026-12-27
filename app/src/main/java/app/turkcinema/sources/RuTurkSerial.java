package app.turkcinema.sources;

import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Stream;

import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

final class RuTurkSerial extends DleSite {
    private static final String PLAYER = "RalodePlayer.init(";
    private static final Pattern SERIES = Pattern.compile("(?iu)\\[\\s*\\d+(?:\\s*[-–—]\\s*\\d+)?\\s+сер");

    RuTurkSerial(SiteAddress address) { super(address, "RuTurkSerial"); }

    @Override public boolean widePosters() { return true; }

    // Catalogue rows list years of activity. The first tag need not be the premiere year.
    @Override public boolean categoryYear() { return true; }

    @Override String links(Document doc) {
        // The same layout is reused for actors and news, but only shows have episode ranges.
        return "article h3 a[href*=.html]";
    }

    @Override boolean accepts(Element link, String path) {
        return super.accepts(link, path) && SERIES.matcher(link.text()).find();
    }

    // The site's search form sometimes returns a page of unrelated news. Match the actual titles.
    @Override boolean localSearch() { return true; }

    @Override List<Episode> episodes(Document doc, Pages pages) {
        Map<Integer, List<Stream>> episodes = new TreeMap<>();
        for (Element script : doc.select("script:not([src])")) {
            String data = script.data();
            int start = data.lastIndexOf(PLAYER);
            if (start < 0) continue;
            try {
                Object firstArgument = new JSONTokener(data.substring(start + PLAYER.length())).nextValue();
                if (!(firstArgument instanceof JSONObject)) continue;
                JSONObject groups = (JSONObject) firstArgument;
                for (Iterator<String> keys = groups.keys(); keys.hasNext();) {
                    JSONObject group = groups.optJSONObject(keys.next());
                    if (group == null) continue;
                    JSONObject items = group.optJSONObject("items");
                    if (items == null) continue;
                    for (Iterator<String> names = items.keys(); names.hasNext();) {
                        JSONObject item = items.optJSONObject(names.next());
                        if (item == null || MediaLinks.PREVIEW.matcher(item.optString("sname")).find()) continue;
                        int number = MediaLinks.positive(item.optString("lssort"));
                        String code = item.optString("scode_begin");
                        if (number <= 0 || !code.startsWith("ifr::")) continue;
                        Stream player = MediaLinks.frame(doc.location(), code.substring(5));
                        if (player != null) episodes.computeIfAbsent(number, k -> new ArrayList<>()).add(player);
                    }
                }
            } catch (JSONException malformed) {
                // A missing or malformed playlist should not prevent the user from reading the synopsis.
            }
        }
        List<Episode> result = new ArrayList<>();
        for (Map.Entry<Integer, List<Stream>> entry : episodes.entrySet()) {
            result.add(new Episode(1, entry.getKey(), "", doc.location(), entry.getValue()));
        }
        return result;
    }
}
