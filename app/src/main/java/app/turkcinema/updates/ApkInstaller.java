package app.turkcinema.updates;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.net.Uri;
import android.provider.Settings;

import androidx.core.content.FileProvider;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** The OS owns permission changes, update confirmation and final package verification. */
public final class ApkInstaller {
    private ApkInstaller() {}

    public static final class UpdateFiles extends FileProvider {}

    public static File directory(Context context) {
        return new File(context.getCacheDir(), "updates");
    }

    static boolean directApk(File root, File apk) {
        return apk != null && root.getAbsoluteFile().equals(apk.getAbsoluteFile().getParentFile())
                && apk.getName().toLowerCase(Locale.ROOT).endsWith(".apk");
    }

    private static boolean privateApk(Context context, File apk) {
        File root = directory(context);
        return directApk(root, apk) && !Files.isSymbolicLink(root.toPath())
                && Files.isRegularFile(apk.toPath(), LinkOption.NOFOLLOW_LINKS)
                && apk.canRead() && apk.length() > 0;
    }

    public static boolean permitted(Context context) {
        try {
            return context.getPackageManager().canRequestPackageInstalls();
        } catch (SecurityException blocked) {
            return false;
        }
    }

    public static void requestPermission(Activity activity) {
        Intent setting = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
        Uri app = Uri.fromParts("package", activity.getPackageName(), null);
        if (!launchSystem(activity, new Intent(setting).setData(app), false)
                && !launchSystem(activity, setting, false)) {
            throw new ActivityNotFoundException("Unknown sources settings unavailable");
        }
    }

    /** Call with the private file that passed verify() on the worker thread. */
    @SuppressWarnings("deprecation")
    public static void install(Activity activity, File apk) {
        if (!privateApk(activity, apk) || !permitted(activity)
                || (activity.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            throw new SecurityException("Update installation unavailable");
        }
        Uri uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".updates", apk);
        Intent install = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        // Some TV ROMs only publish the legacy package-install action.
        if (!launchSystem(activity, install, true)
                && !launchSystem(activity, install.setAction(Intent.ACTION_INSTALL_PACKAGE), true)) {
            throw new ActivityNotFoundException("System installer unavailable");
        }
    }

    private static boolean launchSystem(Activity host, Intent intent, boolean installer) {
        PackageManager pm = host.getPackageManager();
        int flags = PackageManager.MATCH_DEFAULT_ONLY | PackageManager.MATCH_SYSTEM_ONLY;
        for (ResolveInfo match : pm.queryIntentActivities(intent, flags)) {
            ActivityInfo handler = match.activityInfo;
            if (handler == null || !handler.exported) continue;
            String target = handler.packageName;
            if (installer && pm.checkPermission(Manifest.permission.INSTALL_PACKAGES, target)
                    != PackageManager.PERMISSION_GRANTED
                    && pm.checkSignatures("android", target) != PackageManager.SIGNATURE_MATCH) continue;
            try {
                host.startActivity(new Intent(intent).setClassName(target, handler.name));
                return true;
            } catch (ActivityNotFoundException | SecurityException unavailable) {
                // Try the next system component without exposing the URI to a chooser.
            }
        }
        return false;
    }

    /** Parse the signed archive on a worker thread. Fail closed on incomplete package metadata. */
    public static boolean verify(Context context, File apk, String expectedVersion) {
        try {
            if (!privateApk(context, apk)) return false;
            PackageManager pm = context.getPackageManager();
            int flags = PackageManager.GET_SIGNING_CERTIFICATES;
            PackageInfo current = pm.getPackageInfo(context.getPackageName(), flags);
            PackageInfo candidate = pm.getPackageArchiveInfo(apk.getAbsolutePath(), flags);
            Identity installed = Identity.read(current);
            return installed != null && installed.accepts(Identity.read(candidate), expectedVersion);
        } catch (PackageManager.NameNotFoundException | RuntimeException invalid) {
            return false;
        }
    }

    static final class Identity {
        private final String name, version;
        private final long code;
        private final boolean debug;
        private final Set<String> signers;

        Identity(String name, String version, long code, boolean debug, Set<String> signers) {
            this.name = name;
            this.version = version;
            this.code = code;
            this.debug = debug;
            this.signers = signers;
        }

        static Identity read(PackageInfo info) {
            if (info == null || info.applicationInfo == null || info.signingInfo == null) return null;
            SigningInfo signing = info.signingInfo;
            boolean multiple = signing.hasMultipleSigners();
            Signature[] certificates = multiple ? signing.getApkContentsSigners()
                    : signing.getSigningCertificateHistory();
            if (certificates == null || certificates.length == 0) return null;
            // A rotated signing history ends with the current certificate. Ignore its predecessors.
            Set<String> signers = new HashSet<>();
            for (int i = multiple ? 0 : certificates.length - 1; i < certificates.length; i++) {
                if (certificates[i] == null || !signers.add(certificates[i].toCharsString())) return null;
            }
            boolean debug = (info.applicationInfo.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
            return new Identity(info.packageName, info.versionName, info.getLongVersionCode(), debug, signers);
        }

        boolean accepts(Identity candidate, String expectedVersion) {
            return candidate != null && !debug && !candidate.debug && name != null
                    && name.equals(candidate.name) && candidate.code > code
                    && expectedVersion != null && !expectedVersion.trim().isEmpty()
                    && expectedVersion.equals(candidate.version)
                    && !signers.isEmpty() && signers.equals(candidate.signers);
        }
    }
}
