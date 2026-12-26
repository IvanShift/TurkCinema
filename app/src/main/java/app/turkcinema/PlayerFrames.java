package app.turkcinema;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.function.Function;

import app.turkcinema.Models.Stream;

final class PlayerFrames {
    private PlayerFrames() {}

    static String query(String selector) {
        return "(function(){var out=[],frames=document.querySelectorAll(" + JSONObject.quote(selector) + ");"
                + "for(var i=0;i<frames.length && out.length<8;i++){var f=frames[i];"
                + "if(f.offsetWidth && f.offsetHeight && f.src && f.src.length<4096)out.push(f.src);}"
                + "return out;})()";
    }

    static Stream select(String json, Function<String, Stream> approve) {
        if (json == null || json.length() > 65536 || !json.startsWith("[")) return null;
        try {
            JSONArray urls = new JSONArray(json);
            for (int i = 0; i < Math.min(8, urls.length()); i++) {
                Object candidate = urls.opt(i);
                if (!(candidate instanceof String)) continue;
                Stream frame = approve.apply((String) candidate);
                if (frame != null) return frame;
            }
        } catch (JSONException ignored) {
            // No valid result yet.
        }
        return null;
    }
}
