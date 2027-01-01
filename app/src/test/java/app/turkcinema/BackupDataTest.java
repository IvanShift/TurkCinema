package app.turkcinema;

import app.turkcinema.Models.Show;
import org.json.JSONObject;
import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.*;

public class BackupDataTest {
    private static final String SOURCE = "turoktv.com";
    private final Show show = new Show(SOURCE, "https://turoktv.com/101-film.html?secret", "Test",
            "https://img.turoktv.com/a.jpg?secret", "secret", "2024", "secret");
    private final Map<String,Object> settings = new HashMap<>(), stars = new HashMap<>(), history = new HashMap<>();

    private String sample() throws Exception {
        settings.put("language", "ru");
        settings.put("proxy", "secret");
        settings.put("defaultPlayer", "secret");
        settings.put("cache", "secret");
        settings.put("address:" + SOURCE, "example.org");
        settings.put("enabledSources", Collections.singleton(SOURCE));
        settings.put("posterLimit", 100);
        settings.put("homeLayout", new HomeLayout().encode());
        JSONObject row = new JSONObject().put("show", show.toJson()).put("time", 1234)
                .put("category", "WATCHING").put("stream", "secret");
        stars.put(show.id(), row.toString());
        stars.put("baseline:" + show.id(), (1L << 32) + 2);
        stars.put("latest:" + show.id(), (1L << 32) + 4);
        history.put(show.id(), row.put("number", 2).put("season", 1).put("duration", 60000)
                .put("position", 15000).put("completed", false).put("hasNext", true).toString());
        history.put("played:" + show.id(), (1L << 32) + 2);
        history.put("pos:" + show.id() + ":1:1", -1L);
        history.put("pos:" + show.id() + ":1:2", 15000L);
        return BackupData.export(settings, stars, history).text;
    }

    /** A published move can make the built-in domain an explicit choice. */
    @Test public void theOriginalDomainOfTheSameSiteIsAValidAddress() throws Exception {
        sample();
        settings.put("address:" + SOURCE, SOURCE);
        settings.put("address:turserial.ru", "turkishtv.cc");
        BackupData copy = BackupData.parse(BackupData.export(settings, stars, history).text);
        assertEquals(Map.of(SOURCE, SOURCE), copy.addresses);
    }

    private JSONObject copy(Map<String,Object> from, int page, long time) throws Exception {
        JSONObject row = new JSONObject((String) from.get(show.id())).put("time", time);
        row.getJSONObject("show").put("url", "https://turoktv.com/" + page + "-film.html");
        return row;
    }

    @Test public void modesAndTheHomeScreenRowAreRestoredOnlyWithValidValues() throws Exception {
        sample();
        Map<String,Object> modes = Map.of("simpleMode", true, "performanceMode", PerformanceMode.LIGHTWEIGHT.name(),
                "checkUpdates", false, "tvContinue", false);
        settings.putAll(modes);
        Map<String,Object> copy = BackupData.parse(BackupData.export(settings, stars, history).text).settings;
        modes.forEach((key, value) -> assertEquals(key, value, copy.get(key)));
        settings.put("performanceMode", "FASTEST");
        settings.put("simpleMode", "yes");
        BackupData.Export damaged = BackupData.export(settings, stars, history);
        assertEquals(2, damaged.skipped);
        assertFalse(BackupData.parse(damaged.text).settings.containsKey("performanceMode"));
    }

    @Test public void oneDamagedEntryDoesNotBlockTheWholeBackup() throws Exception {
        sample();
        history.put("special", copy(history, 102, 2000).put("season", 0).toString());
        history.put("pos:" + show.id() + ":0:7", 5L);
        stars.put("later", copy(stars, 103, 2000).put("category", "FROM_A_LATER_VERSION").toString());
        settings.put("refreshMinutes", 7);
        history.put("unreadable", "{\"show\":");
        BackupData.Export export = BackupData.export(settings, stars, history);
        assertEquals(3, export.skipped);
        BackupData copy = BackupData.parse(export.text);
        assertEquals(java.util.Set.of(show.id()), copy.history.keySet());
        assertEquals(2, copy.stars.size());
        assertFalse(copy.settings.containsKey("refreshMinutes"));
        assertEquals("ru", copy.settings.get("language"));
    }

