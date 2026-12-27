package app.turkcinema;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import app.turkcinema.Models.Stream;

/** Stable provider order within each engine. Each manual selection gets one round of retries. */
final class PlayerPlan {
    private final List<Stream> options = new ArrayList<>();
    private final List<Integer> players = new ArrayList<>();
    private final List<Integer> groups = new ArrayList<>();
    private final List<Map<String, Integer>> qualities = new ArrayList<>();
    private final boolean webFirst;
    private final PlaybackPolicy policy;
    private final int firstGroupSize;
    private final ArrayDeque<Integer> pending = new ArrayDeque<>();
    private int current;

    PlayerPlan(List<Stream> streams, boolean webFirst) {
        this(streams, webFirst, PlaybackPolicy.STANDARD);
    }

    PlayerPlan(List<Stream> streams, boolean webFirst, PlaybackPolicy policy) {
        this.policy = policy;
        this.webFirst = webFirst;
        Set<String> seen = new HashSet<>();
        List<Stream> direct = new ArrayList<>(), frames = new ArrayList<>();
        for (Stream stream : streams) {
            if (!PlayerRules.https(stream.url) || !seen.add(stream.url)) continue;
            (stream.web ? frames : direct).add(stream);
        }
        direct.sort(java.util.Comparator.comparingInt(item -> policy.priority(item.label)));
        // Only use an isolated HTML video element if the source supplied no actual player.
        if (frames.isEmpty() && !direct.isEmpty()) frames.add(direct.get(0));
        options.addAll(webFirst ? frames : direct);
        firstGroupSize = options.size();
        options.addAll(webFirst ? direct : frames);
        // Labelled playlists from a single iframe are resolutions, not different players.
        Map<String, Integer> renditions = new LinkedHashMap<>();
        for (int i = 0; i < options.size(); i++) {
            Stream item = options.get(i);
            boolean fixed = !web(i) && PlayerQuality.fixed(item.label);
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
        return new PlayerPlan(expanded, false, policy);
    }
    int playerCount() { return players.size(); }
    int playerNumber() { return groups.get(current) + 1; }
    int nextPlayer() { return players.get(playerNumber() % playerCount()); }
    Map<String, Integer> qualities() { return qualities.get(groups.get(current)); }

    /** A refreshed playlist can reorder renditions or omit one. An old index could open WebView. */
    void restore(PlayerPlan previous) {
        if (previous.size() == 0) return;
        Stream old = previous.stream();
        int best = -1, score = -1;
        for (int i = 0; i < size(); i++) {
            if (web(i) != previous.web()) continue;
            Stream option = options.get(i);
            int match = option.url.equals(old.url) ? 4 : (option.referer.equals(old.referer) ? 2 : 0)
                    + (option.label.equals(old.label) ? 1 : 0);
            if (match > score) {
                score = match;
                best = i;
            }
        }
        if (best >= 0) select(best);
    }

    void select(int index) {
        current = index >= 0 && index < size() ? index : 0;
        pending.clear();
        if (size() == 0) return;
        // Each provider gets its selected quality and at most one lower rendition.
        // Manual choices start a new round. Timeouts and errors consume the same queue.
        int group = groups.get(current);
        Set<String> tried = new HashSet<>();
        for (int offset = 0; offset < players.size(); offset++) {
            int next = (group + offset) % players.size();
            int item = offset == 0 ? current : players.get(next);
            Stream entry = options.get(item);
            Map<String, Integer> fixed = qualities.get(next);
            if (!web(item) && fixed.isEmpty() && tried.contains(entry.referer)) continue;
            if (offset != 0) pending.add(item);
            if (fixed.size() < 2) continue;
            TreeSet<Integer> heights = new TreeSet<>();
            for (String label : fixed.keySet()) heights.add(PlayerQuality.preferredHeight(label));
            int lower = PlayerQuality.lower(heights, PlayerQuality.preferredHeight(entry.label));
            if (lower > 0) pending.add(fixed.get(lower + "p"));
            if (fixed.containsKey("720p") && fixed.containsKey("480p")) tried.add(entry.referer);
        }
    }

    String lowerLabel() {
        Integer next = pending.peek();
        return next != null && groups.get(current).equals(groups.get(next)) ? options.get(next).label : null;
    }

    boolean canOpenWeb() {
        for (int index : pending) if (web(index)) return true;
        return false;
    }

    boolean webNext() { return !pending.isEmpty() && web(pending.peek()); }

    enum Recovery { STREAM, SOURCE, STOP }

    /** A blocked WebView also affects hidden iframe discovery, before a plan has streams. */
    Recovery recover(boolean webBlocked, boolean otherSource) {
        if (webBlocked ? advanceTo(false) : advance()) return Recovery.STREAM;
        return otherSource ? Recovery.SOURCE : Recovery.STOP;
    }

    boolean advanceTo(boolean useWeb) {
        while (advance()) if (web() == useWeb) return true;
        return false;
    }

    boolean advance() {
        if (pending.isEmpty()) return false;
        current = pending.remove();
        return true;
    }
}
