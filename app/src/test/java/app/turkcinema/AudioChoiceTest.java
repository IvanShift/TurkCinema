package app.turkcinema;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class AudioChoiceTest {
    @Test public void selectsByLanguageAndStudioEvenWhenTrackOrderChanges() {
        String first = AudioChoice.key("ru", "Studio 1");
        String second = AudioChoice.key("ru", "Studio 2");
        assertEquals(2, AudioChoice.find(Arrays.asList(second, first), AudioChoice.key("RU", " Studio 1 ")));
        assertEquals(0, AudioChoice.find(Arrays.asList(first, second), AudioChoice.key("tr", "Studio 1")));
    }

    @Test public void ambiguousMissingAndUntrustedLabelsStayAutomatic() {
        String ru = AudioChoice.key("ru", null);
        assertEquals(0, AudioChoice.find(Arrays.asList(ru, ru), ru));
        assertEquals("", AudioChoice.key("und", null));
        assertEquals("", AudioChoice.key(null, "https://video.example/track"));
        assertEquals(0, AudioChoice.find(Arrays.asList(ru, ""), ""));
    }
}
