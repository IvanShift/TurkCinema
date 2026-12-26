package app.turkcinema;

import org.junit.Test;

import app.turkcinema.Models.Stream;

import static org.junit.Assert.*;

public class PlayerFramesTest {
    private static final String APPROVED = "https://player.example/watch";

    private Stream approved(String url) {
        return APPROVED.equals(url) ? new Stream(url, "https://source.example/", true, "") : null;
    }

    @Test public void onlyFirstRecognizedPlayerCanLeaveTheHiddenPage() {
        String json = "[null,{},\"https://ad.example/\",\"https://player.example/watch\"]";
        Stream selected = PlayerFrames.select(json, this::approved);
        assertNotNull(selected);
        assertEquals(APPROVED, selected.url);
        assertTrue(selected.web);
        assertNull(PlayerFrames.select("[\"https://ad.example/\"]", this::approved));
    }

    @Test public void noCandidateIsReturnedWhileScriptsAreLoading() {
        for (String value : new String[] {null, "", "null", "[]", "[", "{}", "false"}) {
            assertNull(PlayerFrames.select(value, this::approved));
        }
    }

    @Test public void excessivelyLargeUntrustedResponsesAreRejected() {
        StringBuilder payload = new StringBuilder("[\"https://player.example/watch\",\"");
        for (int i = 0; i < 70_000; i++) payload.append('a');
        assertNull(PlayerFrames.select(payload.append("\"]").toString(), this::approved));
    }
}
