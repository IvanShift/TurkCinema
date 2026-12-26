package app.turkcinema.sources;

import org.jsoup.nodes.Document;

import okhttp3.HttpUrl;

final class TurSerial extends DleSite {
    TurSerial() { super("turserial.ru", "TurSerial"); }

    @Override String paginationRoot() { return "tureckie-serialy-online/"; }
    @Override String links() { return ".short-item a.short-title[href]"; }
    @Override boolean accepts(String path) { return path.startsWith("/serials/") && super.accepts(path); }

    @Override void searchPage(HttpUrl.Builder url, int page) {
        url.addQueryParameter("from_page", Integer.toString(page));
    }

    @Override String description(Document doc) {
        String summary = text(doc, ".ftext p").replaceFirst("(?iu)^Анонс\\s*:\\s*", "");
        return first(summary, super.description(doc));
    }
}
