package work.doubao.gesture.runtime;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.Parcel;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

final class HostBridgeClient {
    private static final String SERVICE_CLASS =
            "work.doubao.gesture.runtime.HostBridgeService";
    private static final long BIND_TIMEOUT_MS = 3500L;

    private HostBridgeClient() {
    }

    static int launch(Context context, String pkg, String activity, int mode, String uri) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        IBinder binder = null;
        ServiceConnection connection = null;
        Context app = context == null ? null : context.getApplicationContext();
        if (app == null) app = context;
        if (app == null) return HostBridgeService.RESULT_FAILED;
        try {
            Bound bound = bind(app);
            binder = bound.binder;
            connection = bound.connection;
            if (binder == null) return HostBridgeService.RESULT_FAILED;
            data.writeInterfaceToken(HostBridgeService.DESCRIPTOR);
            data.writeString(pkg);
            data.writeString(activity);
            data.writeInt(mode);
            data.writeString(uri);
            if (!binder.transact(HostBridgeService.TRANSACTION_LAUNCH, data, reply, 0)) {
                return HostBridgeService.RESULT_FAILED;
            }
            reply.readException();
            return reply.readInt();
        } catch (Throwable error) {
            Bridge.logError("bridge client launch", error);
            return HostBridgeService.RESULT_FAILED;
        } finally {
            data.recycle();
            reply.recycle();
            unbind(app, connection);
        }
    }

    /** The service shuts down after the last client has unbound. Call off the UI thread. */
    static boolean requestModuleExit(Context app) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        Bound bound = null;
        try {
            bound = bind(app);
            if (bound.binder == null) return false;
            data.writeInterfaceToken(HostBridgeService.DESCRIPTOR);
            if (!bound.binder.transact(HostBridgeService.TRANSACTION_EXIT_MODULE, data, reply, 0)) return false;
            reply.readException();
            return reply.readInt() == HostBridgeService.RESULT_OK;
        } catch (Exception error) {
            Bridge.logError("request module exit", error);
            return false;
        } finally {
            if (bound != null) unbind(app, bound.connection);
            data.recycle();
            reply.recycle();
        }
    }

    static boolean requestAppList(Context context, String token, int flags) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        ServiceConnection connection = null;
        Context app = context == null ? null : context.getApplicationContext();
        if (app == null) app = context;
        if (app == null) return false;
        try {
            Bound bound = bind(app);
            connection = bound.connection;
            if (bound.binder == null) return false;
            data.writeInterfaceToken(HostBridgeService.DESCRIPTOR);
            data.writeString(token);
            data.writeInt(flags);
            if (!bound.binder.transact(
                    HostBridgeService.TRANSACTION_REQUEST_APP_LIST, data, reply, 0)) {
                return false;
            }
            reply.readException();
            return reply.readInt() == HostBridgeService.RESULT_OK;
        } catch (Throwable error) {
            Bridge.logError("bridge client app list", error);
            return false;
        } finally {
            data.recycle();
            reply.recycle();
            unbind(app, connection);
        }
    }

    static String appListFilePath(Context context) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        ServiceConnection connection = null;
        Context app = context == null ? null : context.getApplicationContext();
        if (app == null) app = context;
        if (app == null) return null;
        try {
            Bound bound = bind(app);
            connection = bound.connection;
            if (bound.binder == null) return null;
            data.writeInterfaceToken(HostBridgeService.DESCRIPTOR);
            if (!bound.binder.transact(
                    HostBridgeService.TRANSACTION_APP_LIST_PATH, data, reply, 0)) {
                return null;
            }
            reply.readException();
            return reply.readString();
        } catch (Throwable error) {
            Bridge.logError("bridge app list path", error);
            return null;
        } finally {
            data.recycle();
            reply.recycle();
            unbind(app, connection);
        }
    }

    static Map<String, byte[]> requestIcons(
            Context context, String token, List<String> packages) {
        if (packages == null || packages.isEmpty()
                || packages.size() > HostBridgeService.MAX_ICON_BATCH) {
            return Collections.emptyMap();
        }
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        ServiceConnection connection = null;
        Context app = context == null ? null : context.getApplicationContext();
        if (app == null) app = context;
        if (app == null) return Collections.emptyMap();
        try {
            Bound bound = bind(app);
            connection = bound.connection;
            if (bound.binder == null) return Collections.emptyMap();
            data.writeInterfaceToken(HostBridgeService.DESCRIPTOR);
            data.writeString(token);
            data.writeStringArray(packages.toArray(new String[0]));
            if (!bound.binder.transact(
                    HostBridgeService.TRANSACTION_REQUEST_ICONS, data, reply, 0)) {
                return Collections.emptyMap();
            }
            reply.readException();
            if (reply.readInt() != HostBridgeService.RESULT_OK) {
                return Collections.emptyMap();
            }
            int count = reply.readInt();
            if (count < 0 || count > HostBridgeService.MAX_ICON_BATCH) {
                return Collections.emptyMap();
            }
            Map<String, byte[]> icons = new LinkedHashMap<>(count);
            for (int i = 0; i < count; i++) {
                String pkg = reply.readString();
                byte[] icon = reply.createByteArray();
                if (pkg != null && icon != null && icon.length > 0) {
                    icons.put(pkg, icon);
                }
            }
            return icons;
        } catch (Throwable error) {
            Bridge.logError("bridge app icons", error);
            return Collections.emptyMap();
        } finally {
            data.recycle();
            reply.recycle();
            unbind(app, connection);
        }
    }

    private static Bound bind(final Context context) throws InterruptedException {
        final CountDownLatch connected = new CountDownLatch(1);
        final AtomicReference<IBinder> binder = new AtomicReference<>();
        ServiceConnection connection = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder service) {
                binder.set(service);
                connected.countDown();
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {
                binder.set(null);
                connected.countDown();
            }

            @Override
            public void onBindingDied(ComponentName name) {
                binder.set(null);
                connected.countDown();
            }
        };
        Intent intent = new Intent();
        intent.setComponent(new ComponentName(
                HostBridgeService.MODULE_PACKAGE, SERVICE_CLASS));
        boolean requested;
        try {
            requested = context.bindService(intent, connection, Context.BIND_AUTO_CREATE);
        } catch (Throwable error) {
            Bridge.logError("bridge bind", error);
            return new Bound(null, null);
        }
        if (!requested) return new Bound(null, null);
        if (!connected.await(BIND_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
            return new Bound(null, connection);
        }
        return new Bound(binder.get(), connection);
    }

    private static void unbind(Context context, ServiceConnection connection) {
        if (context == null || connection == null) return;
        try {
            context.unbindService(connection);
        } catch (Throwable ignored) {
        }
    }

    private static final class Bound {
        final IBinder binder;
        final ServiceConnection connection;

        Bound(IBinder binder, ServiceConnection connection) {
            this.binder = binder;
            this.connection = connection;
        }
    }
}
