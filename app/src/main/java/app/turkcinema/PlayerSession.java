package app.turkcinema;

import android.content.Context;
import android.util.AtomicFile;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import app.turkcinema.Models.Details;

/** Keep large episode lists out of Binder. Only the last session is cached for process recreation. */
final class PlayerSession {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handoff HANDOFF = new Handoff();

    /** The queued writer owns the strong reference. An abandoned launch must not retain the list. */
    static final class Handoff {
        private String current;
        private WeakReference<Details> pending;

        synchronized String offer(Details details) {
            current = UUID.randomUUID().toString();
            pending = new WeakReference<>(details);
            return current;
        }

        synchronized Details take(String id) {
            if (pending == null || !current.equals(id)) return null;
            Details value = pending.get();
            pending = null;
            return value;
        }

        synchronized boolean accepts(String id) {
            return id != null && !id.isEmpty() && (current == null || current.equals(id));
        }
    }

    private static AtomicFile cache(Context context) {
        return new AtomicFile(new File(context.getCacheDir(), "playback.json"));
    }

    static Details restore(String id, byte[] bytes) throws JSONException {
        JSONObject obj = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        return obj.getString("session").equals(id)
                ? Details.fromJson(obj.getJSONObject("details")) : null;
    }

    static String save(Context context, Details details) {
        String id = HANDOFF.offer(details);
        Context app = context.getApplicationContext();
        IO.execute(() -> {
            if (!HANDOFF.accepts(id)) return;
            AtomicFile file = cache(app);
            FileOutputStream out = null;
            try {
                byte[] bytes = new JSONObject().put("session", id).put("details", details.toJson())
                        .toString().getBytes(StandardCharsets.UTF_8);
                out = file.startWrite();
                out.write(bytes);
                file.finishWrite(out);
            } catch (JSONException | IOException error) {
                file.failWrite(out); // In-memory handoff still works on a full device.
            }
        });
        return id;
    }

    static void load(Context context, String id, Consumer<Details> result) {
        Details immediate = HANDOFF.take(id);
        if (immediate != null || !HANDOFF.accepts(id)) {
            result.accept(immediate);
            return;
        }
        Context app = context.getApplicationContext();
        IO.execute(() -> {
            Details restored = null;
            try {
                restored = restore(id, cache(app).readFully());
            } catch (JSONException | IOException ignored) {
                // Cache entries can be evicted while the player is in the background.
            }
            result.accept(HANDOFF.accepts(id) ? restored : null);
        });
    }
}
