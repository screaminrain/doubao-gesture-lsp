package work.doubao.gesture.runtime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk = 35)
public class HostBridgeServiceTest {
    @Test
    public void onlyHostAndModulePackagesAreTrusted() {
        assertEquals(HostBridgeService.TARGET_PACKAGE,
                HostBridgeService.selectTrustedCaller(
                        new String[]{"com.example.attacker", HostBridgeService.TARGET_PACKAGE}));
        assertEquals(HostBridgeService.MODULE_PACKAGE,
                HostBridgeService.selectTrustedCaller(
                        new String[]{HostBridgeService.MODULE_PACKAGE}));
        assertNull(HostBridgeService.selectTrustedCaller(
                new String[]{"com.example.attacker"}));
        assertNull(HostBridgeService.selectTrustedCaller(null));
    }

    @Test
    public void appListTokenMustBeLongEnoughToBeUnguessable() {
        assertFalse(HostBridgeService.validToken(null));
        assertFalse(HostBridgeService.validToken("short"));
        assertTrue(HostBridgeService.validToken("12345678-1234-1234-1234-123456789012"));
        assertFalse(HostBridgeService.validToken(new String(new char[129])));
    }

    @Test
    public void iconRequestsAreBoundedAndRejectMalformedPackages() {
        assertFalse(HostBridgeService.validIconPackages(null));
        assertFalse(HostBridgeService.validIconPackages(new String[0]));
        assertFalse(HostBridgeService.validIconPackages(
                new String[HostBridgeService.MAX_ICON_BATCH + 1]));
        assertFalse(HostBridgeService.validIconPackages(new String[]{"com.example.app", null}));
        assertFalse(HostBridgeService.validIconPackages(new String[]{"com.example.app", ""}));
        assertFalse(HostBridgeService.validIconPackages(
                new String[]{new String(new char[256]).replace('\0', 'a')}));
        assertTrue(HostBridgeService.validIconPackages(
                new String[]{"com.example.one", "com.example.two"}));
    }

    @Test
    public void serviceIsBindOnlyAndNeverAutoRestarted() {
        android.app.Service service = org.robolectric.Robolectric
                .buildService(HostBridgeService.class).create().get();
        assertEquals(android.app.Service.START_NOT_STICKY, service.onStartCommand(null, 0, 1));
    }
}
