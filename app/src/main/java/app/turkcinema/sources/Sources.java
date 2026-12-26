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

import okhttp3.OkHttpClient;

/** Blocking entry points. The parse* variants accept already-rendered HTML and perform no I/O. */
public final class Sources {
    private static final Map<String, SourceAdapter> ADAPTERS = new LinkedHashMap<>();
    private static final Map<String, String> NAMES;

    static {
        register(new TurokTv());
        register(new RuTurkSerial());
        register(new TurSerial());
        register(new TurkishTv());
        register(new HdTurkSerial());
        Map<String, String> names = new LinkedHashMap<>();
        for (SourceAdapter site : ADAPTERS.values()) names.put(site.domain(), site.name());
        NAMES = Collections.unmodifiableMap(names);
    }

    private static void register(SourceAdapter site) {
        if (ADAPTERS.put(site.domain(), site) != null) throw new IllegalStateException(site.domain());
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
        return NAMES;
    }

    public static boolean paged(String source) {
        SourceAdapter site = ADAPTERS.get(source);
        return site != null && site.paged();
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

    public static String catalogUrl(String source, int page) throws IOException {
        return adapter(source).catalogUrl(Math.max(1, page));
    }

    public static String searchUrl(String source, String query, int page) throws IOException {
        return query.trim().isEmpty() ? catalogUrl(source, page)
                : adapter(source).searchUrl(query.trim(), Math.max(1, page));
    }

    public List<Show> catalog(String source, int page) throws IOException {
        List<Show> items = adapter(source).loadCatalog(pages, Math.max(1, page));
        if (items.isEmpty() && page <= 1) throw new IOException("No catalog cards");
        return items;
    }

    public List<Show> search(String source, String query, int page) throws IOException {
        if (query.trim().isEmpty()) return catalog(source, page);
        List<Show> results = adapter(source).search(pages, query.trim(), Math.max(1, page));
        // Several search forms match actor biographies and plot descriptions as well as titles.
        return Catalog.match(results, query);
    }

    public Details details(Show show) throws IOException {
        return adapter(show.source).details(show, pages.get(show.source, show.url), pages);
    }

    public List<Stream> resolve(Episode episode) throws IOException {
        if (!episode.streams.isEmpty()) return episode.streams;
        String host = Pages.host(episode.url);
        return adapter(host).resolve(pages, episode);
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
