package work.doubao.gesture.runtime;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
public class HostAnchorsCompatibilityTest {
    private static Context install(PackageInfo info) {
        Context context = RuntimeEnvironment.getApplication();
        info.packageName = HostAnchors.TARGET_PACKAGE;
        info.applicationInfo = new ApplicationInfo();
        info.applicationInfo.packageName = info.packageName;
        Shadows.shadowOf(context.getPackageManager()).installPackage(info);
        return context;
    }

    @Test @Config(sdk = 26)
    public void androidEightUsesVersionCodeForHostAnchors() {
        PackageInfo info = new PackageInfo();
        info.versionCode = 100513012;
        Context context = install(info);

        assertTrue(HostAnchors.isAtLeast(context, 100513012));
        assertFalse(HostAnchors.isAtLeast(context, 100514000));
    }

    @Test @Config(sdk = 28)
    public void androidNineKeepsTheFullLongVersionCode() {
        PackageInfo info = new PackageInfo();
        info.setLongVersionCode((1L << 32) | 1L);

        assertTrue(HostAnchors.isAtLeast(install(info), 100513012));
    }

    @Test @Config(sdk = 26)
    public void missingContextOrHostDoesNotMatch() {
        assertFalse(HostAnchors.isAtLeast(null, 100513012));
        assertFalse(HostAnchors.isAtLeast(RuntimeEnvironment.getApplication(), 100513012));
    }
}
