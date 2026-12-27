package app.turkcinema;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import java.util.*;

/** Search terms have their own store and never include unfinished input or proxy addresses. */
final class SearchHistory {
    private static final String TERMS = "recent";
    private static final int LIMIT = 10;
    private final SharedPreferences store;

    SearchHistory(Context context) {
        store = context.getSharedPreferences("search", Context.MODE_PRIVATE);
    }

    List<String> recent() { return decode(store.getString(TERMS, "[]")); }

    void remember(String text) {
        store.edit().putString(TERMS, record(store.getString(TERMS, "[]"), text)).apply();
    }

    void clear() { store.edit().remove(TERMS).apply(); }

    static List<String> decode(String data) {
        List<String> result = new ArrayList<>();
        try {
            JSONArray items = new JSONArray(data);
            for (int i = 0; i < Math.min(LIMIT, items.length()); i++) {
                Object item = items.opt(i);
                if (item instanceof String && valid((String) item)) result.add((String) item);
            }
        } catch (JSONException ignored) { /* Treat a corrupt history as empty. */ }
        return result;
    }

    private static boolean valid(String text) {
        return text.length() <= 120 && !SearchIndex.key(text).isEmpty();
    }

    static String record(String data, String text) {
        String term = text.trim();
        if (!valid(term)) return data;
        String key = SearchIndex.key(term);
        List<String> items = decode(data);
        items.removeIf(old -> SearchIndex.key(old).equals(key));
        items.add(0, term);
        return new JSONArray(items.subList(0, Math.min(LIMIT, items.size()))).toString();
    }
}
