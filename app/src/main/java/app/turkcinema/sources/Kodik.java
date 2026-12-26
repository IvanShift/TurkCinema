package app.turkcinema.sources;

import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Stream;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;

/** Keep Kodik in the embedded player and select an episode via its public query parameters. */
final class Kodik {
    static final String HOST = "kodikplayer.com";
    private static final Pattern SEASON = Pattern.compile("\\bseason-(\\d{1,3})\\b");

    private Kodik() {}

    static List<Episode> read(Document doc, Stream frame) {
        Map<Long, Episode> episodes = new TreeMap<>();
        HttpUrl base = HttpUrl.get(frame.url);
        for (Element group : doc.select(".series-options > div")) {
            Matcher m = SEASON.matcher(group.className());
            if (!m.find()) continue;
            int season = MediaLinks.positive(m.group(1));
            if (season <= 0) continue;
            for (Element option : group.select("option[value]")) {
                int number = MediaLinks.positive(option.val());
                if (number <= 0 || option.hasAttr("disabled")) continue;
                String link = base.newBuilder().setQueryParameter("season", Integer.toString(season))
                        .setQueryParameter("episode", Integer.toString(number)).build().toString();
                Stream stream = new Stream(link, frame.referer, true, "Kodik");
                Episode episode = new Episode(season, number, "", frame.referer, Collections.singletonList(stream));
                episodes.putIfAbsent(MediaLinks.key(season, number), episode);
            }
        }
        return new ArrayList<>(episodes.values());
    }
}
