package app.turkcinema;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import org.json.JSONObject;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Collections;

import static org.junit.Assert.*;

public class PlayerSessionTest {
    private final PlayerSession.Handoff handoff = new PlayerSession.Handoff();
    private final Show show = new Show("test", "https://test.example/title", "Title", "", "", "", "");
    private final Episode episode = new Episode(1, 1, "", "", Collections.emptyList());
    private final Details details = new Details(show, Collections.nCopies(5_000, episode));

    @Test public void firstConsumerGetsTheOriginalEpisodeListBeforeAnyDiskWork() {
        String id = handoff.offer(details);
        assertSame(details, handoff.take(id));
        assertNull(handoff.take(id));
        assertTrue(handoff.accepts(id));
    }

    @Test public void lateRequestCannotConsumeOrRestoreTheNewerSession() {
        String old = handoff.offer(details);
        Details newer = new Details(show, Collections.singletonList(episode));
        String current = handoff.offer(newer);
        assertNotEquals(old, current);
        assertFalse(handoff.accepts(old));
        assertNull(handoff.take(old));
        assertSame(newer, handoff.take(current));
    }

    @Test public void freshProcessAllowsSavedStateLookupButRejectsMissingIds() {
        String saved = handoff.offer(details);
        PlayerSession.Handoff restored = new PlayerSession.Handoff();
        assertFalse(restored.accepts(null));
        assertFalse(restored.accepts(""));
        assertTrue(restored.accepts(saved));
        assertNull(restored.take(saved));
    }

    @Test public void diskEntryMustBelongToTheRequestedIntentAfterProcessDeath() throws Exception {
        Details saved = new Details(show, Collections.singletonList(episode));
        byte[] bytes = new JSONObject().put("session", "current").put("details", saved.toJson())
                .toString().getBytes(StandardCharsets.UTF_8);
        assertNull(PlayerSession.restore("older", bytes));
        assertEquals("Title", PlayerSession.restore("current", bytes).show.title);
    }
}
