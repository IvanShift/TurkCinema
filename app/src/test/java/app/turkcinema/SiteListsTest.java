package app.turkcinema;

import app.turkcinema.sources.Sources;
import java.io.File;
import java.nio.file.Files;
import java.util.Map;
import java.util.Set;
import okhttp3.OkHttpClient;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.*;

public final class SiteListsTest {
    private static final String TUROK = "turoktv.com", TUR = "turserial.ru";

    private static SiteLists lists(String fields) throws JSONException {
        return SiteLists.parse("{\"format\":1," + fields + "}");
    }

    @Test public void thePublishedFileIsValidAndLosesNoEntry() throws Exception {
        File file = new File("../lists/sites.json");
        String json = Files.readString(file.toPath());
        JSONObject root = new JSONObject(json);
        SiteLists lists = SiteLists.parse(json);
        assertEquals(root.getJSONObject("addresses").length(), lists.addresses.size());
        assertEquals(root.getJSONArray("adNetworks").length(), lists.networks.size());
        assertEquals(root.getJSONArray("adEndpoints").length(), lists.endpoints.size());
        assertEquals(root.getJSONArray("pageBanners").length(), lists.banners.size());
        // A host of another site, or one host for two sites, is ignored by the registry.
        Sources sources = new Sources(new OkHttpClient(), lists.routes(Map.of()));
        lists.addresses.forEach((site, host) -> assertEquals(host, sources.address(site)));
    }

    @Test public void badEntriesAreSkippedOneByOne() throws Exception {
        SiteLists lists = lists("""
                "addresses":{"turoktv.com":"turok.example.org","unknown.com":"a.example.org",
                  "turserial.ru":"http://plain.example.org","turkishtv.cc":"192.168.0.1","ruturkserial.net":7},
                "adNetworks":["ads.example.org","https://ads.example.org","ru","localhost",5],
                "adEndpoints":["ads.example.org/vast/main.xml","ads.example.org","ads.example.org/","/vast",
                  "ads.example.org/a?b=c"],
                "pageBanners":["count.example.org","www.count.example.org","www.ru","Count.example.org/x"]""");
        assertEquals(Map.of(TUROK, "turok.example.org"), lists.addresses);
        assertEquals(Set.of("ads.example.org"), lists.networks);
        assertEquals(Set.of("ads.example.org/vast/main.xml"), lists.endpoints);
        assertEquals(Set.of("count.example.org", "www.count.example.org"), lists.banners);
    }

    @Test public void missingSectionsAreEmptyAndOtherFormatsAreRefused() throws Exception {
        assertTrue(SiteLists.parse("{\"format\":1}").addresses.isEmpty());
        for (String invalid : new String[] {"", "[]", "{}", "{\"format\":2}", "<html>"})
            assertThrows(invalid, JSONException.class, () -> SiteLists.parse(invalid));
    }

    @Test public void theViewersAddressWinsOverThePublishedOne() throws Exception {
        SiteLists lists = lists("\"addresses\":{\"turoktv.com\":\"new.example.org\",\"turserial.ru\":\"tur.example.org\"}");
        assertEquals("new.example.org", lists.standard(TUROK));
        assertEquals("turkishtv.cc", lists.standard("turkishtv.cc"));
        assertEquals(lists.addresses, lists.routes(Map.of()));
        assertEquals(Map.of(TUROK, "own.example.org", TUR, "tur.example.org"),
                lists.routes(Map.of(TUROK, "own.example.org")));
        // The same host cannot serve two sites. Dropping the published pair keeps the explicit one working.
        assertEquals(Map.of(TUROK, "tur.example.org"), lists.routes(Map.of(TUROK, "tur.example.org")));
        // Returning to the original domain is also a choice.
        assertEquals(TUROK, lists.routes(Map.of(TUROK, TUROK)).get(TUROK));
    }
}
