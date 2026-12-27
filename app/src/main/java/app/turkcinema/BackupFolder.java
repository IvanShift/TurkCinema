package app.turkcinema;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** A limited document list for TV firmware without a system picker. */
final class BackupFolder {
    private BackupFolder() {}

    static File create(File folder, long time) throws IOException {
        if (folder == null || !folder.isDirectory()) throw new IOException("Storage unavailable");
        File target = new File(folder, "TurkCinema-" + time + ".json");
        if (!target.createNewFile()) throw new IOException("Backup already exists");
        return target;
    }

    static List<File> list(File folder) {
        List<File> results = new ArrayList<>();
        File[] contents = folder == null ? null : folder.listFiles();
        if (contents == null) return results;
        for (File item : contents) {
            if (item.getName().matches("TurkCinema(-[0-9]{13})?\\.json")
                    && !Files.isSymbolicLink(item.toPath()) && item.isFile()) results.add(item);
        }
        results.sort(Comparator.comparing((File f) -> f.getName().equals("TurkCinema.json") ? "" : f.getName())
                .reversed());
        return results;
    }
}
