package app.turkcinema.sources;

import app.turkcinema.Catalog;
import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import app.turkcinema.Models.Stream;

import org.jsoup.nodes.Document;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import okhttp3.OkHttpClient;

/** Blocking entry points. The parse* variants accept already-rendered HTML and perform no I/O. */
public final class Sources {
    private static final Map<String, SourceAdapter> ADAPTERS = new LinkedHashMap<>();
    private static final Map<String, String> ACTIVE = new LinkedHashMap<>();
    private static final Map<String, String> SITES = Collections.unmodifiableMap(ACTIVE);

    static {
        register(new TurokTv(), true);
        register(new RuTurkSerial(), true);
        register(new TurSerial(), true);
        register(new TurkishTv(), true);
        register(new HdTurkSerial(), false); // Trailer-only catalog. Keep saved show links usable.
    }

    private static void register(SourceAdapter site, boolean active) {
        if (ADAPTERS.put(site.domain(), site) != null) throw new IllegalStateException(site.domain());
        if (active) ACTIVE.put(site.domain(), site.name());
    }

    private static SourceAdapter adapter(String domain) throws IOException {
        SourceAdapter site = ADAPTERS.get(domain);
        if (site == null) throw new IOException("Unknown source");
        return site;
    }

    private final Pages pages;

    public Sources(OkHttpClient http) {
        pages = new Pages(http);
    }

    public static Map<String, String> sites() {
        return SITES;
    }

    public static boolean accessDenied(Throwable error) {
        return error instanceof Pages.AccessDenied;
    }

    /** Preferences contain stable domains. The registry controls order and availability. */
    public static Map<String, String> selected(Set<String> domains) {
        if (domains.isEmpty()) return SITES;
        Map<String, String> result = new LinkedHashMap<>(SITES);
        result.keySet().retainAll(domains);
        return result.isEmpty() ? SITES : Collections.unmodifiableMap(result);
    }

    /** Library entries can outlive a source's availability in the catalog. */
    public static String name(String source) {
        SourceAdapter site = ADAPTERS.get(source);
        return site == null ? source : site.name();
    }

    public static boolean paged(String source) {
        return ACTIVE.containsKey(source) && ADAPTERS.get(source).paged();
    }

    public static String embedSelector(Stream stream) {
        if (!stream.web) return "";
        try {
            return adapter(Pages.host(stream.url)).embedSelector(stream);
        } catch (IOException unsupported) {
            return "";
        }
    }

    public static Stream embedded(String pageUrl, String frameUrl) {
        try {
            return adapter(Pages.host(pageUrl)).embedded(pageUrl, frameUrl);
        } catch (IOException unsupported) {
            return null;
        }
    }

    /** Validate an ordinary video.currentSrc from an approved player without making any requests. */
    public static Stream visibleMedia(Stream frame, String currentSrc) {
        return MediaLinks.visibleMedia(frame, currentSrc);
    }

    public static String catalogUrl(String source, int page) throws IOException {
        return adapter(source).catalogUrl(Math.max(1, page));
    }

    public static String searchUrl(String source, String query, int page) throws IOException {
        return query.trim().isEmpty() ? catalogUrl(source, page)
                : adapter(source).searchUrl(query.trim(), Math.max(1, page));
    }

    public List<Show> catalog(String source, int page) throws IOException {
        SourceAdapter site = adapter(source);
        if (!ACTIVE.containsKey(source)) return Collections.emptyList();
        List<Show> items = site.loadCatalog(pages, Math.max(1, page));
        if (items.isEmpty() && page <= 1) throw new IOException("No catalog cards");
        return items;
    }

    public List<Show> search(String source, String query, int page) throws IOException {
        if (query.trim().isEmpty()) return catalog(source, page);
        SourceAdapter site = adapter(source);
        if (!ACTIVE.containsKey(source)) return Collections.emptyList();
        List<Show> results = site.search(pages, query.trim(), Math.max(1, page));
        // Several search forms match actor biographies and plot descriptions as well as titles.
        return Catalog.match(results, query);
    }

    public Details details(Show show) throws IOException {
        return adapter(show.source).details(show, pages.get(show.source, show.url), pages);
    }

    public List<Stream> resolve(Episode episode) throws IOException {
        return resolve(episode, false);
    }

    public List<Stream> resolve(Episode episode, boolean refresh) throws IOException {
        // A standalone video is embedded directly in its details page. Only refresh that page on
        // explicit retry. A series-wide player list must retain the exact episode selected by the user.
        if (refresh && episode.season == 1 && episode.number == 1) {
            for (Stream stream : episode.streams) {
                if (stream.web || !episode.url.equals(stream.referer)) continue;
                String host = Pages.host(episode.url);
                return adapter(host).streams(pages.player(host, episode.url), pages);
            }
        }
        if (!episode.streams.isEmpty()) return MediaLinks.withNative(episode.streams, pages);
        String host = Pages.host(episode.url);
        return adapter(host).resolve(pages, episode);
    }

    /** Called on a worker thread after a permitted dynamic iframe has appeared. */
    public List<Stream> resolveEmbed(Stream frame) {
        return MediaLinks.withNative(Collections.singletonList(frame), pages);
    }

    public List<Show> parseCatalog(String source, String finalUrl, String html) throws IOException {
        return adapter(source).catalog(Pages.parse(source, finalUrl, html));
    }

    public Details parseDetails(Show show, String finalUrl, String html) throws IOException {
        return adapter(show.source).details(show, Pages.parse(show.source, finalUrl, html), null);
    }

    public List<Stream> parseStreams(String finalUrl, String html) throws IOException {
        String host = Pages.host(finalUrl);
        Document doc = Pages.parse(host, finalUrl, html);
        return adapter(host).streams(doc, null);
    }
}
