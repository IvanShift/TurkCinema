package app.turkcinema;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import java.util.Collections;
import java.util.List;

import app.turkcinema.Models.Show;

/** Exported entry for home screen cards. Accept only the opaque key of a show that is still saved. */
public final class OpenEpisode extends Activity {
    static final String SHOW = "show", RESUME = "resume";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Library library = new Library(this);
        Show show = find(library, getIntent().getStringExtra(SHOW));
        Intent open = show == null ? new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                : EpisodeNotifications.open(this, show, ShowGroups.arrivals(library));
        // A started episode plays at once. A new one only gets the focus on its page.
        if (getIntent().getBooleanExtra(RESUME, false)) open.putExtra("latest", false).putExtra("continue", true);
        startActivity(open);
        finish();
    }

    static Show find(Library library, String tag) {
        Show favorite = find(library.favorites(), tag);
        return favorite == null ? find(library.history(), tag) : favorite;
    }

    static Show find(List<Show> saved, String tag) {
        for (Show show : tag == null ? Collections.<Show>emptyList() : saved)
            if (EpisodeNotifications.tag(show).equals(tag)) return show;
        return null;
    }
}
