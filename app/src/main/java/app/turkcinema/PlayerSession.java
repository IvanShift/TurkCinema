package app.turkcinema;

import android.content.Context;
import android.util.AtomicFile;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import app.turkcinema.Models.Details;

/** Keep large episode lists out of Binder. Only the last session is cached for process recreation. */
final class PlayerSession {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static String lastId;
    private static Details pending;

    private static AtomicFile cache(Context context) {
        return new AtomicFile(new File(context.getCacheDir(), "playback.json"));
    }

    static String save(Context context, Details details) {
        String id = UUID.randomUUID().toString();
        AtomicFile file = cache(context);
        IO.execute(() -> {
            lastId = id;
            pending = details;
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
        AtomicFile file = cache(context);
        IO.execute(() -> {
            if (id != null && id.equals(lastId) && pending != null) {
                result.accept(pending);
                pending = null;
                return;
            }
            try {
                JSONObject obj = new JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
                result.accept(obj.getString("session").equals(id)
                        ? Details.fromJson(obj.getJSONObject("details")) : null);
            } catch (JSONException | IOException error) {
                result.accept(null);
            }
        });
    }
}
