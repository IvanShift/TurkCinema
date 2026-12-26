package app.turkcinema.sources;

import okhttp3.HttpUrl;

final class HdTurkSerial extends DleSite {
    HdTurkSerial() { super("hd.turkserial.pro", "HD TurkSerial"); }

    @Override String links() { return "a.th-in[href]"; }

    @Override void searchPage(HttpUrl.Builder url, int page) {
        super.searchPage(url, page);
        url.addQueryParameter("result_from", Long.toString(12L * (page - 1) + 1));
    }
}
