package app.turkcinema.updates;

import org.junit.Test;

import java.io.File;
import java.util.Arrays;
import java.util.HashSet;

import app.turkcinema.updates.ApkInstaller.Identity;

import static org.junit.Assert.*;

public class ApkInstallerTest {
    private static Identity release(String name, String version, long code, boolean debug, String... signers) {
        return new Identity(name, version, code, debug, new HashSet<>(Arrays.asList(signers)));
    }

    private final Identity installed = release("example.tv", "1.2", 8, false, "a", "b");
    private final Identity update = release("example.tv", "1.3", 9, false, "b", "a");

    @Test public void currentSignersMustMatchAsNonEmptySets() {
        assertTrue(installed.accepts(update, "1.3"));
        assertFalse(installed.accepts(release("example.tv", "1.3", 9, false, "a"), "1.3"));
        assertFalse(installed.accepts(release("example.tv", "1.3", 9, false, "b", "c"), "1.3"));
        assertFalse(installed.accepts(release("example.tv", "1.3", 9, false, "a", "b", "c"), "1.3"));
        assertFalse(release("example.tv", "1.2", 8, false)
                .accepts(release("example.tv", "1.3", 9, false), "1.3"));
    }

    @Test public void updateMustBeForThisPackageAndTheRequestedRelease() {
        assertFalse(installed.accepts(update, null));
        assertFalse(installed.accepts(update, "1.3.1"));
        assertFalse(installed.accepts(release("another.tv", "1.3", 9, false, "a", "b"), "1.3"));
        assertFalse(installed.accepts(release("example.tv", "1.3", 9, true, "a", "b"), "1.3"));
        assertFalse(release("example.tv", "1.2", 8, true, "a", "b").accepts(update, "1.3"));
    }

    @Test public void strictUpgradeIncludesTheHighVersionCodeBits() {
        assertFalse(installed.accepts(release("example.tv", "1.3", 8, false, "a", "b"), "1.3"));
        assertFalse(installed.accepts(release("example.tv", "1.3", 7, false, "a", "b"), "1.3"));
        assertTrue(installed.accepts(release("example.tv", "1.3", 1L << 32, false, "a", "b"), "1.3"));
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
