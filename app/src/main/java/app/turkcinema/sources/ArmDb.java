package app.turkcinema.sources;

import app.turkcinema.Models.Stream;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;

final class ArmDb {
    private static final Pattern SOURCES = Pattern.compile("(?m)^[ \\t]*(?:const|let|var)\\s+sources\\s*=\\s*(?=\\[)");
    // Match only the player's known, contiguous setup. Never infer a master from filenames alone.
    private static final String ADAPTIVE_SETUP = "];lettemp=sources[0].file;if(sources.length>1){"
            + "temp=temp.split('/');temp.pop();temp.push('p.m3u8');temp=temp.join('/');}"
            + "playerInstance.setup({sources:[{file:temp}]";

    private ArmDb() {}

    static boolean supports(HttpUrl frame) {
        return frame != null && (frame.host().equals("armdb.org") || frame.host().equals("intrdb.com"))
                && frame.encodedPath().matches("/player/[0-9]+/?");
    }

    private static boolean usesAdaptiveSetup(String declaration) {
        String compact = declaration.replaceAll("\\s+", "");
        return compact.startsWith(ADAPTIVE_SETUP, compact.indexOf("];"));
    }

    /** Read the published configuration without evaluating any player scripts. */
    static void read(Document doc, HttpUrl frame, Map<String, Stream> result) {
        for (Element script : doc.select("script:not([src])")) {
            String data = script.data();
            Matcher start = SOURCES.matcher(data);
            if (!start.find()) continue;
            int end = Math.min(data.length(), start.end() + 16 * 1024);
            try {
                String declaration = data.substring(start.end(), end);
                Object value = new JSONTokener(declaration).nextValue();
                if (!(value instanceof JSONArray)) continue;
                JSONArray sources = (JSONArray) value;
                for (int i = 0; i < Math.min(12, sources.length()); i++) {
                    JSONObject source = sources.optJSONObject(i);
                    if (source == null) continue;
                    HttpUrl media = Pages.https(source.optString("file"));
                    if (!MediaLinks.allowedMedia(frame.host(), media)
                            || !media.host().equals("hls." + frame.host())) continue;
                    String label = source.optString("label");
                    if (!label.matches("[0-9]{2,4}p")) label = "";
                    String url = media.toString();
                    if (i == 0 && sources.length() > 1 && url.endsWith(".m3u8")
                            && !url.contains("?") && !url.contains("#") && usesAdaptiveSetup(declaration)) {
                        HttpUrl master = media.resolve("p.m3u8");
                        if (master != null) {
                            String link = master.toString();
                            result.putIfAbsent(link, new Stream(link, doc.location(), false, ""));
                        }
                    }
                    result.putIfAbsent(url, new Stream(url, doc.location(), false, label));
                }
            } catch (JSONException malformed) {
                // Keep the original iframe if the player changes its configuration format.
            }
        }
    }
}
