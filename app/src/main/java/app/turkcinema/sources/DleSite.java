package app.turkcinema.sources;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import app.turkcinema.Models.Stream;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;

/** Shared DataLife Engine navigation, markup conventions and player handling. */
class DleSite implements SourceAdapter {
    private static final Pattern YEAR = Pattern.compile("\\b(?:19|20)\\d\\d\\b");
    private static final Pattern SUFFIX = Pattern.compile(
            "(?iu)\\s*(?:\\[\\d+\\s*[-–—]\\s*\\d+\\s*сер[^]]*]|\\d+ сезон \\d+ серия(?: на русском)?)\\s*$");

    private final SiteAddress address;
    private final String name;

    DleSite(SiteAddress address, String name) {
        this.address = address;
        this.name = name;
    }

    @Override public SiteAddress address() { return address; }
    @Override public String name() { return name; }

    @Override public String catalogUrl(int page) {
        return "https://" + domain() + "/" + (page == 1 ? "" : paginationRoot() + "page/" + page + "/");
    }

    String paginationRoot() { return ""; }

    @Override public String searchUrl(String query, int page) {
        if (localSearch()) return catalogUrl(page);
        HttpUrl.Builder url = new HttpUrl.Builder().scheme("https").host(domain())
                .addPathSegment("index.php").addQueryParameter("do", "search")
                .addQueryParameter("subaction", "search").addQueryParameter("story", query);
        if (page > 1) searchPage(url, page);
        return url.build().toString();
    }

    boolean localSearch() { return false; }

    @Override public List<Show> search(Pages pages, String query, int page) throws IOException {
        return localSearch() ? loadCatalog(pages, page) : SourceAdapter.super.search(pages, query, page);
    }

    void searchPage(HttpUrl.Builder url, int page) {
        url.addQueryParameter("search_start", Integer.toString(page));
    }

    String links(Document doc) {
        return "h3 a[href*=.html], h2 a[href*=.html], .short-title[href], a.th-in, a.poster__link";
    }

    boolean accepts(Element link, String path) {
        return path.matches(".*/\\d+-.+\\.html") && !path.endsWith("-episode.html");
    }

    @Override public List<Show> catalog(Document doc) {
        Map<String, Show> result = new LinkedHashMap<>();
        for (Element link : doc.select(links(doc))) {
            String target = link.absUrl("href");
            if (!Pages.onSite(domain(), target)) continue;
            HttpUrl url = HttpUrl.get(target).newBuilder().fragment(null).build();
            if (!accepts(link, url.encodedPath())) continue;
            Element card = link.closest(".short-item, .poster, .th-item, a.th-in, article, .shortstory, .carousel_news");
            if (card == null) card = link.parent() != null ? link.parent().parent() : null;
            if (card == null) card = link;
            String title = SUFFIX.matcher(first(text(link, ".th-title, .poster__title"),
                    link.text(), link.attr("title"), attr(card, "img", "alt"))).replaceFirst("").trim();
            if (title.isEmpty()) continue;
            String href = address.storePage(url);
            result.putIfAbsent(href, new Show(address.source, href, title, poster(card),
                    text(card, ".short-story, .short-text, .short-description"), year(card), genres(card),
                    originalTitle(card), cast(card)));
        }
        return new ArrayList<>(result.values());
    }

    private String poster(Element card) {
        Element image = card.selectFirst("img");
        if (image == null) return "";
        for (String key : new String[]{"data-src", "data-original", "data-lazy-src", "src"}) {
            String url = address.storePoster(Pages.https(image.absUrl(key)));
            if (!url.isEmpty()) return url;
        }
        return "";
    }

    @Override public Details details(Show show, Document doc, Pages pages) {
        String plot = first(description(doc), attr(doc, "meta[property=og:description]", "content"),
                show.description, attr(doc, "meta[name=description]", "content"));
        Show full = new Show(show.source, address.storeDetails(doc.location(), show.url), show.title, show.poster, plot,
                first(year(doc), show.year), first(genres(doc), show.genres),
                first(originalTitle(doc), show.originalTitle), first(cast(doc), show.cast));
        return new Details(full, episodes(doc, pages));
    }

    List<Episode> episodes(Document doc, Pages pages) {
        return MediaLinks.episodes(doc, pages);
    }

    String description(Document doc) {
        Element e = doc.selectFirst("#serial-description, .fdesc.full-text, .ftext.full-text, "
                + ".full-story, .fullstory-text, div[itemprop=description], .rtywwrrr section, .ws-lastbot");
        if (e == null) return "";
        e = e.clone();
        e.select("h1, h2, .fsubtitle, #toggle-description").remove();
        return e.text();
    }

    @Override public List<Stream> streams(Document doc, Pages pages) {
        return MediaLinks.streams(doc, pages);
    }

    String year(Element card) {
        String field = first(field(card, "Год"), attr(card, "meta[itemprop=datePublished]", "content"));
        if (field.isEmpty() && !(card instanceof Document)) field = card.text();
        Matcher m = YEAR.matcher(field);
        return m.find() ? m.group() : "";
    }

    String genres(Element card) {
        return first(field(card, "Жанр"), text(card, ".th-cat, [itemprop=genre]"));
    }

    // Search only labelled metadata supplied with the current card or detail page.
    private static String originalTitle(Element card) {
        String name = first(field(card, "Оригинал"), text(card, "[itemprop=alternateName]"),
                attr(card, "meta[itemprop=alternateName]", "content"));
        return name.length() > 160 ? "" : name;
    }

    private static String cast(Element card) {
        String names = first(field(card, "В ролях", "Актёры", "Актеры"),
                card.select("[itemprop=actor] [itemprop=name]").text());
        return names.length() > 640 ? "" : names;
    }

    private static String field(Element card, String... keys) {
        for (Element e : card.select(".short-list li, .short-info, .pmovie__list li, .card__meta li")) {
            String line = e.text();
            int end = line.indexOf(':');
            if (end > 0)
                for (String key : keys) if (line.startsWith(key)) return line.substring(end + 1).trim();
        }
        return "";
    }

    static String first(String... values) {
        for (String value : values) if (!value.isEmpty()) return value;
        return "";
    }

    static String text(Element card, String css) {
        Element el = card.selectFirst(css);
        return el == null ? "" : el.text();
    }

    private static String attr(Element card, String css, String key) {
        Element el = card.selectFirst(css);
        return el == null ? "" : el.attr(key);
    }
}