    @Test public void anOversizedLibraryKeepsItsNewestEntries() throws Exception {
        sample();
        for (int i = 0; i < 1003; i++) stars.put("s" + i, copy(stars, 2000 + i, 5000 + i).toString());
        BackupData.Export export = BackupData.export(settings, stars, history);
        assertEquals(4, export.skipped);
        BackupData copy = BackupData.parse(export.text);
        assertEquals(1000, copy.stars.size());
        assertFalse(copy.stars.containsKey(show.id()));
        assertTrue(copy.stars.keySet().stream().anyMatch(id -> id.endsWith(":3002")));
    }

    @Test public void originalTitleSurvivesBothCollectionsAndRemainsOptionalAndBounded() throws Exception {
        sample();
        for (Map<String,Object> collection : java.util.List.of(stars, history)) {
            JSONObject row = new JSONObject((String) collection.get(show.id()));
            row.getJSONObject("show").put("originalTitle", "Başka Hayat");
            collection.put(show.id(), row.toString());
        }
        String raw = BackupData.export(settings, stars, history).text;
        BackupData copy = BackupData.parse(raw);
        for (Map<String,Map<String,Object>> group : java.util.List.of(copy.stars, copy.history)) {
            String row = (String) group.get(show.id()).get(show.id());
            assertEquals("Başka Hayat", Library.Record.read(row).show.originalTitle);
        }
        JSONObject root = new JSONObject(raw);
        JSONObject card = root.getJSONArray("history").getJSONObject(0).getJSONObject("show");
        card.put("originalTitle", "a".repeat(513));
        rejects(root.toString());
        card.remove("originalTitle");
        BackupData.parse(root.toString());
        card.put("other", "x");
        rejects(root.toString());
    }

    @Test public void oldBackupsKeepTheirLayoutAndIgnoreRetiredSizePreferences() throws Exception {
        JSONObject root = new JSONObject(sample());
        JSONObject legacy = root.getJSONObject("settings").put("posterMode", "DENSE");
        for (String size : new String[]{"LARGE", "COMPACT"}) {
            legacy.put("posterSize", size);
            BackupData copy = BackupData.parse(root.toString());
            assertEquals("DENSE", copy.settings.get("posterMode"));
            assertFalse(copy.settings.containsKey("posterSize"));
        }
        legacy.put("posterSize", "UNKNOWN");
        rejects(root.toString());
        settings.put("posterSize", "COMPACT");
        assertFalse(sample().contains("posterSize"));
    }

    @Test public void privateDataIsExcludedAndDomainRestoreIsExplicit() throws Exception {
        String data = sample();
        assertFalse(data.contains("secret"));
        BackupData copy = BackupData.parse(data);
        assertEquals(1, copy.stars.size());
        assertEquals(1, copy.history.size());
        assertEquals(1, copy.addresses.size());
        assertEquals("ru", copy.settings.get("language"));
        assertEquals(Collections.singleton(SOURCE), copy.settings.get("enabledSources"));
        assertFalse(copy.settings.containsKey("address:" + SOURCE));
        assertFalse(copy.settings.containsKey("defaultPlayer"));
        Map<String,Object> restored = copy.missing(copy.stars, Collections.emptyMap());
        assertEquals((1L << 32) + 4, restored.get("latest:" + show.id()));
        assertEquals("WATCHING", new JSONObject((String) restored.get(show.id())).getString("category"));
        assertEquals(history.get("pos:" + show.id() + ":1:1"), copy.missing(copy.history,
                Collections.emptyMap()).get("pos:" + show.id() + ":1:1"));
    }

    @Test public void localRecordKeepsItsOwnHistoryAndTracking() throws Exception {
        BackupData copy = BackupData.parse(sample());
        assertTrue(copy.missing(copy.stars, stars).isEmpty());
        assertTrue(copy.missing(copy.history, Collections.singletonMap(show.id(), "local")).isEmpty());
    }

