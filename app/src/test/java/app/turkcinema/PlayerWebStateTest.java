package app.turkcinema;

import org.junit.Test;

import static app.turkcinema.PlayerWebState.Result.*;
import static org.junit.Assert.*;

public class PlayerWebStateTest {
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
