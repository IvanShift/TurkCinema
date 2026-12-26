package app.turkcinema;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import app.turkcinema.Models.Stream;

/** Stable provider order within each engine. Each manual selection gets one round of retries. */
final class PlayerPlan {
    private final List<Stream> options = new ArrayList<>();
    private final List<Integer> players = new ArrayList<>();
    private final List<Integer> groups = new ArrayList<>();
    private final List<Map<String, Integer>> qualities = new ArrayList<>();
    private final boolean webFirst;
    private final int firstGroupSize;
    private int current, remaining;

    PlayerPlan(List<Stream> streams, boolean webFirst) {
        this.webFirst = webFirst;
        Set<String> seen = new HashSet<>();
        List<Stream> direct = new ArrayList<>(), frames = new ArrayList<>();
        for (Stream stream : streams) {
            if (!PlayerRules.https(stream.url) || !seen.add(stream.url)) continue;
            (stream.web ? frames : direct).add(stream);
        }
        // Only use an isolated HTML video element if the source supplied no actual player.
        if (frames.isEmpty() && !direct.isEmpty()) frames.add(direct.get(0));
        options.addAll(webFirst ? frames : direct);
        firstGroupSize = options.size();
        options.addAll(webFirst ? direct : frames);
        // Labelled playlists from a single iframe are resolutions, not different players.
        Map<String, Integer> renditions = new LinkedHashMap<>();
        for (int i = 0; i < options.size(); i++) {
            Stream item = options.get(i);
            boolean fixed = !web(i) && item.label.matches("[0-9]{2,4}p");
            Integer group = fixed ? renditions.get(item.referer) : null;
            if (group == null || qualities.get(group).containsKey(item.label)) {
                group = players.size();
                players.add(i);
                qualities.add(new LinkedHashMap<>());
                if (fixed) renditions.put(item.referer, group);
            }
            groups.add(group);
            if (fixed) qualities.get(group).put(item.label, i);
        }
        select(0);
    }

    int size() { return options.size(); }
    int index() { return current; }
    Stream stream() { return options.get(current); }
    private boolean web(int index) { return (index < firstGroupSize) == webFirst; }
    boolean web() { return web(current); }
    String externalUrl() { return PlayerRules.externalUrl(options, current); }
    boolean acceptsDiscovery() { return !webFirst && firstGroupSize == 0 && size() > 0; }

    PlayerPlan withDirect(Stream stream) {
        List<Stream> expanded = new ArrayList<>(options);
        expanded.add(0, stream);
        return new PlayerPlan(expanded, false);
    }
    int playerCount() { return players.size(); }
    int playerNumber() { return groups.get(current) + 1; }
    int nextPlayer() { return players.get(playerNumber() % playerCount()); }
    Map<String, Integer> qualities() { return qualities.get(groups.get(current)); }

    void select(int index) {
        current = index >= 0 && index < size() ? index : 0;
        remaining = size() - 1;
    }

    boolean advance() {
        if (remaining <= 0) return false;
        remaining--;
        current = (current + 1) % size();
        return true;
    }

    boolean advanceAfterTimeout() {
        // Do not spend a full startup timeout on each resolution of the same server.
        while (advance()) if (web()) return true;
        return false;
    }
}
