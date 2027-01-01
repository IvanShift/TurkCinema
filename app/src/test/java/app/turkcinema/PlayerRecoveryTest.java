package app.turkcinema;

import app.turkcinema.Models.Details;
import app.turkcinema.Models.Episode;
import app.turkcinema.Models.Show;
import app.turkcinema.Models.Stream;
import org.junit.Test;
import java.util.List;

import static app.turkcinema.PlayerRecovery.Action.*;
import static app.turkcinema.PlayerRecovery.Link.*;
import static org.junit.Assert.*;

public class PlayerRecoveryTest {
    private final PlayerRecovery recovery = new PlayerRecovery();

    @Test public void aLossAndDuplicatesProduceOnlyOneStopAndOneResume() {
        assertEquals(NONE, recovery.signal(ONLINE, false));
        assertEquals(WAIT, recovery.signal(OFFLINE, false));
        assertTrue(recovery.waiting());
        assertEquals(NONE, recovery.signal(OFFLINE, true));
        assertEquals(REOPEN, recovery.signal(ONLINE, false));
        assertFalse(recovery.waiting());
        assertEquals(NONE, recovery.signal(ONLINE, false));
    }

    @Test public void unverifiedWifiCanPlayUnlessAnActualTransportErrorOccurs() {
        assertEquals(NONE, recovery.signal(UNVERIFIED, false));
        assertEquals(WAIT, recovery.signal(UNVERIFIED, true));
        assertEquals(NONE, recovery.signal(UNVERIFIED, false));
        assertEquals(REOPEN, recovery.signal(ONLINE, false));
    }

    @Test public void aFreshRouteCanBeTriedEvenOnTvsWithoutValidation() {
        assertEquals(WAIT, recovery.signal(OFFLINE, false));
        assertEquals(REOPEN, recovery.signal(UNVERIFIED, false));
        assertEquals(WAIT, recovery.signal(UNVERIFIED, true));
        assertEquals(REOPEN, recovery.retry(UNVERIFIED));
        assertEquals(WAIT, recovery.signal(OFFLINE, false));
        assertEquals(NONE, recovery.retry(OFFLINE));
        assertTrue(recovery.waiting());
    }

    @Test public void aDeadProviderOnAnUnverifiedRouteReachesTheFallbackAfterOneManualRetry() {
        assertEquals(WAIT, recovery.signal(UNVERIFIED, true));
        assertEquals(REOPEN, recovery.retry(UNVERIFIED));
        assertEquals(NONE, recovery.signal(UNVERIFIED, true));
        assertFalse(recovery.waiting());
        // A real outage still waits, and a later route gets its own manual retry.
        assertEquals(WAIT, recovery.signal(OFFLINE, false));
        assertEquals(REOPEN, recovery.signal(UNVERIFIED, false));
        assertEquals(WAIT, recovery.signal(UNVERIFIED, true));
    }

    @Test public void stablePlaybackRestoresTheManualRetryOnAnUnverifiedRoute() {
        recovery.signal(UNVERIFIED, true);
        recovery.retry(UNVERIFIED);
        recovery.sample(1000, 5000, true);
        recovery.sample(40000, 44000, true);
        assertEquals(WAIT, recovery.signal(UNVERIFIED, true));
    }

    @Test public void refreshingAnExpiredLinkCannotLoopBeforeStablePlayback() {
        assertTrue(recovery.renew());
        assertFalse(recovery.renew());
        recovery.sample(5000, 123000, true);
        recovery.sample(65000, 123000, true);
        assertFalse(recovery.renew());
        recovery.sample(66000, 123500, true);
        recovery.sample(100000, 158000, true);
        assertTrue(recovery.renew());
        assertFalse(recovery.renew());
    }

    @Test public void manualPauseOrSeekDoesNotRearmTheRetryBudget() {
        assertTrue(recovery.renew());
        recovery.sample(5000, 12000, true);
        recovery.sample(12000, 12000, false);
        recovery.sample(45000, 1800000, true);
        assertFalse(recovery.renew());
    }

    private final Show show = new Show("a", "https://a/1.html", "A", "", "", "", "");
    private final Episode old = episode(2, 3, "old");

    private Episode episode(int season, int number, String token) {
        return new Episode(season, number, "", show.url,
                List.of(new Stream("https://a/" + token, show.url, false, "720p")));
    }

    @Test public void renewalCannotUseTheNewestOrFirstEpisodeInstead() {
        Episode fresh = episode(2, 3, "new");
        Details all = new Details(show, List.of(episode(1, 3, "one"), episode(2, 4, "next"), fresh));
        assertSame(fresh, PlayerRecovery.match(show, old, all));
        assertNull(PlayerRecovery.match(show, old, new Details(show, List.of(episode(2, 4, "next")))));
        assertNull(PlayerRecovery.match(show, old, new Details(show, List.of(old, fresh))));
        Show other = new Show("b", "https://b/1.html", "A", "", "", "", "");
        assertNull(PlayerRecovery.match(show, old, new Details(other, List.of(fresh))));
    }

    @Test public void aStandaloneStreamCannotTurnIntoALabelledSeries() {
        Episode single = Episode.standalone(show.url, old.streams);
        assertNull(PlayerRecovery.match(show, single, new Details(show, List.of(episode(1, 1, "new")))));
        assertSame(single, PlayerRecovery.match(show, single, new Details(show, List.of(single))));
    }
}
