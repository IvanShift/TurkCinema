package app.turkcinema;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class BackupFolderTest {
    @Test public void offersOnlyRecognizedDocumentsAndNeverOverwritesAnExport() throws IOException {
        File folder = Files.createTempDirectory("cinema-backups").toFile();
        File first = BackupFolder.create(folder, 1700000000000L);
        Files.write(first.toPath(), "existing".getBytes());
        File next = BackupFolder.create(folder, 1700000005000L);
        assertThrows(IOException.class, () -> BackupFolder.create(folder, 1700000000000L));
        assertEquals("existing", new String(Files.readAllBytes(first.toPath())));
        Files.write(new File(folder, "unrelated.json").toPath(), "other".getBytes());
        File portable = new File(folder, "TurkCinema.json");
        Files.write(portable.toPath(), "transfer".getBytes());
        assertEquals(Arrays.asList(next, first, portable), BackupFolder.list(folder));
    }

    @Test public void missingStorageCannotWriteToWorkingDirectory() {
        assertEquals(Collections.emptyList(), BackupFolder.list(null));
        assertThrows(IOException.class, () -> BackupFolder.create(null, 1700000000000L));
    }
}
