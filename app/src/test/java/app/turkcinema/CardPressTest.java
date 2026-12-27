package app.turkcinema;

import org.junit.Test;

import static app.turkcinema.CardPress.Action.*;
import static org.junit.Assert.assertEquals;

public class CardPressTest {
    private final CardPress press = new CardPress();

    @Test public void opensExactlyOnceOnRelease() {
        press.down(10, "show", false);
        assertEquals(OPEN, press.up(10, "show", false, 200, 500));
        assertEquals(NONE, press.up(10, "show", false, 200, 500));
    }

    @Test public void heldOkWorksWithAFlagOrOnlyTimestamps() {
        press.down(20, "show", false);
        press.down(20, "show", true);
        press.down(20, "show", false);
        assertEquals(MENU, press.up(20, "show", false, 220, 500));
        press.down(30, "show", false);
        assertEquals(MENU, press.up(30, "show", false, 530, 500));
    }

    @Test public void focusChangesAndCancelledPressesCannotTriggerActions() {
        press.down(20, "one", false);
        press.down(20, "two", true);
        assertEquals(NONE, press.up(20, "two", false, 700, 500));
        press.down(30, "one", false);
        assertEquals(NONE, press.up(30, "one", true, 700, 500));
        press.down(40, "one", false);
        assertEquals(NONE, press.up(41, "one", false, 700, 500));
    }
}
