package app.turkcinema;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Build;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import app.turkcinema.Models.Show;

/** Delivery only. Background work must never request permissions or open a screen. */
final class EpisodeNotifications {
    private static final String CHANNEL = "newEpisodes";
    private static final int ID = 18;

    private EpisodeNotifications() {}

    static boolean needsPermission(Context context) {
        return Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED;
    }

    static boolean allowed(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || needsPermission(context) || !manager.areNotificationsEnabled()) return false;
        NotificationChannel channel = manager.getNotificationChannel(CHANNEL);
        return channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    static String tag(Show show) {
        // Opaque stable identity. Different favorites must never overwrite each other's PendingIntent.
        return UUID.nameUUIDFromBytes(show.id().getBytes(StandardCharsets.UTF_8)).toString();
    }

    static void dismiss(Context context, Show show) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.cancel(tag(show), ID);
    }

    static Intent open(Context context, Show show, ShowGroups groups) {
        return ShowVariants.put(DetailActivity.intent(context, show), show, groups)
                .setAction(context.getPackageName() + ".episode." + tag(show))
                // A player left under the new page would later return with an older bookmark.
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("latest", true);
    }

    static boolean post(Context context, Show show, NewEpisodes fresh, ShowGroups groups, Bitmap poster) {
        if (!allowed(context)) return false;
        Context localized = Library.localized(context);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        String tag = tag(show);
        try {
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                    localized.getString(R.string.alert_channel), NotificationManager.IMPORTANCE_DEFAULT));
            PendingIntent open = PendingIntent.getActivity(context, 0, open(context, show, groups),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification notification = new Notification.Builder(localized, CHANNEL)
                    .setSmallIcon(R.drawable.ic_episode)
                    .setContentTitle(show.title)
                    .setContentText(ShowText.arrivals(localized, fresh))
                    .setSubText(ShowText.badge(localized, fresh.count()))
                    .setLargeIcon(poster)
                    .setColor(TvUi.MINT)
                    .setContentIntent(open)
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setAutoCancel(true)
                    .build();
            manager.notify(tag, ID, notification);
            return true;
        } catch (RuntimeException unavailable) {
            // Notification access may be revoked while the episode list is loading.
            return false;
        }
    }
}
