package app.turkcinema;

import app.turkcinema.Models.Show;
import app.turkcinema.sources.Sources;
import okhttp3.OkHttpClient;
import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.*;

public class PosterSizesTest {
    private static final String RU = "ruturkserial.net", TUR = "turserial.ru";
    private final OkHttpClient offline = new OkHttpClient.Builder().addInterceptor(chain -> {
        throw new AssertionError("A layout lookup requested an image");
    }).build();
    private final Sources sources = new Sources(offline);
    private final PosterSizes sizes = new PosterSizes();

    private static Show show(String source, String image) {
        String poster = image == null || image.isEmpty() ? image : "https://img." + source + "/" + image;
        return new Show(source, "https://" + source + "/1.html", "Show", poster, "", "", "");
    }

    private void measure(Show item, int width, int height) {
        sizes.record(sources.address(item.source), sources.posterUrl(item), width, height);
    }

    @Test public void coldHintsWorkBeforeAnyImageAndForMissingPosters() {
        assertFalse(sizes.wide(sources, null));
        assertFalse(sizes.wide(sources, show("unknown.tv", "a.jpg")));
        assertFalse(sizes.wide(sources, show(TUR, "a.jpg")));
        assertTrue(sizes.wide(sources, show(RU, "a.jpg")));
        assertTrue(sizes.wide(sources, show(RU, "")));
        assertTrue(sizes.wide(sources, show(RU, null)));
    }

    @Test public void exactUrlWinsAndChangedImageReplacesThePreviousDimensions() {
        Show first = show(RU, "a.jpg?v=1");
        measure(first, 400, 600);
        assertFalse(sizes.wide(sources, first));
        assertTrue(sizes.wide(sources, show(RU, "a.jpg?v=2")));
        measure(first, 400, 400);
        assertFalse(sizes.wide(sources, first));
        measure(first, 1600, 900);
        assertTrue(sizes.wide(sources, first));
    }

    @Test public void brokenDimensionsAndMissingUrlsCannotChangeMeasurementsOrTeachTheSource() {
        Show first = show(TUR, "one.jpg");
        measure(first, 800, 400);
        measure(first, -1, 400);
        measure(show(TUR, "two.jpg"), 400, 0);
        measure(show(TUR, "three.jpg"), 400, -1);
        sizes.record(TUR, "", 800, 400);
        sizes.record(TUR, null, 800, 400);
        assertTrue(sizes.wide(sources, first));
        assertFalse(sizes.wide(sources, show(TUR, "unseen.jpg")));
    }

    @Test public void distinctVotesTeachANormallyPortraitAdapterWithoutOverrulingExactImages() {
        Show a = show(TUR, "a.jpg"), b = show(TUR, "b.jpg"), c = show(TUR, "c.jpg");
        Show next = show(TUR, "");
        for (int i = 0; i < 5; i++) measure(a, 800, 400);
        measure(b, 800, 400);
        assertFalse(sizes.wide(sources, next));
        measure(c, 400, 600);
        assertTrue(sizes.wide(sources, next));
        assertFalse(sizes.wide(sources, c));
        assertFalse(sizes.wide(sources, show("turoktv.com", "a.jpg")));
        measure(b, 400, 600);
        assertFalse(sizes.wide(sources, next));
    }

    @Test public void learnedPortraitOverridesTheWideHintAndTiesReturnToTheHint() {
        for (int i = 0; i < 3; i++) measure(show(RU, i + ".jpg"), 300, 500);
        assertFalse(sizes.wide(sources, show(RU, "next.jpg")));
        for (int i = 3; i < 6; i++) measure(show(RU, i + ".jpg"), 500, 300);
        assertTrue(sizes.wide(sources, show(RU, "next.jpg")));
    }

    @Test public void movingTheSiteUsesItsNewImageUrlsAndStartsANewSetOfVotes() {
        Sources moved = new Sources(offline, Map.of(RU, "newhost.tv"));
        Show a = show(RU, "0.jpg");
        for (int i = 0; i < 3; i++) measure(show(RU, i + ".jpg"), 300, 500);
        assertFalse(sizes.wide(sources, a));
        assertTrue(sizes.wide(moved, a));
        sizes.record("newhost.tv", "https://img.newhost.tv/0.jpg", 300, 500);
        assertFalse(sizes.wide(moved, a));
        assertTrue(sizes.wide(moved, show(RU, "next.jpg")));
        assertFalse(sizes.wide(sources, show(RU, "next.jpg")));
    }

    @Test public void reopeningKeepsBothKindsOfEvidenceWithoutSavingSignedLinks() {
        Show signed = show(TUR, "private.jpg?signature=secret");
        measure(signed, 400, 600);
        measure(show(TUR, "b.jpg"), 800, 400);
        measure(show(TUR, "c.jpg"), 800, 400);
        String saved = sizes.encode();
        assertFalse(saved.contains("private.jpg"));
        assertFalse(saved.contains("secret"));
        PosterSizes restored = PosterSizes.restore(saved);
        assertTrue(restored.wide(sources, show(TUR, "next.jpg")));
        assertFalse(restored.wide(sources, signed));
        assertTrue(restored.wide(sources, show(TUR, "private.jpg?signature=other")));
    }

    @Test public void malformedCacheFallsBackAndCanBeRepopulated() {
        for (String data : new String[]{null, "", "[", "{}", "[null,[],42]"}) {
            PosterSizes restored = PosterSizes.restore(data);
            Show first = show(RU, "a.jpg");
            assertTrue(restored.wide(sources, first));
            restored.record(RU, first.poster, 400, 600);
            assertFalse(restored.wide(sources, first));
        }
    }

    @Test public void evictionRemovesTheOldestExactMeasurementsAndTheirVotesAcrossRestart() {
        for (int i = 0; i < 3; i++) measure(show(RU, i + ".jpg"), 300, 500);
        assertFalse(sizes.wide(sources, show(RU, "0.jpg")));
        for (int i = 0; i < 1024; i++) measure(show(TUR, i + ".jpg"), 300, 500);
        Show last = show(TUR, "last.jpg");
        measure(last, 500, 300);
        for (PosterSizes cache : new PosterSizes[]{sizes, PosterSizes.restore(sizes.encode())}) {
            assertTrue(cache.wide(sources, show(RU, "0.jpg")));
            assertTrue(cache.wide(sources, show(RU, "next.jpg")));
            assertTrue(cache.wide(sources, last));
            assertFalse(cache.wide(sources, show(TUR, "next.jpg")));
        }
    }
}
