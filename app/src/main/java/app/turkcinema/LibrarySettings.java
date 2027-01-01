package app.turkcinema;

import android.content.SharedPreferences;
import app.turkcinema.sources.Sources;
import java.util.*;

/** Typed settings shared by the library facade. The preference namespace is independent of watch data. */
abstract class LibrarySettings {
    private final SharedPreferences prefs;
    private static final String LANGUAGE = "language";
    private static final String INPUT = "inputMode", ADDRESS = "address:";
    private static final String PERFORMANCE = "performanceMode";
    private static final String POSTER_MODE = "posterMode";
    private static final String CHECK_UPDATES = "checkUpdates";
    private static final String FILTER = "favoriteFilter", SORT = "favoriteSort";
    private static final String PROXY = "proxy";
    private static final String SOURCES = "enabledSources";
    private static final String SIMPLE = "simpleMode", AUTOPLAY = "autoplay", REFRESH = "refreshMinutes";
    private static final String TV_CONTINUE = "tvContinue";

    LibrarySettings(SharedPreferences prefs) { this.prefs = prefs; }

    String language() { return prefs.getString(LANGUAGE, "ru"); }
    void language(String locale) { prefs.edit().putString(LANGUAGE, locale).apply(); }
    boolean simpleMode() { return prefs.getBoolean(SIMPLE, false); }
    void simpleMode(boolean enabled) { prefs.edit().putBoolean(SIMPLE, enabled).apply(); }
    boolean automaticChecks() { return prefs.getBoolean(CHECK_UPDATES, true); }
    void toggleChecks() { prefs.edit().putBoolean(CHECK_UPDATES, !automaticChecks()).apply(); }
    InputMode inputMode() { return InputMode.read(prefs.getString(INPUT, "")); }
    void inputMode(InputMode mode) { prefs.edit().putString(INPUT, mode.name()).apply(); }

    private <T extends Enum<T>> T enumPreference(String key, T fallback) {
        try {
            return Enum.valueOf(fallback.getDeclaringClass(), prefs.getString(key, fallback.name()));
        } catch (IllegalArgumentException | ClassCastException invalid) {
            return fallback;
        }
    }

    PerformanceMode performance() { return enumPreference(PERFORMANCE, PerformanceMode.AUTO); }

    void performance(PerformanceMode mode) { prefs.edit().putString(PERFORMANCE, mode.name()).apply(); }

    PosterStyle posterStyle() {
        return enumPreference(POSTER_MODE, PosterStyle.MIXED);
    }

    void posterStyle(PosterStyle style) {
        prefs.edit().putString(POSTER_MODE, style.name()).apply();
    }

    ProxySettings proxy() {
        ProxySettings saved = ProxySettings.parse(prefs.getString(PROXY, null));
        return saved == null ? ProxySettings.disabled() : saved;
    }

    void proxy(ProxySettings settings) {
        if (settings.enabled()) prefs.edit().putString(PROXY, settings.url()).apply();
        else prefs.edit().remove(PROXY).apply();
    }

    Map<String, String> addresses() {
        Map<String, String> result = new LinkedHashMap<>();
        for (String source : Sources.sites().keySet()) {
            String host = prefs.getString(ADDRESS + source, null);
            if (host != null) result.put(source, host);
        }
        return result;
    }

    /** Only store explicit overrides. The standard address follows the published list and future releases. */
    void sourceAddress(String source, String host, String standard) {
        String key = ADDRESS + source;
        if (standard.equals(host)) prefs.edit().remove(key).apply();
        else prefs.edit().putString(key, host).apply();
    }

    boolean autoplay() { return prefs.getBoolean(AUTOPLAY, true); }
    void toggleAutoplay() { prefs.edit().putBoolean(AUTOPLAY, !autoplay()).apply(); }
    boolean tvContinue() { return prefs.getBoolean(TV_CONTINUE, true); }
    void toggleTvContinue() { prefs.edit().putBoolean(TV_CONTINUE, !tvContinue()).apply(); }

    Map<String, String> enabledSources() {
        return Sources.selected(prefs.getStringSet(SOURCES, Collections.emptySet()));
    }

    void selectSources(Set<String> domains) {
        // "All" follows future registry additions without a preference migration.
        if (domains.containsAll(Sources.sites().keySet())) prefs.edit().remove(SOURCES).apply();
        else prefs.edit().putStringSet(SOURCES, new HashSet<>(domains)).apply();
    }

    int refreshMinutes() {
        return RefreshSchedule.minutes(prefs.getInt(REFRESH, RefreshSchedule.DEFAULT_MINUTES));
    }
    void refreshMinutes(int value) { prefs.edit().putInt(REFRESH, RefreshSchedule.minutes(value)).apply(); }

    FavoriteLists.Group favoriteFilter() {
        return enumPreference(FILTER, FavoriteLists.Group.ALL);
    }

    void filterFavorites(FavoriteLists.Group group) { prefs.edit().putString(FILTER, group.name()).apply(); }

    FavoriteLists.Sort favoriteOrder() { return enumPreference(SORT, FavoriteLists.Sort.ADDED); }

    void orderFavorites(FavoriteLists.Sort sort) { prefs.edit().putString(SORT, sort.name()).apply(); }
}
