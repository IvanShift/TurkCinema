package app.turkcinema;

import java.util.List;
import java.util.Locale;

/** Persist only meaningful metadata. Track numbers are valid for a single playlist. */
final class AudioChoice {
    private AudioChoice() {}

    static String key(String language, String label) {
        String code = language == null ? "" : language.trim().toLowerCase(Locale.ROOT);
        String name = label == null ? "" : label.trim().toLowerCase(Locale.ROOT);
        if ("und".equals(code) || !code.matches("[a-z]{2,3}(-[a-z0-9]{1,8}){0,3}")) code = "";
        if (name.length() > 80 || !name.matches("[\\p{L}\\p{N} ._()’'\\-]*")) return "";
        if (name.isEmpty() && code.isEmpty()) return "";
        return code + "|" + name;
    }

    static int find(List<String> keys, String preference) {
        if (preference.isEmpty()) return 0;
        int at = keys.indexOf(preference);
        return at >= 0 && at == keys.lastIndexOf(preference) ? at + 1 : 0;
    }
}
