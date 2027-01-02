package work.doubao.gesture.runtime;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ActivityManager.RunningAppProcessInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.os.Binder;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.Process;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowBinder;
import org.robolectric.shadows.ShadowProcess;

import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Robolectric records killProcess() in ShadowProcess without stopping any real process. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SettingsExitTest {
    private static final String MODULE = HostBridgeService.MODULE_PACKAGE;
    private static final String IME = HostBridgeService.TARGET_PACKAGE;
    private static final int SELF = 4210;
    private static final int PEER = 4211;
    private Context app;

    @Before public void setUp() {
        app = RuntimeEnvironment.getApplication();
        ShadowProcess.setPid(SELF);
        ShadowProcess.setUid(app.getApplicationInfo().uid);
        ShadowProcess.clearKilledProcesses();
    }

    private static RunningAppProcessInfo process(String name, int pid, int uid) {
        RunningAppProcessInfo info = new RunningAppProcessInfo(name, pid, new String[]{name});
        info.uid = uid;
        return info;
    }

    private void setProcesses(String self, String peer) {
        int uid = Process.myUid();
        shadowOf(app.getSystemService(ActivityManager.class)).setProcesses(Arrays.asList(
                process(self, SELF, uid), process(peer, PEER, uid),
                process(peer, 4212, uid + 1), process("another.app", 4213, uid),
                process(peer + "extra", 4214, uid + 1)));
    }

    @Test public void moduleExitsOnlyAfterAnImeRequestAndUnbind() throws Exception {
        setProcesses(MODULE + ":applist", MODULE);
        HostBridgeService service = Robolectric.buildService(HostBridgeService.class).create().get();
        int caller = Process.myUid() + 17;
        shadowOf(app.getPackageManager()).setPackagesForUid(caller, IME);
        ShadowBinder.setCallingUid(caller);
        assertEquals(HostBridgeService.RESULT_OK, sendExit(service));
        assertFalse(ShadowProcess.wasKilled(SELF));
        service.onUnbind(new Intent());
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(ShadowProcess.wasKilled(SELF));
        assertTrue(ShadowProcess.wasKilled(PEER));
        assertFalse(ShadowProcess.wasKilled(4212));
        assertFalse(ShadowProcess.wasKilled(4213));
        assertFalse(ShadowProcess.wasKilled(4214));
    }

    @Test public void unrelatedCallerAndOrdinaryUnbindDoNotCloseTheModule() throws Exception {
        HostBridgeService service = Robolectric.buildService(HostBridgeService.class).create().get();
        service.onUnbind(new Intent());
        int caller = Process.myUid() + 18;
        shadowOf(app.getPackageManager()).setPackagesForUid(caller, "another.app");
        ShadowBinder.setCallingUid(caller);
        assertEquals(HostBridgeService.RESULT_FAILED, sendExit(service));
        service.onUnbind(new Intent());
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(ShadowProcess.wasKilled(SELF));
    }

    private static int sendExit(HostBridgeService service) throws Exception {
        Parcel request = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            request.writeInterfaceToken(HostBridgeService.DESCRIPTOR);
            assertTrue(service.onBind(new Intent()).transact(HostBridgeService.TRANSACTION_EXIT_MODULE,
                    request, reply, 0));
            reply.readException();
            return reply.readInt();
        } finally {
            request.recycle();
            reply.recycle();
        }
    }

    public static final class HostActivity extends Activity {
        Context host;
        @Override public Context getApplicationContext() {
            return host != null ? host : super.getApplicationContext();
        }
    }

    private static class HostContext extends ContextWrapper {
        final AtomicInteger requests = new AtomicInteger();
        volatile boolean unbound;
        boolean failPreferences, serviceUnavailable;
        HostContext(Context base) { super(base); }
        @Override public String getPackageName() { return IME; }
        @Override public SharedPreferences getSharedPreferences(String name, int mode) {
            if (failPreferences) throw new IllegalStateException("write unavailable");
            return super.getSharedPreferences(name, mode);
        }
        @Override public boolean bindService(Intent intent, ServiceConnection connection, int flags) {
            ComponentName target = intent.getComponent();
            if (serviceUnavailable || !MODULE.equals(target.getPackageName())
                    || !HostBridgeService.class.getName().equals(target.getClassName())) return false;
            connection.onServiceConnected(target, new Binder() {
                @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) {
                    if (code != HostBridgeService.TRANSACTION_EXIT_MODULE) return false;
                    data.enforceInterface(HostBridgeService.DESCRIPTOR);
                    if (data.dataAvail() != 0) return false;
                    requests.incrementAndGet();
                    reply.writeNoException();
                    reply.writeInt(HostBridgeService.RESULT_OK);
                    return true;
                }
            });
            return true;
        }
        @Override public void unbindService(ServiceConnection connection) { unbound = true; }
    }

    private static Button mountFooter(Activity activity) {
        LinearLayout page = new LinearLayout(activity);
        activity.setContentView(page);
        SettingsAugment.addSettingsFooter(page, activity);
        ViewGroup exit = (ViewGroup) page.getChildAt(page.getChildCount() - 1);
        Button stop = (Button) exit.getChildAt(0);
        assertEquals("结束豆包输入法", stop.getText().toString());
        return stop;
    }

    private static void awaitResult(Button stop) throws InterruptedException {
        long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (!ShadowProcess.wasKilled(SELF) && !stop.isEnabled() && System.nanoTime() < limit) {
            shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(5);
        }
    }

    @Test public void singleTapRequestsModuleExitThenClosesOnlyImeProcesses() throws Exception {
        HostActivity activity = Robolectric.buildActivity(HostActivity.class).setup().get();
        HostContext host = new HostContext(app);
        activity.host = host;
        setProcesses(IME, IME + ":Setting");
        SharedPreferences prefs = host.getSharedPreferences("swipe_preferences", 0);
        prefs.edit().putString("label_67", "复制").apply();
        host.getSharedPreferences("settings_ui_preferences", 0).edit().putString("keyboard_layout", "letters").apply();
        Button stop = mountFooter(activity);
        assertTrue(stop.performClick());
        assertFalse(stop.isEnabled());
        stop.performClick();
        awaitResult(stop);
        assertEquals(1, host.requests.get());
        assertTrue(host.unbound);
        assertTrue(activity.isFinishing());
        assertTrue(ShadowProcess.wasKilled(PEER));
        assertTrue(ShadowProcess.wasKilled(SELF));
        assertFalse(ShadowProcess.wasKilled(4212));
        assertFalse(ShadowProcess.wasKilled(4213));
        assertEquals("复制", prefs.getString("label_67", ""));
        assertEquals("letters", host.getSharedPreferences("settings_ui_preferences", 0).getString("keyboard_layout", ""));
    }

    @Test public void writeFailureCancelsBothExitsAndRestoresUi() throws Exception {
        HostActivity activity = Robolectric.buildActivity(HostActivity.class).setup().get();
        HostContext host = new HostContext(app);
        activity.host = host;
        Button stop = mountFooter(activity);
        host.failPreferences = true;
        assertTrue(stop.performClick());
        awaitResult(stop);
        assertEquals(0, host.requests.get());
        assertTrue(stop.isEnabled());
        assertEquals("结束豆包输入法", stop.getText().toString());
        assertFalse(ShadowProcess.wasKilled(SELF));
        assertFalse(activity.isFinishing());
    }

    @Test public void uiPreferenceFlushFailureAlsoCancelsExit() throws Exception {
        HostActivity activity = Robolectric.buildActivity(HostActivity.class).setup().get();
        HostContext throwing = new HostContext(app) {
            @Override public SharedPreferences getSharedPreferences(String name, int mode) {
                if ("settings_ui_preferences".equals(name)) throw new IllegalStateException("layout write blocked");
                return super.getSharedPreferences(name, mode);
            }
        };
        activity.host = throwing;
        Button stop = mountFooter(activity);
        assertTrue(stop.performClick());
        awaitResult(stop);
        assertEquals(0, throwing.requests.get());
        assertTrue(stop.isEnabled());
        assertFalse(ShadowProcess.wasKilled(SELF));
    }

    @Test public void unavailableModuleDoesNotPreventImeExit() throws Exception {
        HostActivity activity = Robolectric.buildActivity(HostActivity.class).setup().get();
        HostContext host = new HostContext(app);
        activity.host = host;
        Button stop = mountFooter(activity);
        host.serviceUnavailable = true;
        assertTrue(stop.performClick());
        awaitResult(stop);
        assertTrue(ShadowProcess.wasKilled(SELF));
        assertTrue(activity.isFinishing());
    }

    @Test public void launcherContextCannotRunTheImeExit() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        Button stop = mountFooter(activity);
        assertTrue(stop.performClick());
        assertTrue(stop.isEnabled());
        assertFalse(activity.isFinishing());
        assertFalse(ShadowProcess.wasKilled(SELF));
    }
}
