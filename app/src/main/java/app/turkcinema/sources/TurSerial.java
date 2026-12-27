package app.turkcinema.sources;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import okhttp3.HttpUrl;

final class TurSerial extends DleSite {
    TurSerial(SiteAddress address) { super(address, "TurSerial"); }

    @Override String paginationRoot() { return "tureckie-serialy-online/"; }
    @Override String links(Document doc) { return ".short-item a.short-title[href]"; }
    @Override boolean accepts(Element link, String path) {
        return path.startsWith("/serials/") && super.accepts(link, path);
    }

    @Override void searchPage(HttpUrl.Builder url, int page) {
        url.addQueryParameter("from_page", Integer.toString(page));
    }

    @Override String description(Document doc) {
        String summary = text(doc, ".ftext p").replaceFirst("(?iu)^Анонс\\s*:\\s*", "");
        return first(summary, super.description(doc));
    }
}
