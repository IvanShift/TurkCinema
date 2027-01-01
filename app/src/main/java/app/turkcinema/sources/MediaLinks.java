package app.turkcinema.sources;

import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Stream;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.io.IOException;
import java.net.URI;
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
    static final Pattern PREVIEW = Pattern.compile("(?iu)фраг|анонс|трейлер|trailers?|тизер|teaser|preview");
    private static final Pattern AD = Pattern.compile("(?iu)(?:^|[^\\p{L}0-9])(?:ads?|adv|adfox|adserver|"
            + "advert(?:ising|isements?)?|vast|vpaid|(?:pre|mid|post)[-_]?roll|promo|реклама)\\d*(?![\\p{L}0-9])");
    private static final Pattern CREDENTIALS = Pattern.compile("(?i)[?&;](?:password|passwd|auth|authorization|"
            + "(?:auth_|access_)?token|cookie|session(?:_?id)?|api_?key)=");
    private static final String EPISODE_LIST = "#simple-episodes-list, .episodes-list, .episode-list, "
            + ".b-simple_episodes__list, .serial-episodes, .episodes, .episode-links-list";
    private static final String VIDEO = "video[src], video[data-src], video source[src], video source[data-src], "
            + "iframe[src], iframe[data-src]";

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

        // Only the episode selector is needed here. Resolve expiring playback URLs on selection.
        List<Stream> streams = published(doc);
        if (streams.isEmpty()) return Collections.emptyList();
        if (pages != null) {
            for (Stream stream : streams) {
                if (!stream.web || !HttpUrl.get(stream.url).host().equals(Kodik.HOST)) continue;
                try {
                    List<Episode> episodes = Kodik.read(pages.player(Kodik.HOST, stream.url), stream);
                    if (!episodes.isEmpty()) return episodes;
                } catch (IOException unavailable) {
                    // A player may only be accessible when it opens in the real WebView.
                }
            }
        }
        return Collections.singletonList(Episode.standalone(doc.location(), streams));
    }

    static List<Stream> streams(Document doc, Pages pages) {
        return withNative(published(doc), pages);
    }

    /** All provider layouts use the same player allowlist, including JS-loaded iframes. */
    private static HttpUrl player(String address) {
        HttpUrl url = address == null ? null : Pages.https(address);
        if (url == null || (!url.host().equals(Kodik.HOST) && !url.host().equals(Militorys.HOST)
                && !ArmDb.supports(url) && !VkVideo.supports(url))) return null;
        return url;
    }

    static Stream frame(String origin, String address) {
        HttpUrl url = player(address);
        return url == null ? null : new Stream(url.toString(), origin, true, url.host());
    }

    static Stream visibleMedia(Stream frame, String currentSrc) {
        if (frame == null || !frame.web || currentSrc == null || currentSrc.length() > 8192
                || !currentSrc.startsWith("https://")) return null;
        HttpUrl owner = player(frame.url);
        if (owner == null) return null;
        if (owner.host().equals(Kodik.HOST) && !owner.encodedPath().matches("/(?:serial|video)/[0-9]+/.+"))
            return null;
        if (owner.host().equals(Militorys.HOST) && !owner.encodedPath().matches("/tag/[0-9]+/?")) return null;
        HttpUrl media = Pages.https(currentSrc);
        return providerFile(owner.host(), media) && episodeAddress(currentSrc, true) && episodeAddress(frame.url, true)
                ? new Stream(media.toString(), owner.toString(), false, "") : null;
    }

    private static boolean episodeAddress(String address, boolean fromVideo) {
        try {
            URI url = URI.create(address);
            String decoded = url.getSchemeSpecificPart();
            if (fromVideo && (url.getHost() == null || url.getRawUserInfo() != null || url.getRawFragment() != null
                    || CREDENTIALS.matcher(decoded).find())) return false;
            return !PREVIEW.matcher(decoded).find() && !AD.matcher(decoded).find();
        } catch (IllegalArgumentException malformed) {
            return false;
        }
    }

    static boolean allowedMedia(String site, HttpUrl url) {
        return providerFile(site, url) && episodeAddress(url.toString(), false);
    }

    private static List<Stream> published(Document doc) {
        Map<String, Stream> result = new LinkedHashMap<>();
        String origin = doc.location();
        String site = HttpUrl.get(origin).host().replaceFirst("^www\\.", "");
        for (Element el : doc.select(VIDEO)) {
            boolean web = el.tagName().equals("iframe");
            for (String attribute : new String[]{"data-src", "src"}) {
                HttpUrl url = Pages.https(el.absUrl(attribute));
                if (url == null || PREVIEW.matcher(url + el.attr("title")).find()) continue;
                String link = url.toString();
                Stream stream = web ? frame(origin, link) : allowedMedia(site, url)
                        ? new Stream(link, origin, false, el.attr("label")) : null;
                if (stream == null) continue;
                result.putIfAbsent(link, stream);
                break;
            }
        }
        if (result.isEmpty()) PlayerJs.read(doc, site, result);
        return new ArrayList<>(result.values());
    }

    private static boolean providerFile(String site, HttpUrl url) {
        return url != null && (url.host().equals(site) || url.host().endsWith("." + site))
                && url.encodedPath().toLowerCase(Locale.ROOT).matches(".*\\.(?:m3u8|mp4|mpd|webm)");
    }

    /** Probe at most one player for this selection, retaining every distinct web alternative. */
    static List<Stream> withNative(List<Stream> options, Pages pages) {
        if (pages == null || options.isEmpty()) return options;
        for (Stream stream : options) if (!stream.web) return options;
        Map<String, Stream> result = new LinkedHashMap<>();
        for (Stream stream : options) {
            HttpUrl url = Pages.https(stream.url);
            if (url == null || !(ArmDb.supports(url) || url.host().equals(Militorys.HOST))) continue;
            try {
                Document doc = pages.player(url.host(), stream.url);
                if (ArmDb.supports(url)) ArmDb.read(doc, url, result);
                else {
                    Stream hls = Militorys.read(doc, url);
                    if (hls != null) result.put(hls.url, hls);
                }
                if (result.isEmpty()) PlayerJs.read(doc, url.host(), result);
            } catch (IOException unavailable) {
                // The original iframe may still work when its HTML is not available here.
            }
            break;
        }
        for (Stream option : options) result.putIfAbsent(option.url, option);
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
