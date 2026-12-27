package app.turkcinema;

import app.turkcinema.Models.Show;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

/** Different provider metadata should not produce a duplicate card or silently merge remakes. */
public class GroupingPolicyTest {
    private static Show item(String site, String title, String year) {
        return item(site, title, year, "");
    }

    private static Show item(String site, String title, String year, String original) {
        return new Show(site, "https://" + site + "/22-card.html", title, "", "", year, "", original, "");
    }

    private static ShowGroups group(Show... shows) {
        return ShowGroups.of(Arrays.asList(shows), Collections.emptyList(), Collections.emptyList(), null);
    }

    @Test public void categoryYearsNeverOverrideAUniquePremiereWhenTheTitleIsDistinctive() {
        Show plain = item("turoktv.com", "Северный ветер", "");
        Show category = item("ruturkserial.net", "Северный Ветер", "2025");
        Show premiere = item("turkishtv.cc", "Северный ветер", "2022");
        Show same = item("turserial.ru", "Северный ветер [1 — 144 серия]", "2022 - 2026");
        ShowGroups groups = group(plain, category, premiere, same, same);
        assertEquals(1, groups.posters().size());
        assertEquals(4, groups.siteCount(plain));
        assertEquals(Arrays.asList(plain, category, premiere, same), groups.variants(same));
        Show remake = item("turserial.ru", "Северный ветер", "2006");
        ShowGroups ambiguous = group(plain, category, premiere, remake);
        assertEquals(1, ambiguous.siteCount(plain));
        assertEquals(1, ambiguous.siteCount(remake));
        assertEquals(2, group(category, remake).posters().size());
    }

    @Test public void titleFormattingAndLabelledNumbersAreSeparateFromSequels() {
        Show a = item("a.test", "Вишня и мёд (2024)", "");
        Show b = item("b.test", "Вишня & мед [12 серия]", "2024");
        Show c = item("c.test", "Вишня и мед 3 сезон 12 серия на русском языке", "2024");
        Show d = item("d.test", "Вишня и мёд 2", "2024");
        assertEquals(Arrays.asList(a, d), group(a,b,c,d).posters());
        assertEquals(2, group(a, item("d.test", "Вишня и мёд (2020)", "")).posters().size());
        assertEquals(2, group(a, item("d.test", "Вишня и мёд (финал)", "2024")).posters().size());
    }

    @Test public void writtenNumbersAndDigitsCanMatchWithoutDroppingASequelNumber() {
        Show a = item("a.test", "Ещё семнадцать", "");
        Show b = item("b.test", "Еще 17", "2026");
        Show c = item("c.test", "Ещё шестнадцать", "2026");
        assertEquals(Arrays.asList(a,c), group(a,b,c).posters());
        assertEquals(2, group(item("a.test", "Между", "2026"), item("b.test", "Между 2", "2026")).posters().size());
    }

    @Test public void shortTitlesNeedCorroborationWhenOneSourceDoesNotListTheYear() {
        Show a = item("a.test", "Заря", "");
        Show b = item("b.test", "Заря", "2026");
        Show c = item("c.test", "Заря", "2026");
        assertEquals(2, group(a,b).posters().size());
        assertEquals(3, group(a,b,c).siteCount(a));
        assertEquals(3, group(a,b,item("d.test","Заря", "2006")).posters().size());
    }

    @Test public void disabledFavoritesCannotStandInForMissingActiveSites() {
        Show a = item("a.test", "Same show", "2026");
        Show c = item("c.test", "Same show", "2026");
        ShowGroups snapshot = group(a, c);
        assertTrue(snapshot.covers(a, Set.of(a.source, c.source)));
        assertTrue(snapshot.covers(a, Set.of(a.source)));
        assertFalse(snapshot.covers(a, Set.of(a.source, "b.test")));
    }

    @Test public void originalTitlesCanResolveTranslatedNamesAndRejectDifferentShows() {
        Show a = item("a.test", "Иная жизнь", "2026", "Başka Hayat");
        Show b = item("b.test", "Жизнь других", "2026", "Baska Hayat");
        Show different = item("c.test", "Иная жизнь", "2026", "Küçük Şehir");
        assertEquals(1, group(a,b).posters().size());
        Show unknown = item("d.test", "Иная жизнь", "2026");
        assertEquals(3, group(unknown, b, a).siteCount(unknown));
        assertEquals(2, group(a,different).posters().size());
        assertEquals(2, group(a, item("b.test", "Жизнь других 2", "2026", "Başka Hayat")).posters().size());
        assertTrue(ShowVariants.encode(Arrays.asList(a,b)).contains("Başka Hayat"));
    }
}
