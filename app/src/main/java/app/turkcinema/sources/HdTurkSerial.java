package app.turkcinema.sources;

import org.jsoup.nodes.Document;

import okhttp3.HttpUrl;

final class HdTurkSerial extends DleSite {
    HdTurkSerial(SiteAddress address) { super(address, "HD TurkSerial"); }

    @Override String links(Document doc) { return "a.th-in[href]"; }

    @Override void searchPage(HttpUrl.Builder url, int page) {
        super.searchPage(url, page);
        url.addQueryParameter("result_from", Long.toString(12L * (page - 1) + 1));
    }
}
