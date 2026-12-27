package app.turkcinema.sources;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

final class TurkishTv extends DleSite {
    TurkishTv(SiteAddress address) { super(address, "TurkishTV"); }

    @Override String links(Document doc) { return ".poster a.poster__link[href]"; }
    @Override boolean accepts(Element link, String path) {
        return path.startsWith("/serialy/") && super.accepts(link, path);
    }

    @Override String genres(Element card) {
        Elements values = card.select(".has-overlay__meta");
        return card.hasClass("poster") && values.size() > 1 ? values.get(1).text() : super.genres(card);
    }
}
