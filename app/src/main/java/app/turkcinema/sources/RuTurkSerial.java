package app.turkcinema.sources;

import app.turkcinema.Catalog;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import app.turkcinema.Models.Stream;

import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

final class RuTurkSerial extends DleSite {
    private static final String PLAYER = "RalodePlayer.init(";
    private static final Pattern SERIES = Pattern.compile("(?iu)\\[\\s*\\d+(?:\\s*[-–—]\\s*\\d+)?\\s+сер");

    RuTurkSerial() { super("ruturkserial.net", "RuTurkSerial"); }

    @Override String links() {
        // The same layout is reused for actors and news, but only shows have episode ranges.
        return "article h3 a[href*=.html]";
    }

    @Override public List<Show> catalog(Document doc) {
        for (Element link : doc.select(links())) {
            if (!SERIES.matcher(link.text()).find()) link.removeAttr("href");
        }
        return super.catalog(doc);
    }

    // The site's search form sometimes returns a page of unrelated news. Match the actual titles.
    @Override public String searchUrl(String query, int page) { return catalogUrl(page); }

    @Override public List<Show> search(Pages pages, String query, int page) throws IOException {
        return Catalog.match(loadCatalog(pages, page), query);
    }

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
                        Stream player = ArmDb.frame(doc.location(), code.substring(5));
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
