package app.turkcinema;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import java.util.Collections;
import java.util.List;

import app.turkcinema.Models.Show;

/** Exported entry for home screen cards. Accept only the opaque key of a show that is still saved. */
public final class OpenEpisode extends Activity {
    static final String SHOW = "show";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Library library = new Library(this);
        List<Show> favorites = library.favorites();
        Show show = find(favorites, getIntent().getStringExtra(SHOW));
        startActivity(show == null ? new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                : EpisodeNotifications.open(this, show, ShowGroups.arrivals(library)));
        finish();
    }

    static Show find(List<Show> favorites, String tag) {
        for (Show show : tag == null ? Collections.<Show>emptyList() : favorites)
            if (EpisodeNotifications.tag(show).equals(tag)) return show;
        return null;
    }
}
