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
import java.util.function.Function;

import okhttp3.OkHttpClient;

/** Blocking entry points. The parse* variants accept already-rendered HTML and perform no I/O. */
public final class Sources {
    private static final String TURKISH_TV = "turkishtv.cc";
    private static final Map<String, SourceAdapter> DEFAULTS;
    private static final Map<String, Function<SiteAddress, SourceAdapter>> FACTORIES;
    private static final Map<String, String> SITES;

    static {
        Registry registry = new Registry();
        registry.register("turoktv.com", TurokTv::new, true);
        registry.register("ruturkserial.net", RuTurkSerial::new, true);
        registry.register("turserial.ru", TurSerial::new, true);
        registry.register(TURKISH_TV, TurkishTv::new, true);
        registry.register("hd.turkserial.pro", HdTurkSerial::new, false); // Keep old saved links usable.
        DEFAULTS = Collections.unmodifiableMap(registry.defaults);
        FACTORIES = Collections.unmodifiableMap(registry.factories);
        SITES = Collections.unmodifiableMap(registry.sites);
    }

    private static final class Registry {
        final Map<String, SourceAdapter> defaults = new LinkedHashMap<>();
        final Map<String, Function<SiteAddress, SourceAdapter>> factories = new LinkedHashMap<>();
        final Map<String, String> sites = new LinkedHashMap<>();

        void register(String source, Function<SiteAddress, SourceAdapter> factory, boolean active) {
            SourceAdapter site = factory.apply(new SiteAddress(source, source));
            if (defaults.put(source, site) != null) throw new IllegalStateException(source);
            if (active) {
                factories.put(source, factory);
                sites.put(source, site.name());
            }
        }
    }

    private SourceAdapter adapter(String source) throws IOException {
        SourceAdapter site = adapters.get(source);
        if (site == null) throw new IOException("Unknown source");
        return site;
    }

    private SourceAdapter owner(String url) throws IOException {
        String host = Pages.host(url);
        for (SourceAdapter site : adapters.values()) if (site.domain().equals(host)) return site;
        throw new IOException("Outside source");
    }

    private final Pages pages;
    private final Map<String, SourceAdapter> adapters;

    public Sources(OkHttpClient http) {
        this(http, Collections.emptyMap());
    }

    public Sources(OkHttpClient http, Map<String, String> overrides) {
        pages = new Pages(http);
        Map<String, SourceAdapter> configured = new LinkedHashMap<>(DEFAULTS);
        for (String source : SITES.keySet()) {
            String host = normalizeAddress(overrides.get(source));
            if (host != null && !source.equals(host) && available(configured, source, host))
                configured.put(source, FACTORIES.get(source).apply(new SiteAddress(source, host)));
        }
        adapters = Collections.unmodifiableMap(configured);
    }

    public static String normalizeAddress(String input) { return SiteAddress.normalize(input); }

    /** A host has a single parser even if another provider is disabled or moved. */
    public boolean acceptsAddress(String source, String input) {
        String host = normalizeAddress(input);
        return host != null && SITES.containsKey(source) && available(adapters, source, host);
    }

    private static boolean available(Map<String, SourceAdapter> configured, String source, String host) {
        if (DEFAULTS.containsKey(host)) return host.equals(source);
        for (SourceAdapter site : configured.values())
            if (!source.equals(site.address().source) && host.equals(site.domain())) return false;
        return true;
    }

    public String address(String source) {
        SourceAdapter site = adapters.get(source);
        return site == null ? "" : site.domain();
    }

    public String pageUrl(Show show) {
        SourceAdapter site = adapters.get(show.source);
        return site == null ? "" : site.address().page(show.url);
    }

    public String posterUrl(Show show) {
        SourceAdapter site = adapters.get(show.source);
        return site == null || show.poster == null ? "" : site.address().poster(show.poster);
    }

    public boolean widePosters(String source) {
        SourceAdapter site = adapters.get(source);
        return site != null && site.widePosters();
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
        SourceAdapter site = DEFAULTS.get(source);
        return site == null ? source : site.name();
    }

    public static boolean paged(String source) {
        return SITES.containsKey(source) && DEFAULTS.get(source).paged();
    }

    public static boolean categoryYear(String source) {
        SourceAdapter adapter = DEFAULTS.get(source);
        return adapter != null && adapter.categoryYear();
    }

    public KodikEmbed kodikEmbed(Stream stream) {
        return KodikEmbed.forStream(stream, address(TURKISH_TV));
    }

    public String embedSelector(Stream stream) {
        if (!stream.web) return "";
        try {
            return owner(stream.url).embedSelector(stream);
        } catch (IOException unsupported) {
            return "";
        }
    }

    public Stream embedded(String pageUrl, String frameUrl) {
        try {
            return owner(pageUrl).embedded(pageUrl, frameUrl);
        } catch (IOException unsupported) {
            return null;
        }
    }

    /** Validate an ordinary video.currentSrc from an approved player without making any requests. */
    public static Stream visibleMedia(Stream frame, String currentSrc) {
        return MediaLinks.visibleMedia(frame, currentSrc);
    }

    public String catalogUrl(String source, int page) throws IOException {
        return adapter(source).catalogUrl(Math.max(1, page));
    }

    public String searchUrl(String source, String query, int page) throws IOException {
        return query.trim().isEmpty() ? catalogUrl(source, page)
                : adapter(source).searchUrl(query.trim(), Math.max(1, page));
    }

    public List<Show> catalog(String source, int page) throws IOException {
        SourceAdapter site = adapter(source);
        if (!SITES.containsKey(source)) return Collections.emptyList();
        List<Show> items = site.loadCatalog(pages, Math.max(1, page));
        if (items.isEmpty() && page <= 1) throw new IOException("No catalog cards");
        return items;
    }

    public List<Show> search(String source, String query, int page) throws IOException {
        if (query.trim().isEmpty()) return catalog(source, page);
        SourceAdapter site = adapter(source);
        if (!SITES.containsKey(source)) return Collections.emptyList();
        List<Show> results = site.search(pages, query.trim(), Math.max(1, page));
        // Several search forms match actor biographies and plot descriptions as well as titles.
        return Catalog.match(results, query);
    }

    public Details details(Show show) throws IOException {
        SourceAdapter site = adapter(show.source);
        return site.details(show, pages.get(site.domain(), pageUrl(show)), pages);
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
                SourceAdapter site = owner(episode.url);
                return site.streams(pages.player(site.domain(), episode.url), pages);
            }
        }
        if (!episode.streams.isEmpty()) return MediaLinks.withNative(episode.streams, pages);
        return owner(episode.url).resolve(pages, episode);
    }

    /** Called on a worker thread after a permitted dynamic iframe has appeared. */
    public List<Stream> resolveEmbed(Stream frame) {
        return MediaLinks.withNative(Collections.singletonList(frame), pages);
    }

    public List<Show> parseCatalog(String source, String finalUrl, String html) throws IOException {
        SourceAdapter site = adapter(source);
        return site.catalog(Pages.parse(site.domain(), finalUrl, html));
    }

    public Details parseDetails(Show show, String finalUrl, String html) throws IOException {
        SourceAdapter site = adapter(show.source);
        return site.details(show, Pages.parse(site.domain(), finalUrl, html), null);
    }

    public List<Stream> parseStreams(String finalUrl, String html) throws IOException {
        SourceAdapter site = owner(finalUrl);
        Document doc = Pages.parse(site.domain(), finalUrl, html);
        return site.streams(doc, null);
    }
}
