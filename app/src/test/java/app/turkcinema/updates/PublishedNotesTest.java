package app.turkcinema.updates;

import app.turkcinema.BuildConfig;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.assertFalse;

/** Guard the exact Markdown file shared by GitHub Releases and the installed TV app. */
public class PublishedNotesTest {
    @Test public void currentReleaseIncludesBothInterfaceLanguages() throws Exception {
        File source = new File("../docs/releases/v" + BuildConfig.VERSION_NAME + ".md");
        ReleaseNotes notes = ReleaseNotes.parse(new String(Files.readAllBytes(source.toPath()), StandardCharsets.UTF_8));
        assertFalse("Missing Russian release notes", notes.text("ru").isEmpty());
        assertFalse("Missing English release notes", notes.text("en").isEmpty());
    }
}
