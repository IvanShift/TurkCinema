package app.turkcinema.sources;

import app.turkcinema.Models.Stream;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;

/** PlayerJS publishes either a single file or a comma-separated list of labelled renditions. */
final class PlayerJs {
    private static final Pattern INIT = Pattern.compile("\\bnew\\s+Playerjs\\s*\\(\\s*\\{");
    private static final Pattern FILE = Pattern.compile(
            "(?:^|,)\\s*['\"]?file['\"]?\\s*:\\s*(?:atob\\(\\s*['\"]([A-Za-z0-9+/=]+)['\"]\\s*\\)"
                    + "|['\"]([^'\"\\r\\n]+)['\"])\\s*(?=[,}])");
    private static final Pattern RENDITION = Pattern.compile("(?:\\[([0-9]{2,4}p)])?(https://[^\\s]+)");

    private PlayerJs() {}

    static void read(Document doc, String domain, Map<String, Stream> result) {
        for (Element script : doc.select("script:not([src])")) {
            String text = script.data();
            Matcher init = INIT.matcher(text);
            if (!init.find()) continue;
            // Only parse literal configuration, never call the site's JavaScript.
            Matcher file = FILE.matcher(text.substring(init.end(), Math.min(text.length(), init.end() + 16384)));
            if (!file.find()) continue;
            String value = file.group(2);
            if (value == null) {
                try {
                    value = new String(Base64.getDecoder().decode(file.group(1)), StandardCharsets.UTF_8);
                } catch (IllegalArgumentException invalid) {
                    continue;
                }
            }
            String[] items = value.replace("\\/", "/").split(",(?=\\s*\\[)", 13);
            if (items.length > 12) continue;
            // Prefer the TV rendition when the player supplies no adaptive manifest.
            List<Stream> files = new ArrayList<>();
            for (String item : items) {
                Matcher match = RENDITION.matcher(item.trim());
                if (!match.matches()) continue;
                HttpUrl media = Pages.https(match.group(2));
                if (!MediaLinks.allowedMedia(domain, media)) continue;
                String label = match.group(1) == null ? "" : match.group(1);
                files.add(new Stream(media.toString(), doc.location(), false, label));
            }
            files.sort(Comparator.comparingInt(s -> "720p".equals(s.label) ? 0 : 1));
            for (Stream stream : files) result.putIfAbsent(stream.url, stream);
        }
    }
}
