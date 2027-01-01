package app.turkcinema;

import okhttp3.CacheControl;
import okhttp3.Headers;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.Date;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** Worker-only private cache. Each file contains expiry, length and the original encoded image. */
final class PosterDisk {
    static final int MAX_IMAGE = 4 << 20;
    private static final int HEADER = Long.BYTES + Integer.BYTES;
    private static final long MAX_AGE = TimeUnit.DAYS.toMillis(30);

    static final class Entry {
        final byte[] bytes;
        final long expires;

        Entry(byte[] bytes, long expires) {
            this.bytes = bytes;
            this.expires = expires;
        }
    }

    private final File directory;
    private final Supplier<Set<String>> favorites;
    private long limit, used = -1;

    PosterDisk(File directory, long limit, Supplier<Set<String>> favorites) {
        this.directory = directory;
        this.limit = limit;
        this.favorites = favorites;
    }

    // Do not persist signed URLs, query strings or response headers.
    static String name(String key) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest) + ".img";
        } catch (NoSuchAlgorithmException unavailable) {
            throw new AssertionError(unavailable);
        }
    }

    /** This cache never serves stale entries. A response requiring validation is fetched again. */
    static long expires(Headers headers, long now) {
        CacheControl control = CacheControl.parse(headers);
        if (control.noCache() || control.noStore()) return 0;
        for (String vary : headers.values("Vary")) {
            for (String field : vary.split(",")) {
                // The poster client always requests the same image formats and transport encoding.
                String header = field.trim();
                if (!"Accept-Encoding".equalsIgnoreCase(header) && !"Accept".equalsIgnoreCase(header)) return 0;
            }
        }
        Date date = headers.getDate("Date");
        long served = date == null ? now : Math.min(now, date.getTime());
        long age = now - served;
        String ageHeader = headers.get("Age");
        if (ageHeader != null) {
            try {
                age = Math.max(age, TimeUnit.SECONDS.toMillis(Long.parseLong(ageHeader)));
            } catch (NumberFormatException invalid) { return 0; }
        }
        long lifetime = MAX_AGE;
        if (control.maxAgeSeconds() >= 0) {
            lifetime = TimeUnit.SECONDS.toMillis(control.maxAgeSeconds());
        } else if (headers.get("Expires") != null) {
            Date expiry = headers.getDate("Expires");
            if (expiry == null) return 0;
            lifetime = expiry.getTime() - served;
        } else if (control.mustRevalidate()) return 0;
        // Age is time already spent in the upstream cache, not time on this device.
        return lifetime > age ? now + Math.min(MAX_AGE, lifetime - age) : 0;
    }

    synchronized Entry get(String key, long now) {
        File target = new File(directory, name(key));
        if (!target.isFile()) return null;
        try (DataInputStream input = new DataInputStream(new FileInputStream(target))) {
            long expires = input.readLong();
            int length = input.readInt();
            // A TV can start with its clock years behind. Keep the file until the time is synchronized.
            if (expires > now + MAX_AGE) return null;
            if (expires > now && length > 0 && length <= MAX_IMAGE
                    && target.length() == HEADER + length) {
                byte[] bytes = new byte[length];
                input.readFully(bytes);
                target.setLastModified(now);
                return new Entry(bytes, expires);
            }
        } catch (IOException ignored) { /* Truncated files are cache misses. */ }
        remove(target);
        return null;
    }

    synchronized void put(String key, byte[] bytes, long expires, long now) {
        if (expires <= now || bytes.length == 0 || bytes.length > MAX_IMAGE
                || bytes.length + HEADER > limit) return;
        if (!directory.isDirectory() && !directory.mkdirs()) return;
        if (used < 0) bytes();
        File target = new File(directory, name(key));
        File temp = new File(directory, "pending.tmp");
        long old = target.length();
        try {
            try (DataOutputStream out = new DataOutputStream(new FileOutputStream(temp))) {
                out.writeLong(expires);
                out.writeInt(bytes.length);
                out.write(bytes);
            }
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
            target.setLastModified(now);
            used += HEADER + bytes.length - old;
            prune();
        } catch (IOException ignored) {
            // Disk pressure or a cleared Android cache must not prevent displaying the image.
            temp.delete();
        }
    }

    synchronized void discard(String key) {
        remove(new File(directory, name(key)));
    }

    synchronized long bytes() {
        used = 0;
        for (File file : entries()) used += file.length();
        return used;
    }

    synchronized void resize(long budget) {
        limit = budget;
        bytes();
        prune();
    }

    synchronized void clear() {
        for (File file : entries()) remove(file);
        used = -1;
    }

    private File[] entries() {
        File[] files = directory.listFiles((dir, name) -> name.endsWith(".img") || name.equals("pending.tmp"));
        return files == null ? new File[0] : files;
    }

    private void remove(File file) {
        long length = file.length();
        if (file.delete() && used >= 0) used = Math.max(0, used - length);
    }

    private void prune() {
        if (used <= limit) return;
        File[] files = entries();
        Set<String> keep = favorites.get();
        Arrays.sort(files, Comparator.comparing((File file) -> keep.contains(file.getName()))
                .thenComparingLong(File::lastModified));
        for (File file : files) {
            if (used <= limit) break;
            remove(file);
        }
    }
}
