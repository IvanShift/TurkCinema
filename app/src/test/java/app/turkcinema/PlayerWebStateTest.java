package app.turkcinema;

import org.junit.Test;

import static app.turkcinema.PlayerWebState.Result.*;
import static org.junit.Assert.*;

public class PlayerWebStateTest {
    @Test public void aPlayerWhoseClockAdvancedDuringTheAdDoesNotSeekBackIntoIt() {
        PlayerWebState state = new PlayerWebState(0);
        assertEquals(SAMPLE, state.read("[413,3100,true,false,false,4]"));
        assertEquals(AD, state.read("[\"ad\"]"));
        assertEquals(SAMPLE, state.read("[433,3100,true,false,false,4]"));
        assertEquals(433_000, state.position);
    }

    @Test public void midrollTransitionCannotEraseAnExistingEpisodeOrAdvanceThePlaylist() {
        PlayerWebState state = new PlayerWebState(0);
        assertEquals(SAMPLE, state.read("[413,3100,true,false,false,4]"));
        assertTrue(state.started(true));
        assertEquals(AD, state.read("[\"ad\"]"));
        assertEquals(WAIT, state.read("[0,0,false,false,false,1]"));
        assertEquals(WAIT, state.read("[15,15,false,true,false,4]"));
        assertEquals(413_000, state.position);
        assertFalse(state.ended);
        assertEquals(SEEK, state.read("[0,3100,true,false,false,4]"));
        assertEquals(SAMPLE, state.read("[413.4,3100,true,false,false,4]"));
        assertEquals(413_400, state.position);
        assertEquals(SAMPLE, state.read("[3100,3100,false,true,false,4]"));
        assertTrue(state.ended);
    }

    @Test public void aPausedInitialPlayerCannotAcceptTheEndOfAnEarlierClip() {
        PlayerWebState state = new PlayerWebState(0);
        assertEquals(WAIT, state.read("[30,30,false,true,false,4]"));
        assertFalse(state.ended);
        assertEquals(SAMPLE, state.read("[0,3100,false,false,false,2]"));
        assertTrue(state.started(false));
    }

    @Test public void initialMetadataDoesNotCountAsRunningPlayback() {
        PlayerWebState state = new PlayerWebState(0);
        assertEquals(NESTED, state.read("[\"nested\"]"));
        assertEquals(POSTER, state.read("[\"poster\"]"));
        assertEquals(SAMPLE, state.read("[0,3100,false,false,false,1]"));
        assertFalse(state.started(true));
        assertTrue(state.started(false));
        assertEquals(SAMPLE, state.read("[0,3100,true,false,false,3]"));
        assertFalse(state.started(true));
        assertEquals(SAMPLE, state.read("[0.5,3100,true,false,false,4]"));
        assertTrue(state.started(true));
    }
    @Test public void adDoesNotConsumeResumeBudgetOrReplaceBookmark() {
        PlayerWebState state = new PlayerWebState(68_000);
        assertEquals(SEEK, state.read("[0,3200,true,false,false]"));
        for (int i = 0; i < 90; i++) assertEquals(AD, state.read("[\"ad\"]"));
        assertEquals(68_000, state.position);
        assertFalse(state.ended);
        assertEquals(WAIT, state.read("[\"error\"]"));
        assertEquals(WAIT, state.read("[30,30,false,true,false]"));
        assertEquals(SEEK, state.read("[0,3200,true,false,false]"));
        assertEquals(SAMPLE, state.read("[68,3200,true,false,false]"));
    }

    @Test public void aTransientMediaErrorCanRecoverButPersistentErrorsFail() {
        PlayerWebState state = new PlayerWebState(0);
        assertEquals(WAIT, state.read("[\"error\"]"));
        assertEquals(SAMPLE, state.read("[2,3100,true,false,false]"));
        for (int i = 0; i < 5; i++) assertEquals(WAIT, state.read("[\"error\"]"));
        assertEquals(ERROR, state.read("[\"error\"]"));
        assertEquals(2000, state.position);
    }

    @Test public void adEndingCannotTriggerNextEpisode() {
        PlayerWebState state = new PlayerWebState(0);
        assertEquals(AD, state.read("[\"ad\"]"));
        assertEquals(WAIT, state.read("[15,15,false,true,false]"));
        assertFalse(state.ended);
        assertEquals(SAMPLE, state.read("[0,3100,true,false,false]"));
        assertEquals(SAMPLE, state.read("[3100,3100,false,true,false]"));
        assertTrue(state.ended);
    }

    @Test public void resumeSurvivesNullDurationAndIsNotSavedUntilSeekCompletes() {
        PlayerWebState state = new PlayerWebState(42_000);
        assertEquals(WAIT, state.read("[0,null,false,false,false]"));
        assertEquals(WAIT, state.read("[0,0,true,false,false]"));
        assertEquals(SEEK, state.read("[0,3200,true,false,false]"));
        assertEquals(42_000, state.position);
        assertEquals(WAIT, state.read("[0,3200,true,false,false]"));
        assertEquals(WAIT, state.read("[42,3200,true,false,true]"));
        assertEquals(SAMPLE, state.read("[42.25,3200,true,false,false]"));
        assertEquals(42_250, state.position);
        assertEquals(3_200_000, state.duration);
        assertTrue(state.playing);
        assertFalse(state.ended);
        assertEquals(SAMPLE, state.read("[0,3200,false,false,false]"));
        assertEquals(0, state.position);
    }

    @Test public void failedSeekDoesNotOverwriteTheSavedPositionWithZero() {
        PlayerWebState state = new PlayerWebState(900);
        assertEquals(SEEK, state.read("[0,120,false,false,false]"));
        PlayerWebState.Result result = WAIT;
        for (int i = 0; i < 80 && result == WAIT; i++) result = state.read("[0,120,false,false,false]");
        assertEquals(ERROR, result);
        assertEquals(900, state.position);
    }

    @Test public void alreadyRestoredOrNewVideoDoesNotSeekBack() {
        PlayerWebState state = new PlayerWebState(10_000);
        assertEquals(SAMPLE, state.read("[10.1,120,false,false,false]"));
        assertEquals(10_100, state.position);
        assertEquals(SAMPLE, state.read("[120,120,false,true,false]"));
        assertTrue(state.ended);
        PlayerWebState fresh = new PlayerWebState(0);
        assertEquals(SAMPLE, fresh.read("[0,null,true,false,false]"));
    }

    @Test public void missingPagesWithSuccessfulHttpStatusReturnErrorsOnlyWhenVideoIsAbsent() {
        PlayerWebState state = new PlayerWebState(0);
        assertEquals(ERROR, state.read("[\"page\",\"\",\"Извините, но данной страницы не существует\"]"));
        assertEquals(ERROR, state.read("[\"page\",\"\",\"Video\\nИзвините, но данной страницы не существует\"]"));
        assertEquals(ERROR, state.read("[\"page\",\"404 Not Found\",\"nginx\"]"));
        assertEquals(ERROR, state.read("[\"page\",\"\",\" 404 not found\\nnginx\"]"));
        assertEquals(WAIT, state.read("[\"page\",\"Series 404\",\"Play episode 404\"]"));
        assertEquals(WAIT, state.read("[\"page\",\"\",\"Loading…\"]"));
        assertEquals(WAIT, state.read(null));
        assertEquals(WAIT, state.read("not a JS result"));
        assertEquals(SAMPLE, state.read("[404,5000,true,false,false]"));
    }
}