    @Test public void rejectsForeignFieldsWrongTypesInvalidAddressesAndCounts() throws Exception {
        JSONObject root = new JSONObject(sample());
        root.getJSONObject("settings").put("proxy", "secret");
        rejects(root.toString());
        root = new JSONObject(sample());
        root.getJSONObject("settings").put("autoplay", "true");
        rejects(root.toString());
        root = new JSONObject(sample());
        root.getJSONObject("addresses").put(SOURCE, "127.0.0.1");
        rejects(root.toString());
        root = new JSONObject(sample());
        root.getJSONArray("favorites").getJSONObject(0).getJSONObject("show").put("url", "https://evil.test/");
        rejects(root.toString());
        root = new JSONObject(sample());
        root.getJSONArray("history").getJSONObject(0).put("position", -55);
        rejects(root.toString());
        root = new JSONObject(sample());
        root.getJSONArray("history").put(root.getJSONArray("history").get(0));
        rejects(root.toString());
        rejects(sample() + "trailing");
        rejects("{\"format\":999}");
        rejects("[[[[[[[[[[[[[[[[[[[[[");
    }

    @Test public void rejectsOversizeCollectionsUnknownHostsAndForgedTrackingKeys() throws Exception {
        JSONObject root = new JSONObject(sample());
        root.getJSONArray("history").getJSONObject(0).getJSONObject("positions").put("1:1:2", 0);
        rejects(root.toString());
        root = new JSONObject(sample());
        root.getJSONArray("history").getJSONObject(0).put("played", 999);
        rejects(root.toString());
        root = new JSONObject(sample());
        root.getJSONArray("favorites").getJSONObject(0).put("extra", "url");
        rejects(root.toString());
        root = new JSONObject(sample());
        root.getJSONArray("favorites").getJSONObject(0).getJSONObject("show")
                .put("poster", "https://other.test/image.svg");
        rejects(root.toString());
        root = new JSONObject(sample());
        root.getJSONArray("favorites").getJSONObject(0).getJSONObject("show")
                .put("url", "https://hidden@turoktv.com/101-film.html");
        rejects(root.toString());
        root = new JSONObject(sample());
        for (int i = 0; i < 1000; i++) root.getJSONArray("history").put(i);
        rejects(root.toString());
    }

    @Test public void recognizesEmptyLibraryAndSafeBuiltInPlayer() throws Exception {
        settings.put("defaultPlayer", "media3");
        BackupData copy = BackupData.parse(BackupData.export(settings, stars, history).text);
        assertEquals("media3", copy.settings.get("defaultPlayer"));
        assertTrue(copy.stars.isEmpty());
        assertTrue(copy.history.isEmpty());
    }

    @Test public void onlySupportedPlaybackOptionsSurviveTheRoundTrip() throws Exception {
        settings.put("startQuality", "UP_TO_1080");
        settings.put("startTimeout", 15);
        settings.put("playbackSpeed", 125);
        settings.put("seekStep", 30);
        settings.put("sleepTimer", 120);
        BackupData copy = BackupData.parse(BackupData.export(settings, stars, history).text);
        assertEquals("UP_TO_1080", copy.settings.get("startQuality"));
        assertEquals(15, copy.settings.get("startTimeout"));
        assertEquals(125, copy.settings.get("playbackSpeed"));
        assertEquals(30, copy.settings.get("seekStep"));
        assertFalse(copy.settings.containsKey("sleepTimer"));
        for (String key : new String[]{"startQuality", "startTimeout", "playbackSpeed", "seekStep"}) {
            JSONObject root = new JSONObject(BackupData.export(settings, stars, history).text);
            root.getJSONObject("settings").put(key, key.equals("startQuality") ? "INVALID" : 9999);
            rejects(root.toString());
        }
    }

    @Test public void rejectsOversizeAndBrokenUtf8BeforeImport() throws Exception {
        for (byte[] bytes : new byte[][]{new byte[BackupData.MAX_BYTES + 1], {(byte) 0xff}}) {
            try {
                BackupData.read(new ByteArrayInputStream(bytes));
                fail("Accepted invalid input");
            } catch (java.io.IOException expected) { }
        }
        String source = sample();
        assertEquals(source, BackupData.read(new ByteArrayInputStream(source.getBytes(StandardCharsets.UTF_8))));
    }

    private static void rejects(String data) {
        try {
            BackupData.parse(data);
            fail("Accepted invalid backup");
        } catch (Exception expected) { }
    }
}
