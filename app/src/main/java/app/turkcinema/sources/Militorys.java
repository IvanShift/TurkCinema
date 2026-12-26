package app.turkcinema.sources;

import app.turkcinema.Models.Stream;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;

/** Read only the HLS URL printed in the player's public configuration. */
final class Militorys {
    static final String HOST = "militorys.net";
    private static final Pattern CONFIG = Pattern.compile(
            "\\bconfig\\s*:\\s*\\{[^}]{0,4096}?\"hls\"\\s*:\\s*\"([^\"]{1,4096})\"");
    private static final Pattern SEASON = Pattern.compile("\\bseason\\s*:\\s*(\\d+)");
    private static final Pattern EPISODE = Pattern.compile("\\bepisode\\s*:\\s*(\\d+)");

    private Militorys() {}

    static Stream read(Document doc, HttpUrl frame) {
        for (Element script : doc.select("script:not([src])")) {
            String data = script.data();
            Matcher m = CONFIG.matcher(data);
            if (!m.find() || !matches(data, SEASON, frame.queryParameter("season"))
                    || !matches(data, EPISODE, frame.queryParameter("ser"))) continue;
            HttpUrl hls = Pages.https(m.group(1).replace("\\/", "/"));
            if (hls != null && hls.encodedPath().endsWith(".m3u8")
                    && (hls.host().equals(HOST) || hls.host().endsWith("." + HOST)))
                return new Stream(hls.toString(), doc.location(), false, "HLS");
        }
        return null;
    }

    private static boolean matches(String data, Pattern field, String expected) {
        if (expected == null) return true;
        Matcher m = field.matcher(data);
        return m.find() && expected.equals(m.group(1));
    }
}
