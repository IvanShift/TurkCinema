package app.turkcinema;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The immutable boundary between sources, persistence and the two players. */
public final class Models {
    private Models() {}

    public static final class Show {
        public final String source, url, title, poster, description, year, genres, originalTitle, cast;
        private final String id;

        public Show(String source, String url, String title, String poster, String description,
                    String year, String genres) {
            this(source, url, title, poster, description, year, genres, "", "");
        }

        public Show(String source, String url, String title, String poster, String description,
                    String year, String genres, String originalTitle, String cast) {
            this.source = source;
            this.url = url;
            this.title = title;
            this.poster = poster;
            this.description = description;
            this.year = year;
            this.genres = genres;
            this.originalTitle = originalTitle;
            this.cast = cast;
            id = stableId(source, url);
        }

        private static final Pattern ARTICLE = Pattern.compile("/(\\d+)(?:-[^/]*)?\\.html?$");

        public String id() { return id; }

        // Each immutable card is compared by several lists and during every focus change.
        private static String stableId(String source, String url) {
            int query = url.indexOf('?'), fragment = url.indexOf('#');
            int end = query < 0 ? url.length() : query;
            if (fragment >= 0) end = Math.min(end, fragment);
            String stable = url.substring(0, end);
            String www = "https://www." + source + "/";
            if (stable.startsWith(www)) stable = "https://" + source + "/" + stable.substring(www.length());
            Matcher article = ARTICLE.matcher(stable);
            return source + ":" + (article.find() ? article.group(1) : stable);
        }

        public JSONObject toJson() throws JSONException {
            return new JSONObject().put("source", source).put("url", url).put("title", title)
                    .put("poster", poster).put("description", description)
                    .put("year", year).put("genres", genres)
                    .put("originalTitle", originalTitle).put("cast", cast);
        }

        public static Show fromJson(JSONObject obj) throws JSONException {
            return new Show(obj.getString("source"), obj.getString("url"), obj.getString("title"),
                    obj.optString("poster"), obj.optString("description"),
                    obj.optString("year"), obj.optString("genres"),
                    obj.optString("originalTitle"), obj.optString("cast"));
        }
    }

    public static final class Details {
        public final Show show;
        public final List<Episode> episodes;

        public Details(Show show, List<Episode> episodes) {
            this.show = show;
            this.episodes = immutable(episodes);
        }

        int startInSeason(int selected, int resume) {
            if (resume >= 0 && resume < episodes.size() && episodes.get(resume).season == selected)
                return resume;
            for (int i = 0; i < episodes.size(); i++) if (episodes.get(i).season == selected) return i;
            return -1;
        }

        /** Never turn a season boundary, duplicate or reversed playlist into a replay. */
        int nextIndex(int current) {
            if (current < 0 || current >= episodes.size()) return -1;
            Episode playing = episodes.get(current);
            int next = -1;
            for (int i = 0; i < episodes.size(); i++) {
                Episode candidate = episodes.get(i);
                if (candidate.season != playing.season || candidate.number <= playing.number) continue;
                if (next < 0 || candidate.number < episodes.get(next).number) next = i;
            }
            return next;
        }

        int previousIndex(int current) {
            for (int i = 0; current >= 0 && i < episodes.size(); i++) if (nextIndex(i) == current) return i;
            return -1;
        }

        public int resumeIndex(int season, int number, boolean completed) {
            for (int i = 0; i < episodes.size(); i++) {
                Episode current = episodes.get(i);
                if (current.season == season && current.number == number) {
                    if (!completed) return i;
                    return nextIndex(i);
                }
            }
            return -1;
        }

        public JSONObject toJson() throws JSONException {
            JSONArray items = new JSONArray();
            for (Episode item : episodes) items.put(item.toJson());
            return new JSONObject().put("show", show.toJson()).put("episodes", items);
        }

        public static Details fromJson(JSONObject data) throws JSONException {
            List<Episode> episodes = new ArrayList<>();
            JSONArray items = data.getJSONArray("episodes");
            for (int i = 0; i < items.length(); i++) episodes.add(Episode.fromJson(items.getJSONObject(i)));
            return new Details(Show.fromJson(data.getJSONObject("show")), episodes);
        }
    }

    public static final class Episode {
        public static final String PROVISIONAL = "?";
        public final int season, number;
        public final String label, url;
        public final List<Stream> streams;
        private final boolean numbered;

        public Episode(int season, int number, String label, String url, List<Stream> streams) {
            this(season, number, label, url, streams, true);
        }

        private Episode(int season, int number, String label, String url, List<Stream> streams, boolean numbered) {
            this.season = season;
            this.number = number;
            this.label = label;
            this.url = url;
            this.streams = immutable(streams);
            this.numbered = numbered;
        }

        /** A standalone player can be opened, but says nothing about the latest episode. */
        public static Episode standalone(String url, List<Stream> streams) {
            return new Episode(1, 1, "", url, streams, false);
        }

        public boolean standalone() { return !numbered; }
        public boolean confirmed() { return numbered && !PROVISIONAL.equals(label) && season > 0 && number > 0; }

        private JSONObject toJson() throws JSONException {
            JSONArray items = new JSONArray();
            for (Stream s : streams) items.put(s.toJson());
            return new JSONObject().put("season", season).put("number", number)
                    .put("label", label).put("url", url).put("streams", items).put("numbered", numbered);
        }

        private static Episode fromJson(JSONObject data) throws JSONException {
            JSONArray items = data.getJSONArray("streams");
            List<Stream> streams = new ArrayList<>();
            for (int i = 0; i < items.length(); i++) streams.add(Stream.fromJson(items.getJSONObject(i)));
            return new Episode(data.getInt("season"), data.getInt("number"),
                    data.optString("label"), data.optString("url"), streams, data.optBoolean("numbered", true));
        }
    }

    public static final class Stream {
        public final String url, referer, label;
        public final boolean web;

        public Stream(String url, String referer, boolean web, String label) {
            this.url = url;
            this.referer = referer;
            this.web = web;
            this.label = label;
        }

        private JSONObject toJson() throws JSONException {
            return new JSONObject().put("url", url).put("referer", referer)
                    .put("web", web).put("label", label);
        }

        private static Stream fromJson(JSONObject data) throws JSONException {
            return new Stream(data.getString("url"), data.optString("referer"),
                    data.getBoolean("web"), data.optString("label"));
        }
    }

    private static <T> List<T> immutable(List<T> list) {
        return Collections.unmodifiableList(new ArrayList<>(list));
    }
}
