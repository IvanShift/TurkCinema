package app.turkcinema.updates;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Locale;
import java.util.regex.Pattern;

/** Immutable metadata for one stable, signed APK in this project's GitHub releases. */
public final class Release {
    static final String REPOSITORY = "IvanShift/TurkCinema";
    private static final Pattern VERSION = Pattern.compile("[0-9]{1,9}(?:\\.[0-9]{1,9}){1,2}");
    private static final long MAX_APK = 256L * 1024 * 1024;
    static final int MAX_CHECKSUM = 1024;
    private static final String HASH = "[A-Fa-f0-9]{64}";

    public final String version;
    public final long size;
    public final ReleaseNotes notes;
    final String url;
    final String digest;

    private Release(String version, long size, String url, String digest, ReleaseNotes notes) {
        this.version = version;
        this.size = size;
        this.url = url;
        this.digest = digest;
        this.notes = notes;
    }

    static Release parse(String body, String installed) throws IOException {
        if (!VERSION.matcher(installed).matches()) throw new IOException("Invalid installed version");
        try {
            JSONObject data = new JSONObject(body);
            if (data.getBoolean("draft") || data.getBoolean("prerelease")) return null;
            String tag = data.getString("tag_name");
            if (!tag.startsWith("v")) return null;
            String version = tag.substring(1);
            if (!VERSION.matcher(version).matches() || !newer(version, installed)) return null;

            String filename = "TurkCinema-" + version + ".apk";
            String url = "https://github.com/" + REPOSITORY + "/releases/download/" + tag + "/" + filename;
            JSONArray assets = data.getJSONArray("assets");
            JSONObject apk = asset(assets, filename, url, MAX_APK);
            String digest = null;
            if (apk.isNull("digest")) {
                // Some releases predate the GitHub asset digest. Require the project's companion file.
                asset(assets, filename + ".sha256", url + ".sha256", MAX_CHECKSUM);
            } else {
                String value = apk.getString("digest");
                if (!value.matches("sha256:" + HASH)) throw new IOException("Invalid GitHub digest");
                digest = value.substring(7).toLowerCase(Locale.ROOT);
            }
            Object markdown = data.opt("body");
            ReleaseNotes notes = ReleaseNotes.parse(markdown instanceof String ? (String) markdown : null);
            return new Release(version, apk.getLong("size"), url, digest, notes);
        } catch (JSONException e) {
            throw new IOException("Invalid release metadata", e);
        }
    }

    private static boolean newer(String version, String installed) {
        String[] a = version.split("\\."), b = installed.split("\\.");
        for (int i = 0; i < 3; i++) {
            int current = i < b.length ? Integer.parseInt(b[i]) : 0;
            int candidate = i < a.length ? Integer.parseInt(a[i]) : 0;
            if (current != candidate) return candidate > current;
        }
        return false;
    }

    private static JSONObject asset(JSONArray assets, String name, String url, long limit)
            throws JSONException, IOException {
        JSONObject found = null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject item = assets.getJSONObject(i);
            if (!name.equals(item.optString("name"))) continue;
            long size = item.getLong("size");
            if (found != null || size <= 0 || size > limit || !"uploaded".equals(item.optString("state"))
                    || !url.equals(item.optString("browser_download_url")))
                throw new IOException("Invalid release asset");
            found = item;
        }
        if (found == null) throw new IOException("Missing release asset");
        return found;
    }

    String checksum(String text) throws IOException {
        String[] parts = text.trim().split("\\s+");
        if (parts.length != 2 || !parts[0].matches(HASH)
                || !parts[1].equals("TurkCinema-" + version + ".apk"))
            throw new IOException("Invalid checksum file");
        return parts[0].toLowerCase(Locale.ROOT);
    }
}
