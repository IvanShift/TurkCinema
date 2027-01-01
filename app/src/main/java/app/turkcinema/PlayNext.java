package app.turkcinema;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.tv.TvContract.WatchNextPrograms;
import android.net.Uri;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import app.turkcinema.Models.Show;

/** Mirror new and started episodes into the TV home screen. Android TV keeps app notifications out of sight. */
final class PlayNext {
    private static final String ROW = "row:", RESUME = "resume:";
    private static final int LIMIT = 10;
    private static final Object LOCK = new Object();

    private PlayNext() {}

    static boolean supported(Context context) {
        return context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_LEANBACK);
    }

    /** The launcher's row ID and the episodes it shows. A card the viewer removed keeps its record. */
    static final class Row {
        final long program, order;
        final int first;

        Row(long program, NewEpisodes shown) { this(program, shown.order(), shown.first); }

        private Row(long program, long order, int first) {
            this.program = program;
            this.order = order;
            this.first = first;
        }

        static Row read(Object saved) {
            if (!(saved instanceof String text) || !text.matches("[0-9]{1,18}:[0-9]{1,18}:[0-9]{1,9}")) return null;
            String[] parts = text.split(":");
            return new Row(Long.parseLong(parts[0]), Long.parseLong(parts[1]), Integer.parseInt(parts[2]));
        }

        @Override public String toString() { return program + ":" + order + ":" + first; }
    }

    /** One card per show. Published releases stay untouched, so a dismissed card never comes back. */
    static final class Plan {
        final List<Show> publish = new ArrayList<>();
        /** Cards whose viewer has watched a part of the release. */
        final Map<Show, Row> shorten = new HashMap<>();
        final Map<String, Row> remove;
        /** The same release is still unwatched. If the viewer removed its card, it has to stay away. */
        final Set<String> settled = new HashSet<>();
        final ShowGroups arrivals;
        final ResumeCards resume;

        Plan(Library library, EpisodeAlerts alerts, Map<String, Row> published, Map<String, ResumeCards.Card> started) {
            remove = new HashMap<>(published);
            arrivals = ShowGroups.arrivals(library);
            resume = new ResumeCards(library, alerts, arrivals, started);
            for (Show show : library.favorites()) {
                Row row = published.get(show.id());
                NewEpisodes fresh = row == null ? null : library.newEpisodes(show, arrivals.variants(show));
                if (fresh != null && fresh.order() == row.order) settled.add(show.id());
            }
            int cards = 0;
            for (Show show : arrivals.posters()) {
                if (cards == LIMIT) break;
                if (!alerts.include(show) || resume.covers(show)) continue;
                cards++;
                NewEpisodes fresh = library.newEpisodes(show, arrivals.variants(show));
                boolean shown = false;
                // Another site can take the lead with the same episode. That is not a new release.
                for (Show variant : arrivals.variants(show)) {
                    Row row = published.get(variant.id());
                    // The card of a site that was unstarred cannot be opened any more.
                    if (shown || row == null || row.order != fresh.order() || !library.favorite(variant)) continue;
                    remove.remove(variant.id());
                    shown = true;
                    // Its own site keeps the count, so the card still opens the page it describes.
                    NewEpisodes left = library.newEpisodes(variant, arrivals.variants(show));
                    if (left != null && left.first != row.first) shorten.put(variant, row);
                }
                if (!shown) publish.add(show);
            }
        }
    }

    /** Call after any library change. The worker compares both sides, so repeated calls do nothing. */
    static void sync(CinemaApp app, Runnable done) {
        app.io.execute(() -> {
            try {
                if (supported(app)) synchronized (LOCK) { apply(app); }
            } catch (RuntimeException unavailable) {
                // Some firmware has no home channel database or blocks access to it.
            } finally {
                done.run();
            }
        });
    }

    static void sync(CinemaApp app) { sync(app, () -> {}); }

    private static Uri link(long program) { return ContentUris.withAppendedId(WatchNextPrograms.CONTENT_URI, program); }

    /** The launcher hides or deletes the row of a card that the viewer removes. */
    private static boolean dismissed(ContentResolver resolver, long program) {
        try (Cursor row = resolver.query(link(program), new String[]{WatchNextPrograms.COLUMN_BROWSABLE}, null, null, null)) {
            return row != null && (!row.moveToFirst() || row.getInt(0) == 0);
        }
    }

    private static void apply(CinemaApp app) {
        EpisodeAlerts alerts = new EpisodeAlerts(app);
        SharedPreferences store = alerts.store;
        Map<String, Row> published = new HashMap<>();
        Map<String, ResumeCards.Card> started = new HashMap<>();
        store.getAll().forEach((key, value) -> {
            if (key.startsWith(ROW) && Row.read(value) != null)
                published.put(key.substring(ROW.length()), Row.read(value));
            if (key.startsWith(RESUME) && ResumeCards.Card.read(value) != null)
                started.put(key.substring(RESUME.length()), ResumeCards.Card.read(value));
        });
        Library library = new Library(app);
        Plan plan = new Plan(library, alerts, published, started);
        ResumeCards resume = plan.resume;
        ContentResolver resolver = app.getContentResolver();
        // Without records, any remaining rows belong to data that has since been cleared.
        if (published.isEmpty() && started.isEmpty() && !(plan.publish.isEmpty() && resume.publish.isEmpty()))
            resolver.delete(WatchNextPrograms.CONTENT_URI, null, null);
        plan.remove.forEach((id, row) -> {
            if (plan.settled.contains(id) && dismissed(resolver, row.program)) return;
            resolver.delete(link(row.program), null, null);
            store.edit().remove(ROW + id).apply();
        });
        resume.remove.forEach((id, card) -> {
            if (resume.settled.contains(id) && dismissed(resolver, card.program)) return;
            resolver.delete(link(card.program), null, null);
            store.edit().remove(RESUME + id).apply();
        });
        for (Show show : resume.publish) {
            Library.Record last = library.last(show);
            if (last == null) continue;
            NewEpisodes fresh = resume.fresh(show);
            Uri saved = resolver.insert(WatchNextPrograms.CONTENT_URI, values(app, show, plan.arrivals, last, fresh));
            if (saved != null) store.edit().putString(RESUME + show.id(),
                    new ResumeCards.Card(ContentUris.parseId(saved), last, fresh).toString()).apply();
        }
        resume.refresh.forEach((show, card) -> {
            Library.Record last = library.last(show);
            if (last == null || last.time != card.time) return;
            NewEpisodes fresh = resume.fresh(show);
            resolver.update(link(card.program), values(app, show, plan.arrivals, last, fresh), null, null);
            store.edit().putString(RESUME + show.id(),
                    new ResumeCards.Card(card.program, last, fresh).toString()).apply();
        });
        plan.shorten.forEach((show, row) -> {
            NewEpisodes left = library.newEpisodes(show, plan.arrivals.variants(show));
            if (left == null) return;
            // An update never returns a card that the viewer has removed.
            resolver.update(link(row.program), values(app, show, plan.arrivals, left), null, null);
            store.edit().putString(ROW + show.id(), new Row(row.program, left).toString()).apply();
        });
        for (Show show : plan.publish) {
            NewEpisodes fresh = library.newEpisodes(show, plan.arrivals.variants(show));
            Uri saved = fresh == null ? null
                    : resolver.insert(WatchNextPrograms.CONTENT_URI, values(app, show, plan.arrivals, fresh));
            if (saved != null) store.edit().putString(ROW + show.id(),
                    new Row(ContentUris.parseId(saved), fresh).toString()).apply();
        }
    }

    private static ContentValues values(CinemaApp app, Show show, ShowGroups groups, NewEpisodes fresh) {
        Context text = Library.localized(app);
        ContentValues row = values(app, show, groups, false);
        row.put(WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE, WatchNextPrograms.WATCH_NEXT_TYPE_NEW);
        row.put(WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS, System.currentTimeMillis());
        row.put(WatchNextPrograms.COLUMN_SEASON_DISPLAY_NUMBER, Integer.toString(fresh.season));
        row.put(WatchNextPrograms.COLUMN_EPISODE_DISPLAY_NUMBER, fresh.count() == 1
                ? Integer.toString(fresh.last) : fresh.first + "–" + fresh.last);
        row.put(WatchNextPrograms.COLUMN_EPISODE_TITLE, ShowText.badge(text, fresh.count()));
        row.put(WatchNextPrograms.COLUMN_SHORT_DESCRIPTION, ShowText.arrivals(text, fresh));
        return row;
    }

    private static ContentValues values(CinemaApp app, Show show, ShowGroups groups, Library.Record last,
                                        NewEpisodes fresh) {
        Context text = Library.localized(app);
        ContentValues row = values(app, show, groups, true);
        row.put(WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE, last.completed
                ? WatchNextPrograms.WATCH_NEXT_TYPE_NEXT : WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE);
        row.put(WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS, last.time);
        row.put(WatchNextPrograms.COLUMN_SEASON_DISPLAY_NUMBER, Integer.toString(last.season));
        row.put(WatchNextPrograms.COLUMN_EPISODE_DISPLAY_NUMBER,
                Integer.toString(last.completed ? last.nextEpisode : last.number));
        // An update has to erase the badge of a release that has been watched or muted.
        row.put(WatchNextPrograms.COLUMN_EPISODE_TITLE, fresh == null ? null : ShowText.badge(text, fresh.count()));
        row.put(WatchNextPrograms.COLUMN_SHORT_DESCRIPTION,
                ShowText.continuation(text, last, ContinueProgress.of(last), false));
        if (!last.completed && last.duration > last.position) {
            row.put(WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS, (int) last.position);
            row.put(WatchNextPrograms.COLUMN_DURATION_MILLIS, (int) last.duration);
        }
        return row;
    }

    private static ContentValues values(CinemaApp app, Show show, ShowGroups groups, boolean resume) {
        String tag = EpisodeNotifications.tag(show);
        Show poster = groups.artwork(show);
        Intent open = new Intent(app, OpenEpisode.class)
                .setAction(app.getPackageName() + (resume ? ".resume." : ".episode.") + tag)
                .putExtra(OpenEpisode.SHOW, tag).putExtra(OpenEpisode.RESUME, resume);
        ContentValues row = new ContentValues();
        row.put(WatchNextPrograms.COLUMN_TYPE, WatchNextPrograms.TYPE_TV_EPISODE);
        row.put(WatchNextPrograms.COLUMN_TITLE, show.title);
        row.put(WatchNextPrograms.COLUMN_POSTER_ART_URI, Artwork.uri(app, poster).toString());
        row.put(WatchNextPrograms.COLUMN_POSTER_ART_ASPECT_RATIO, app.posters.wide(poster)
                ? WatchNextPrograms.ASPECT_RATIO_16_9 : WatchNextPrograms.ASPECT_RATIO_2_3);
        row.put(WatchNextPrograms.COLUMN_INTENT_URI, open.toUri(Intent.URI_INTENT_SCHEME));
        row.put(WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID, tag);
        return row;
    }
}
