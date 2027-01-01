package app.turkcinema;

import app.turkcinema.Models.*;
import org.junit.Test;
import org.json.JSONObject;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class ModelTest {
    static Show show(String site, String path) {
        return new Show(site, "https://" + site + "/" + path, "Тест", "", "", "2024", "Драма");
    }

    @Test public void movedLinksRetainIdentityButOtherSitesStaySeparate() {
        Show first = show("sample.test", "a/42-test.html");
        Show moved = show("sample.test", "b/42-test.html?ref=home");
        assertEquals(first.id(), moved.id());
        assertNotEquals(first.id(), show("other.test", "a/42-test.html").id());
        assertNotEquals(first.id(), show("sample.test", "a/43-test.html").id());
        assertNotEquals(show("sample.test", "x").id(), show("sample.test", "y").id());
    }

    private final Episode one = new Episode(1,1,"A","https://example.test/1",
            Collections.singletonList(new Stream("https://cdn.test/a.m3u8","https://example.test/",false,"HD")));
    private final Episode two = new Episode(2,1,"B","",Collections.emptyList());
    private final Details details = new Details(show("example.test","test"), Arrays.asList(one,two));

    @Test public void aStandaloneEmbedIsNotAnEpisodeNumberEvenAfterSessionRestore() throws Exception {
        Episode standalone = Episode.standalone(one.url, one.streams);
        Details data = new Details(details.show, Arrays.asList(standalone, one));
        Details restored = Details.fromJson(data.toJson());
        assertFalse(restored.episodes.get(0).confirmed());
        assertTrue(restored.episodes.get(1).confirmed());
        assertFalse(new Episode(1,2,Episode.PROVISIONAL,"",Collections.emptyList()).confirmed());
    }

    @Test public void playbackSessionRestoresSourceRefererAndEpisodes() throws Exception {
        Details read = Details.fromJson(new JSONObject(details.toJson().toString()));
        assertEquals(2, read.episodes.size());
        assertEquals("Тест", read.show.title);
        assertEquals("B", read.episodes.get(1).label);
        Stream stream = read.episodes.get(0).streams.get(0);
        assertFalse(stream.web);
        assertEquals("https://example.test/", stream.referer);
        assertEquals("https://cdn.test/a.m3u8", stream.url);
    }

    @Test public void completionAdvancesOnlyWithinTheCurrentSeason() {
        assertEquals(0, details.resumeIndex(1,1,false));
        assertEquals(-1, details.resumeIndex(1,1,true));
        assertEquals(1, details.resumeIndex(2,1,false));
        assertEquals(-1, details.resumeIndex(2,1,true));
        assertEquals(-1, details.resumeIndex(99,10,false));
    }

    @Test public void nextUsesEpisodeNumbersInsteadOfSourceOrderAndNeverWraps() {
        Episode first = new Episode(1, 1, "", "", Collections.emptyList());
        Episode second = new Episode(1, 2, "", "", Collections.emptyList());
        Episode third = new Episode(1, 3, "", "", Collections.emptyList());
        Details list = new Details(details.show, Arrays.asList(third, first, second, first, details.episodes.get(1)));
        assertEquals(2, list.nextIndex(1));
        assertEquals(0, list.nextIndex(2));
        assertEquals(-1, list.nextIndex(0));
        assertEquals(-1, list.nextIndex(4));
        assertEquals(-1, list.nextIndex(-1));
        assertEquals(-1, list.nextIndex(5));
        assertEquals(1, list.previousIndex(2));
        assertEquals(2, list.previousIndex(0));
        assertEquals(-1, list.previousIndex(1));
        assertEquals(-1, list.previousIndex(-1));
        assertEquals(0, list.resumeIndex(1, 2, true));
        assertEquals(-1, list.resumeIndex(1, 3, true));
    }

    @Test public void primaryButtonAlwaysTargetsTheSelectedSeason() {
        assertEquals(1, details.startInSeason(2,0));
        assertEquals(0, details.startInSeason(1,1));
        assertEquals(1, details.startInSeason(2,-1));
        assertEquals(1, details.startInSeason(2,1));
    }
}
