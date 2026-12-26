package app.turkcinema.updates;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.*;

public class ReleaseNotesTest {
    @Test public void sectionsHaveIndependentBoundariesInEitherOrder() {
        ReleaseNotes notes = ReleaseNotes.parse("""
                # Version 0.3
                ## English
                - A faster player
                ### Controls
                - New shortcuts
                ## Credits
                - Not part of the notes
                ## Русский
                - Быстрый плеер
                # Links
                - Not part of the notes
                """);
        assertEquals("• A faster player\n• New shortcuts", notes.text("en"));
        assertEquals("• Быстрый плеер", notes.text("ru"));
        assertEquals("", notes.text("fr"));
        assertEquals("", notes.text(null));
    }

    @Test public void neverUsesTheOtherLanguageOrUnlabelledLegacyText() {
        ReleaseNotes notes = ReleaseNotes.parse("## Русский\r\n- Новинки\r\n");
        assertEquals("• Новинки", notes.text("ru"));
        assertEquals("", notes.text("en"));
        for (String data : new String[]{null, "", "- Old version", "## English\n", "### Русский\n- Не тот заголовок",
                "## English (preview)\n- Not exact", "# English\n- Wrong level", "## Русский\n## English\n"}) {
            assertEquals("", ReleaseNotes.parse(data).text("en"));
            assertEquals("", ReleaseNotes.parse(data).text("ru"));
        }
    }

    @Test public void keepsLabelsAndFormattingAsPlainTextWithNoUrlsOrComments() {
        ReleaseNotes notes = ReleaseNotes.parse("""
                ## Русский
                - **Новое** в [каталоге](https://example.org/catalog) <!-- внутренний текст -->
                * <b>Кнопка</b> _OK_ и ~~~
                + \u0060Настройки\u0060
                - https://example.org/private
                <!--
                ## English
                - Hidden
                -->
                - Исправления
                ## English
                - Updated *player* https://example.org
                - <https://example.org/files>
                - www.example.org
                """);
        assertEquals("• Новое в каталоге\n• Кнопка OK и ~~~\n• Настройки\n• Исправления", notes.text("ru"));
        assertEquals("• Updated player", notes.text("en"));
    }

    @Test public void ignoresFakeHeadingsInFencesAndUnclosedComments() {
        ReleaseNotes notes = ReleaseNotes.parse("""
                ~~~
                ## English
                - Fake heading
                ~~~
                ## Русский
                - Первая строка
                <!-- unclosed
                ## English
                - Hidden
                """);
        assertEquals("• Первая строка", notes.text("ru"));
        assertEquals("", notes.text("en"));
    }

    @Test public void dropsBareWebAddressesWithoutChangingVersionNumbersOrMetadata() {
        ReleaseNotes notes = ReleaseNotes.parse("""
                ## English
                - Metadata: version 0.3.2
                - More at example.org/news
                - [Player guide](https://example.org/wiki/Player_(TV))
                """);
        assertEquals("• Metadata: version 0.3.2\n• More at\n• Player guide", notes.text("en"));
    }

    @Test public void limitsDisplayPerLanguageWithoutSplittingSurrogatePairs() {
        String huge = "🎬".repeat(8000);
        ReleaseNotes notes = ReleaseNotes.parse("## English\n- " + huge + "\n## Русский\n- Новое");
        String text = notes.text("en");
        assertTrue(text.startsWith("• 🎬"));
        assertTrue(text.length() <= 6000);
        assertTrue(text.endsWith("…"));
        assertFalse(Character.isHighSurrogate(text.charAt(text.length() - 2)));
        assertEquals("• Новое", notes.text("ru"));
    }

    @Test public void releaseOnlyReadsNotesFromAStringBody() throws Exception {
        JSONObject json = new JSONObject("""
                {"tag_name":"v0.3","draft":false,"prerelease":false,"assets":[
                    {"name":"TurkCinema-0.3.apk","state":"uploaded","size":42,
                     "digest":"sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                     "browser_download_url":"https://github.com/IvanShift/TurkCinema/releases/download/v0.3/TurkCinema-0.3.apk"}
                ]}""");
        for (Object value : new Object[]{null, JSONObject.NULL, 42, new JSONObject().put("en", "## English\n- Fake")}) {
            json.put("body", value);
            Release release = Release.parse(json.toString(), "0.2");
            assertNotNull(release);
            assertEquals("", release.notes.text("en"));
        }
        json.put("body", "## English\n- Update\n## Русский\n- Обновление");
        Release release = Release.parse(json.toString(), "0.2");
        assertEquals("• Update", release.notes.text("en"));
        assertEquals("• Обновление", release.notes.text("ru"));
    }
}
