package app.turkcinema.sources;

import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Stream;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;

/** Parse published video sources and player options. Scripts in the document are never run. */
final class MediaLinks {
    private MediaLinks() {}

    private static final Pattern EPISODE = Pattern.compile("(?iu)(\\d{1,5})\\s*(?:сер(?:ия|ии|ию)|-episode)");
    private static final Pattern SEASON = Pattern.compile("(?iu)(\\d{1,3})\\s*(?:сезон|-season)");
    static final Pattern PREVIEW = Pattern.compile("(?iu)фраг|анонс|трейлер|trailers?|тизер");
    private static final String EPISODE_LIST = "#simple-episodes-list, .episodes-list, .episode-list, "
            + ".b-simple_episodes__list, .serial-episodes, .episodes";
    private static final String VIDEO = "video[src], video source[src], .video-box iframe, "
            + ".fplayer iframe, .pmovie__player iframe, #player iframe, .player iframe, "
            + "iframe[src*=kodikplayer.com], iframe[src*=militorys.net]";

    static List<Episode> episodes(Document doc, Pages pages) {
        Map<Long, Episode> result = new TreeMap<>();
        String host = HttpUrl.get(doc.location()).host().replaceFirst("^www\\.", "");
        List<Element> lists = doc.select(EPISODE_LIST);
        for (Element list : lists) {
            for (Element a : list.select("a[href]")) {
                String link = a.absUrl("href");
                if (!Pages.onSite(host, link) || PREVIEW.matcher(a.text() + link).find()) continue;
                String title = a.text() + " " + link;
                int number = match(EPISODE, title, positive(a.attr("data-episode")));
                if (number == 0) continue;
                int season = match(SEASON, title, Math.max(1, positive(list.attr("data-season"))));
                Episode episode = new Episode(season, number, "", link, Collections.emptyList());
                result.putIfAbsent(key(season, number), episode);
            }
        }
        if (!lists.isEmpty()) return new ArrayList<>(result.values());

        List<Stream> streams = streams(doc, null);
        if (streams.isEmpty()) return Collections.emptyList();
        if (pages != null) {
            for (Stream stream : streams) {
                if (!stream.web || !HttpUrl.get(stream.url).host().equals(Kodik.HOST)) continue;
                try {
                    List<Episode> episodes = Kodik.read(pages.get(Kodik.HOST, stream.url), stream);
                    if (!episodes.isEmpty()) return episodes;
                } catch (IOException unavailable) {
                    // A player may only be accessible when it opens in the real WebView.
                }
            }
        }
        return Collections.singletonList(new Episode(1, 1, "", doc.location(), streams));
    }

    static List<Stream> streams(Document doc, Pages pages) {
        Map<String, Stream> result = new LinkedHashMap<>();
        String origin = doc.location();
        for (Element el : doc.select(VIDEO)) {
            String link = DleSite.first(el.absUrl("data-src"), el.absUrl("src"));
            HttpUrl url = Pages.https(link);
            if (url == null || PREVIEW.matcher(link + el.attr("title")).find()) continue;
            if (el.tagName().equals("iframe")) {
                if (!url.host().equals(Kodik.HOST) && !url.host().equals(Militorys.HOST)) continue;
                if (pages != null && url.host().equals(Militorys.HOST)) {
                    try {
                        Stream hls = Militorys.read(pages.get(Militorys.HOST, link), url);
                        if (hls != null) result.put(hls.url, hls);
                    } catch (IOException unavailable) {
                        // The original embed remains a valid fallback if the native option is missing.
                    }
                }
                result.put(link, new Stream(link, origin, true, url.host()));
            } else {
                String path = url.encodedPath().toLowerCase(Locale.ROOT);
                if (!path.matches(".*\\.(?:m3u8|mp4|mpd|webm)")) continue;
                String site = HttpUrl.get(origin).host().replaceFirst("^www\\.", "");
                if (!url.host().equals(site) && !url.host().endsWith("." + site)) continue;
                result.put(link, new Stream(link, origin, false, el.attr("label")));
            }
        }
        return new ArrayList<>(result.values());
    }

    static int positive(String value) {
        return value.matches("[0-9]{1,5}") ? Integer.parseInt(value) : 0;
    }

    private static int match(Pattern pattern, String title, int fallback) {
        Matcher m = pattern.matcher(title);
        return m.find() ? positive(m.group(1)) : fallback;
    }

    static long key(int season, int episode) {
        return season * 100000L + episode;
    }
}
