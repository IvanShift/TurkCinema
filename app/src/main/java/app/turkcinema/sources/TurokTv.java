package app.turkcinema.sources;

import app.turkcinema.Catalog;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import app.turkcinema.Models.Stream;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;

final class TurokTv extends DleSite {
    private static final String SELECTOR = ".playlists-ajax iframe[src]";
    private static final Pattern NUMBER = Pattern.compile("(?iu)\\b(\\d{1,5})\\s+сер");
    private static final Pattern LINK = Pattern.compile("-(?:seri[ay]+-(\\d+)|(\\d+)-seri[ay]+)\\.html$");

    TurokTv() { super("turoktv.com", "TurokTV"); }

    @Override String links() { return "article.navodchik > a[href], .carousel_mainnews .carousel_news a.thumbnail[href]"; }

    @Override boolean accepts(String path) { return path.matches("/[^/]+/"); }

    @Override public List<Show> catalog(Document doc) {
        if (!doc.select(links()).isEmpty()) return super.catalog(doc);
        return new DleSite(domain(), name()).catalog(doc);
    }

    // All posters are on the front page. The site's search engine returns individual episodes.
    @Override public List<Show> loadCatalog(Pages pages, int page) throws IOException {
        return page == 1 ? super.loadCatalog(pages, page) : Collections.emptyList();
    }

    @Override public String searchUrl(String query, int page) { return catalogUrl(1); }

    @Override public List<Show> search(Pages pages, String query, int page) throws IOException {
        return Catalog.match(loadCatalog(pages, page), query);
    }

    @Override List<Episode> episodes(Document doc, Pages pages) {
        TreeMap<Integer, Episode> entries = new TreeMap<>();
        int latest = 0, earliest = Integer.MAX_VALUE, count = 0;
        for (Element article : doc.select("a[href] > article.shttoppp")) {
            String link = article.parent().absUrl("href");
            Matcher m = NUMBER.matcher(text(article, "div.nmuuyyrt"));
            if (!m.find() || !Pages.onSite(domain(), link)) continue;
            int number = MediaLinks.positive(m.group(1));
            if (number == 0 || number != numberInUrl(link)) continue;
            latest = Math.max(number, latest);
            earliest = Math.min(number, earliest);
            count++;
            if (!MediaLinks.PREVIEW.matcher(text(article, ".translate_serial")).find())
                entries.put(number, new Episode(1, number, "", link, Collections.emptyList()));
        }

        // Avoid dozens of upfront requests. Older pages get tentative entries only if the
        // observed sequence and final page agree. Always verify the exact link on selection.
        if (pages != null && count > 0 && earliest > 1 && latest - earliest + 1 == count
                && latest <= 3000 && doc.location().endsWith("/") && !doc.location().contains("/page/")) {
            int lastPage = (latest + count - 1) / count;
            String root = doc.location() + "page/";
            for (Element page : doc.select(".beerttee a[href]")) {
                if (!page.absUrl("href").equals(root + lastPage + "/")) continue;
                for (int number = 1; number < earliest; number++) {
                    int index = 1 + (latest - number) / count;
                    entries.put(number, new Episode(1, number, "?", root + index + "/", Collections.emptyList()));
                }
                break;
            }
        }
        return new ArrayList<>(entries.values());
    }

    @Override public List<Stream> resolve(Pages pages, Episode episode) throws IOException {
        String url = episode.url;
        if ("?".equals(episode.label)) {
            for (Episode candidate : episodes(pages.get(domain(), url), null)) {
                if (candidate.number == episode.number) {
                    url = candidate.url;
                    break;
                }
            }
        }
        if (numberInUrl(url) != episode.number) return Collections.emptyList();
        Document doc = pages.get(domain(), url);
        if (numberInUrl(doc.location()) != episode.number) return Collections.emptyList();
        return streams(doc, pages);
    }

    private static int numberInUrl(String link) {
        HttpUrl url = Pages.https(link);
        if (url == null) return 0;
        Matcher m = LINK.matcher(url.encodedPath());
        if (!m.find()) return 0;
        return MediaLinks.positive(m.group(1) != null ? m.group(1) : m.group(2));
    }

    @Override public List<Stream> streams(Document doc, Pages pages) {
        List<Stream> streams = super.streams(doc, pages);
        if (!streams.isEmpty()) return streams;
        // Earlier episodes use the site's original "vidoeplay" spelling and a static frame.
        for (Element frame : doc.select(SELECTOR + ", .vidoeplay iframe[src]")) {
            Stream stream = embedded(doc.location(), frame.absUrl("src"));
            if (stream != null) return Collections.singletonList(stream);
        }
        if (doc.selectFirst(".playlists-ajax") == null || numberInUrl(doc.location()) == 0)
            return Collections.emptyList();
        return Collections.singletonList(new Stream(doc.location(), "", true, name()));
    }

    @Override public String embedSelector(Stream stream) {
        return numberInUrl(stream.url) > 0 ? SELECTOR : "";
    }

    @Override public Stream embedded(String pageUrl, String frameUrl) {
        return numberInUrl(pageUrl) > 0 ? ArmDb.frame(pageUrl, frameUrl) : null;
    }
}
