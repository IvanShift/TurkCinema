package app.turkcinema.sources;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import app.turkcinema.Models.Stream;

import org.jsoup.nodes.Document;

import java.io.IOException;
import java.util.List;

/**
 * Implement this interface for another markup family, or extend DleSite for a DataLife Engine
 * template. Register a single instance in Sources. Instances are shared between worker threads.
 * A null pages argument means that the caller supplied HTML and no extra requests are allowed.
 */
interface SourceAdapter {
    SiteAddress address();
    default String domain() { return address().host; }
    String name();
    default boolean paged() { return true; }
    default boolean widePosters() { return false; }
    default boolean categoryYear() { return false; }
    String catalogUrl(int page);
    String searchUrl(String query, int page);
    List<Show> catalog(Document doc) throws IOException;
    Details details(Show show, Document doc, Pages pages) throws IOException;
    List<Stream> streams(Document doc, Pages pages) throws IOException;

    default List<Show> loadCatalog(Pages pages, int page) throws IOException {
        return catalog(pages.get(domain(), catalogUrl(page)));
    }

    default List<Show> search(Pages pages, String query, int page) throws IOException {
        return catalog(pages.get(domain(), searchUrl(query, page)));
    }

    default List<Stream> resolve(Pages pages, Episode episode) throws IOException {
        return streams(pages.get(domain(), episode.url), pages);
    }

    default String embedSelector(Stream stream) { return ""; }
    default Stream embedded(String pageUrl, String frameUrl) { return null; }
}
