package app.turkcinema;

import app.turkcinema.Models.Show;
import app.turkcinema.sources.Sources;
import okhttp3.OkHttpClient;
import org.json.JSONArray;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class ShowVariantsTest {
    private final Sources sources = new Sources(new OkHttpClient());
    private final Show selected = ModelTest.show("turoktv.com", "12-x.html");
    private final Show other = ModelTest.show("turserial.ru", "22-x.html");
    private final Set<String> enabled = Sources.sites().keySet();

    @Test public void onlyOtherEnabledSitesWithValidOwnedPagesSurvive() throws Exception {
        Show external = new Show("turserial.ru", "https://not-turserial.test/22-x.html", "Тест", "", "", "2024", "");
        String json = ShowVariants.encode(Arrays.asList(selected, other));
        assertEquals(other.id(), ShowVariants.decode(json, selected, sources, enabled).get(0).id());
        assertTrue(ShowVariants.decode(json, selected, sources, Collections.singleton(selected.source)).isEmpty());
        assertTrue(ShowVariants.decode(ShowVariants.encode(Arrays.asList(selected, external)),
                selected, sources, enabled).isEmpty());
        assertTrue(ShowVariants.decode("bad", selected, sources, enabled).isEmpty());
        JSONArray malformed = new JSONArray(json);
        malformed.getJSONObject(1).put("year", "2014");
        assertTrue(ShowVariants.decode(malformed.toString(), selected, sources, enabled).isEmpty());
    }

    @Test public void roundTripNeverIncludesDescriptionsOrAcceptsAmbiguousVariants() {
        Show rich = new Show(other.source, other.url, other.title, "", "Long private text", other.year, "Drama");
        String json = ShowVariants.encode(Arrays.asList(selected, rich));
        assertFalse(json.contains("Long private text"));
        Show ambiguous = ModelTest.show(other.source, "23-y.html");
        String bad = ShowVariants.encode(Arrays.asList(selected, rich, ambiguous));
        assertTrue(ShowVariants.decode(bad, selected, sources, enabled).isEmpty());
    }
}
