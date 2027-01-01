package app.turkcinema;

import android.content.ContentProvider;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.OutputStream;

import app.turkcinema.Models.Show;

/**
 * Posters for the TV home screen, loaded through the app's own route and cache.
 * The manifest limits readers to system launchers, which already see every published card.
 */
public final class Artwork extends ContentProvider {
    static Uri uri(Context context, Show show) {
        return new Uri.Builder().scheme(ContentResolver.SCHEME_CONTENT)
                .authority(context.getPackageName() + ".artwork")
                .appendPath(EpisodeNotifications.tag(show)).build();
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        Context context = getContext();
        if (!"r".equals(mode) || context == null || !(context.getApplicationContext() instanceof CinemaApp app)
                || app.posters == null) throw new FileNotFoundException();
        Show show = OpenEpisode.find(new Library(app).favorites(), uri.getLastPathSegment());
        byte[] image = show == null ? null : app.posters.original(show);
        if (image == null) throw new FileNotFoundException();
        return openPipeHelper(uri, "image/*", null, image, (pipe, source, type, options, bytes) -> {
            try (OutputStream output = new ParcelFileDescriptor.AutoCloseOutputStream(pipe)) {
                output.write(bytes);
            } catch (IOException closed) { /* The launcher no longer needs this picture. */ }
        });
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return "image/*"; }
    @Override public Cursor query(Uri uri, String[] columns, String where, String[] args, String order) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String where, String[] args) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String where, String[] args) { return 0; }
}
