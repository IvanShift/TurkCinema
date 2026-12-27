package app.turkcinema;

import app.turkcinema.Models.Show;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.*;

public class SimpleModeTest {
    private static final List<Show> NONE = Collections.emptyList();
    private final Show a = show("one.test", "2024");
    private final Show b = show("two.test", "2024");
    private final Set<String> both = Set.of(a.source, b.source);

    private Show show(String site, String year) {
        return new Show(site, "https://" + site + "/1-series.html", "Another show", "", "", year, "");
    }

    @Test public void doesNotReplaceThePersonalHomeLayout() {
        HomeLayout saved = HomeLayout.read("HISTORY,classic,FAVORITES,NEW,-CONTINUE");
        String before = saved.encode();
        HomeLayout simple = SimpleMode.layout(true, saved);
        assertEquals(Arrays.asList(HomeLayout.Row.CONTINUE, HomeLayout.Row.NEW, HomeLayout.Row.FAVORITES),
                simple.visible());
        assertEquals(HomeLayout.Start.FIRST, simple.start);
        assertSame(saved, SimpleMode.layout(false, saved));
        assertEquals(before, saved.encode());
    }

    @Test public void keepsThePreviouslyWatchedSiteEvenWhenTheFocusedPosterChanged() {
        ShowGroups group = ShowGroups.of(Arrays.asList(a, b), List.of(b), List.of(a), a);
        assertSame(b, SimpleMode.source(group, a, both));
    }

    @Test public void prefersTheFavoriteAndThenTheVisibleCardForVerifiedGroups() {
        ShowGroups group = ShowGroups.of(Arrays.asList(a, b), NONE, List.of(b), a);
        assertSame(b, SimpleMode.source(group, a, both));
        group = ShowGroups.of(Arrays.asList(a, b), NONE, NONE, b);
        assertSame(b, SimpleMode.source(group, b, both));
    }

    @Test public void asksBeforeSwitchingFromADisabledSiteOrMatchingAnUnknownYear() {
        ShowGroups group = ShowGroups.of(Arrays.asList(a, b), List.of(b), NONE, a);
        assertNull(SimpleMode.source(group, a, Set.of(a.source)));
        Show unverified = show(b.source, "");
        group = ShowGroups.of(Arrays.asList(a, unverified), NONE, NONE, a);
        assertNull(SimpleMode.source(group, a, both));
    }

    @Test public void enlargesSmallLabelsWithoutUpscalingDisplayHeadings() {
        assertEquals(17f, SimpleMode.font(14), 0.1f);
        assertEquals(18f, SimpleMode.font(15), 0.1f);
        assertEquals(32f, SimpleMode.font(32), 0.1f);
    }
}
