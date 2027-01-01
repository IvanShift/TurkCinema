package app.turkcinema.updates;

import android.content.Intent;
import android.content.pm.PackageManager;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.Arrays;
import java.util.HashSet;
import java.util.concurrent.TimeUnit;

import app.turkcinema.updates.ApkInstaller.Identity;

import static app.turkcinema.updates.ApkInstaller.Verification.*;
import static app.turkcinema.updates.ApkInstaller.compare;
import static org.junit.Assert.*;

public class ApkInstallerTest {
    @Test public void systemInstallerLivesOutsideTheReplacedTaskAndOnlyReadsTheApk() {
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION,
                ApkInstaller.INSTALL_FLAGS);
    }

    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    @Test public void oldDownloadsAreRemovedButNotAnUpdateBeingInstalled() throws Exception {
        long now = 1_800_000_000_000L;
        File old = folder.newFile("TurkCinema.apk"), part = folder.newFile("turkcinema-1.part");
        File recent = folder.newFile("turkcinema-2.part"), other = folder.newFile("notes.txt");
        for (File file : new File[]{old, part, other})
            assertTrue(file.setLastModified(now - TimeUnit.DAYS.toMillis(2)));
        assertTrue(recent.setLastModified(now - TimeUnit.HOURS.toMillis(1)));
        ApkInstaller.cleanUp(folder.getRoot(), now);
        assertFalse(old.exists());
        assertFalse(part.exists());
        assertTrue(recent.exists());
        assertTrue(other.exists());
        ApkInstaller.cleanUp(new File(folder.getRoot(), "missing"), now);
    }

    private static Identity release(String name, String version, long code, boolean debug, String... signers) {
        return new Identity(name, version, code, debug, new HashSet<>(Arrays.asList(signers)));
    }

    private final Identity installed = release("example.tv", "1.2", 8, false, "a", "b");
    private final Identity update = release("example.tv", "1.3", 9, false, "b", "a");

    @SuppressWarnings("deprecation")
    @Test public void androidNineNeedsBothCertificateCollectionAndSigningInfo() {
        int flags = ApkInstaller.ARCHIVE_FLAGS;
        assertTrue("Android 9 skips certificate collection", (flags & PackageManager.GET_SIGNATURES) != 0);
        assertTrue("SigningInfo would be missing", (flags & PackageManager.GET_SIGNING_CERTIFICATES) != 0);
    }

    @Test public void missingMetadataBlocksInstallWithoutClaimingASignerMismatch() {
        assertEquals(UNREADABLE, compare(null, update, "1.3"));
        assertEquals(UNREADABLE, compare(installed, null, "1.3"));
        assertEquals(UNREADABLE, compare(installed, release("example.tv", "1.3", 9, false), "1.3"));
        assertEquals(UNREADABLE, compare(release("example.tv", "1.2", 8, false), update, "1.3"));
    }

    @Test public void currentSignersMustMatchAsNonEmptySets() {
        assertEquals(VERIFIED, compare(installed, update, "1.3"));
        assertEquals(WRONG_SIGNATURE, compare(installed, release("example.tv", "1.3", 9, false, "a"), "1.3"));
        assertEquals(WRONG_SIGNATURE, compare(installed, release("example.tv", "1.3", 9, false, "b", "c"), "1.3"));
        assertEquals(WRONG_SIGNATURE, compare(installed, release("example.tv", "1.3", 9, false, "a", "b", "c"), "1.3"));
    }

    @Test public void updateMustBeForThisPackageAndTheRequestedRelease() {
        assertEquals(WRONG_VERSION, compare(installed, update, null));
        assertEquals(WRONG_VERSION, compare(installed, update, "1.3.1"));
        assertEquals(WRONG_PACKAGE, compare(installed, release("another.tv", "1.3", 9, false, "a", "b"), "1.3"));
        assertEquals(DEBUG_BUILD, compare(installed, release("example.tv", "1.3", 9, true, "a", "b"), "1.3"));
        assertEquals(DEBUG_BUILD, compare(release("example.tv", "1.2", 8, true, "a", "b"), update, "1.3"));
    }

    @Test public void strictUpgradeIncludesTheHighVersionCodeBits() {
        assertEquals(WRONG_VERSION, compare(installed, release("example.tv", "1.3", 8, false, "a", "b"), "1.3"));
        assertEquals(WRONG_VERSION, compare(installed, release("example.tv", "1.3", 7, false, "a", "b"), "1.3"));
        assertEquals(VERIFIED, compare(installed, release("example.tv", "1.3", 1L << 32, false, "a", "b"), "1.3"));
    }

    @Test public void onlyDirectApkChildrenOfUpdateCacheAreEligible() {
        File root = new File("app-cache", "updates");
        assertTrue(ApkInstaller.directApk(root, new File(root, "release.apk")));
        assertFalse(ApkInstaller.directApk(root, new File(root, "release.apk.part")));
        assertFalse(ApkInstaller.directApk(root, new File(root, "../other.apk")));
        assertFalse(ApkInstaller.directApk(root, new File(root, "nested/other.apk")));
        assertFalse(ApkInstaller.directApk(root, new File("app-cache/updates-old/release.apk")));
    }
}
