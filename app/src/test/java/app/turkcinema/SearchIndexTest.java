package app.turkcinema;

import app.turkcinema.Models.Show;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class SearchIndexTest {
    private static Show card(String source, int id, String title) {
        return new Show(source, "https://" + source + "/" + id + "-name.html", title, "", "", "", "");
    }

    private final Show city = card("one", 1, "Далёкий город");
    private final Show garden = card("two", 2, "Сад в городе");
    private final Show stars = card("one", 3, "Звёзды / Yıldızlar");
    private final List<Show> all = List.of(city, garden, stars);

    @Test public void normalizesBothScriptsAndEmbeddedOriginalTitles() {
        assertEquals(List.of(city), Catalog.match(all, " Далекий-ГОРОД "));
        assertEquals(List.of(stars), Catalog.match(all, "Yildizlar"));
        assertEquals("kizilcik serbeti", SearchIndex.key("KIZILCIK Şerbetİ"));
        assertNotEquals(SearchIndex.key("й"), SearchIndex.key("и"));
    }

    @Test public void allowsOneTypoInAnEntireWordOrPhrase() {
        for (String q : List.of("далкеий", "далеикй город", "далекий гарод", "далекий гороод",
                "далекий грод", "далекий горд"))
            assertEquals(q, List.of(city), Catalog.match(all, q));
        for (String q : List.of("гор", "сад!")) assertFalse(Catalog.match(all, q).isEmpty());
        for (String q : List.of("", "!!!", "сат", "далеком", "далекий снег", "далекои горрд"))
            assertTrue(q, Catalog.match(all, q).isEmpty());
    }

    @Test public void deduplicatesSuggestionsButPreservesDifferentSourceCardsAndOrder() {
        Show second = card("two", 1, "Далекий город");
        Show exact = card("one", 2, "Город");
        List<Show> shows = List.of(garden, city, second, exact, card("two", 3, "Голод"));
        SearchIndex index = new SearchIndex(shows);
        assertEquals(List.of("Город", "Сад в городе", "Далёкий город"), index.suggest("город", List.of(), 3));
        assertEquals(List.of("город", "Сад в городе"), index.suggest("город", List.of("город"), 2));
        assertEquals(List.of(exact, garden, city, second, shows.get(4)), Catalog.match(shows, "город"));
    }

    @Test public void historyIsBoundedRecentAndToleratesBrokenPreferences() {
        assertTrue(SearchHistory.decode("[").isEmpty());
        String raw = "[]";
        for (int i = 0; i < 40; i++) raw = SearchHistory.record(raw, "Запрос " + i);
        List<String> history = SearchHistory.decode(raw);
        assertEquals(10, history.size());
        assertEquals("Запрос 39", history.get(0));
        assertEquals(history.subList(0, 3), new SearchIndex(all).suggest("", history, 3));
        raw = SearchHistory.record(raw, "  далёкий  ");
        raw = SearchHistory.record(raw, "Далекий");
        raw = SearchHistory.record(raw, " ");
        raw = SearchHistory.record(raw, "x".repeat(512));
        assertEquals(List.of("Далекий", "Запрос 39"), SearchHistory.decode(raw).subList(0, 2));
    }

    @Test public void originalTitleAndCastSurvivePersistenceAndRefresh() throws Exception {
        Show detail = new Show(city.source, city.url, city.title, "", "Plot", "", "", "Uzak Şehir", "Ozan Akbaba");
        Show merged = Catalog.enrich(city, Show.fromJson(detail.toJson()));
        assertEquals(List.of(merged), Catalog.match(List.of(merged), "uzak sehir"));
        assertEquals(List.of(merged), Catalog.match(List.of(merged), "akbaba"));
        assertTrue(Catalog.match(List.of(merged), "Plot").isEmpty());
        assertEquals(List.of(city.title), new SearchIndex(List.of(merged)).suggest("ozan", List.of(), 3));
        org.json.JSONObject old = city.toJson();
        old.remove("originalTitle");
        old.remove("cast");
        assertTrue(Show.fromJson(old).cast.isEmpty());
        assertTrue(Show.fromJson(old).originalTitle.isEmpty());
    }

    @Test public void localMatchesRespectEnabledSourcesAndDoNotOverrideLiveMetadata() {
        Show live = card("one", 1, "Updated");
        List<Show> visible = SearchIndex.combine(Set.of("one"), List.of(live), all);
        assertEquals(List.of("Updated", stars.title), List.of(visible.get(0).title, visible.get(1).title));
        assertEquals(2, visible.size());
    }
}
