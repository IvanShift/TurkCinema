package app.turkcinema.sources;

import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

import static app.turkcinema.sources.SourceRegistry.Option.*;

/** Single ordered list of permanent source keys, adapter factories and catalogue policy. */
final class SourceRegistry {
    enum Option { SINGLE_PAGE, LOCAL_SEARCH, WIDE_POSTERS, CATEGORY_YEAR, RETIRED }

    static final SourceRegistry BUILT_IN = new SourceRegistry(
            // The provider's own search returns episode links instead of shows.
            new Site("turoktv.com", "TurokTV", TurokTv::new, SINGLE_PAGE, LOCAL_SEARCH),
            // Activity years on these cards need not be the premiere year.
            new Site("ruturkserial.net", "RuTurkSerial", RuTurkSerial::new, LOCAL_SEARCH, WIDE_POSTERS, CATEGORY_YEAR),
            new Site("turserial.ru", "TurSerial", TurSerial::new),
            new Site("turkishtv.cc", "TurkishTV", TurkishTv::new),
            new Site("hd.turkserial.pro", "HD TurkSerial", HdTurkSerial::new, RETIRED)
    );

    /** A definition is shared by the default adapter and every replacement host. */
    static final class Site {
        final String key;
        final String label;
        private final Function<SiteAddress, SourceAdapter> factory;
        private final EnumSet<Option> options = EnumSet.noneOf(Option.class);

        Site(String key, String label, Function<SiteAddress, SourceAdapter> factory, Option... options) {
            if (key == null || !key.equals(SiteAddress.normalize(key)))
                throw new IllegalArgumentException("Expected a canonical provider domain: " + key);
            this.key = key;
            this.label = label;
            this.factory = factory;
            Collections.addAll(this.options, options);
        }

        boolean has(Option option) { return options.contains(option); }

        private SourceAdapter bind(String host) {
            SiteAddress route = new SiteAddress(this, host);
            SourceAdapter adapter = factory.apply(route);
            if (adapter == null || adapter.address() != route)
                throw new IllegalArgumentException("Adapter ignored the address for " + key);
            return adapter;
        }
    }

    final Map<String, String> active;
    private final Map<String, SourceAdapter> defaults;

    SourceRegistry(Site... sites) {
        Map<String, SourceAdapter> all = new LinkedHashMap<>();
        Map<String, String> visible = new LinkedHashMap<>();
        for (Site site : sites) {
            if (all.put(site.key, site.bind(site.key)) != null)
                throw new IllegalArgumentException("Duplicate source " + site.key);
            if (!site.has(RETIRED)) visible.put(site.key, site.label);
        }
        defaults = Collections.unmodifiableMap(all);
        active = Collections.unmodifiableMap(visible);
    }

    SourceAdapter original(String key) { return defaults.get(key); }

    /** First registered site wins if a restored configuration contains a conflicting mirror. */
    Map<String, SourceAdapter> bind(Map<String, String> overrides) {
        if (overrides.isEmpty()) return defaults;
        Map<String, SourceAdapter> configured = new LinkedHashMap<>(defaults);
        for (String key : active.keySet()) {
            String host = SiteAddress.normalize(overrides.get(key));
            if (host != null && !key.equals(host) && available(configured, key, host))
                configured.put(key, original(key).site().bind(host));
        }
        return Collections.unmodifiableMap(configured);
    }

    boolean acceptsAddress(Map<String, SourceAdapter> configured, String key, String input) {
        String host = SiteAddress.normalize(input);
        return host != null && active.containsKey(key) && available(configured, key, host);
    }

    /** Each host belongs to one parser, even if a provider is disabled, moved or retired. */
    private boolean available(Map<String, SourceAdapter> configured, String key, String host) {
        if (defaults.containsKey(host)) return host.equals(key);
        for (SourceAdapter site : configured.values())
            if (!key.equals(site.address().source) && host.equals(site.domain())) return false;
        return true;
    }
}
