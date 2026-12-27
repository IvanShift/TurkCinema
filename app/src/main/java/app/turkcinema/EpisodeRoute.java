package app.turkcinema;

import app.turkcinema.Models.*;
import java.net.URI;
import java.util.*;
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;

/** One finite route per episode. Crossing providers never changes the user's progress identity. */
final class EpisodeRoute {
    private static final Pattern PART = Pattern.compile(
            "(?iu)(?:^|[-/_. ?&;])(?:part|chast|часть|bolum-part|dub|ozvuchka|translation)(?:[-/_. =0-9]|$)");

    private static boolean editionMarker(String url) {
        if (url == null || url.isEmpty()) return false;
        // Providers may mark the cut or dub in a query or a percent-encoded path.
        try { return PART.matcher(URI.create(url).getSchemeSpecificPart()).find(); }
        catch (IllegalArgumentException invalid) { return true; }
    }

    private final Deque<Show> remaining;
    private final Set<String> tried = new HashSet<>();

    EpisodeRoute(Show original, List<Show> alternatives, ToIntFunction<Show> score) {
        Set<String> seen = new HashSet<>();
        seen.add(original.source);
        List<Show> ranked = new ArrayList<>();
        for (Show show : alternatives) if (seen.add(show.source)) ranked.add(show);
        ranked.sort(Comparator.comparingInt(score).reversed());
        remaining = new ArrayDeque<>(ranked);
    }

    Show poll() { return remaining.poll(); }
    boolean available() { return !remaining.isEmpty(); }
    void skipRemaining() { remaining.clear(); }
    void attempted(Stream stream) { tried.add(stream.url); }

    static boolean namedEdition(List<Stream> streams) {
        for (Stream stream : streams) {
            if (editionMarker(stream.url) || editionMarker(stream.referer)) return true;
            String label = stream.label.trim();
            if (!stream.web && !label.isEmpty() && !PlayerQuality.fixed(label)
                    && !label.matches("(?i)HLS|AUTO|HD|SD|MP4|DASH")) return true;
        }
        return false;
    }

    List<Stream> direct(List<Stream> streams) {
        List<Stream> result = new ArrayList<>();
        for (Stream stream : streams)
            if (!stream.web && PlayerRules.https(stream.url) && tried.add(stream.url)) result.add(stream);
        return result;
    }

    static final class Match {
        final Episode episode;
        final boolean ask;

        Match(Episode episode, boolean ask) {
            this.episode = episode;
            this.ask = ask;
        }
    }

    static Match match(Details original, Episode target, Details other) {
        if (!target.confirmed() || other == null || other.show.source.equals(original.show.source)) return null;
        List<Show> none = Collections.emptyList();
        ShowGroups groups = ShowGroups.of(Arrays.asList(original.show, other.show), none, none, original.show);
        if (groups.variants(original.show).size() != 2) return null;
        Episode found = null;
        for (Episode item : other.episodes) {
            if (item.season != target.season || item.number != target.number) continue;
            if (found != null || !item.confirmed()) return null;
            found = item;
        }
        if (found == null) return null;
        // Even a numerically matching episode can be a differently cut or dubbed edition.
        Set<Long> first = numbering(original), second = numbering(other);
        boolean ask = first.isEmpty() || !first.equals(second) || !target.label.equalsIgnoreCase(found.label)
                || editionMarker(target.url) || editionMarker(found.url);
        return new Match(found, ask);
    }

    private static Set<Long> numbering(Details details) {
        Set<Long> keys = new HashSet<>();
        for (Episode item : details.episodes) {
            long key = ((long) item.season << 32) | item.number;
            if (!item.confirmed() || !keys.add(key)) return Collections.emptySet();
        }
        return keys;
    }
}
