package work.doubao.gesture.runtime;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;

public final class HostBridgeService extends Service {
    static final String MODULE_PACKAGE = "work.doubao.gesture";
    static final String TARGET_PACKAGE = "com.bytedance.android.doubaoime";
    static final String DESCRIPTOR = "work.doubao.gesture.runtime.IHostBridge";

    static final int TRANSACTION_LAUNCH = IBinder.FIRST_CALL_TRANSACTION;
    static final int TRANSACTION_REQUEST_APP_LIST = IBinder.FIRST_CALL_TRANSACTION + 1;
    static final int TRANSACTION_APP_LIST_PATH = IBinder.FIRST_CALL_TRANSACTION + 2;
    static final int TRANSACTION_REQUEST_ICONS = IBinder.FIRST_CALL_TRANSACTION + 3;
    static final int TRANSACTION_EXIT_MODULE = IBinder.FIRST_CALL_TRANSACTION + 4;

    static final int RESULT_FAILED = 0;
    static final int RESULT_OK = 1;
    static final int MAX_ICON_BATCH = 16;

    static final int APP_LIST_PUSH = 1;
    static final int APP_LIST_WRITE_FILE = 1 << 1;

    private volatile boolean exitWhenUnbound;

    private final Binder bridge = new Binder() {
        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                throws RemoteException {
            if (code == TRANSACTION_EXIT_MODULE) {
                data.enforceInterface(DESCRIPTOR);
                // Fixed operation, no PID or package name can be supplied by a client.
                boolean allowed = TARGET_PACKAGE.equals(resolveTrustedCaller(Binder.getCallingUid()));
                if (allowed) exitWhenUnbound = true;
                reply.writeNoException();
                reply.writeInt(allowed ? RESULT_OK : RESULT_FAILED);
                return true;
            }
            if (code == TRANSACTION_LAUNCH) {
                data.enforceInterface(DESCRIPTOR);
                String pkg = data.readString();
                String activity = data.readString();
                int mode = data.readInt();
                String uri = data.readString();
                int result = RESULT_FAILED;
                if (resolveTrustedCaller(Binder.getCallingUid()) != null && mode >= 0) {
                    try {
                        result = LaunchReceiver.start(
                                getApplicationContext(), pkg, activity, mode, uri);
                    } catch (Throwable error) {
                        Bridge.logError("bridge launch", error);
                    }
                }
                reply.writeNoException();
                reply.writeInt(result);
                return true;
            }
            if (code == TRANSACTION_REQUEST_APP_LIST) {
                data.enforceInterface(DESCRIPTOR);
                String token = data.readString();
                int requestFlags = data.readInt();
                String caller = resolveTrustedCaller(Binder.getCallingUid());
                boolean accepted = caller != null && validToken(token)
                        && (requestFlags & (APP_LIST_PUSH | APP_LIST_WRITE_FILE)) != 0
                        && AppListReceiver.submit(getApplicationContext(), caller, token,
                                (requestFlags & APP_LIST_PUSH) != 0,
                                (requestFlags & APP_LIST_WRITE_FILE) != 0);
                reply.writeNoException();
                reply.writeInt(accepted ? RESULT_OK : RESULT_FAILED);
                return true;
            }
            if (code == TRANSACTION_APP_LIST_PATH) {
                data.enforceInterface(DESCRIPTOR);
                String caller = resolveTrustedCaller(Binder.getCallingUid());
                String path = caller == null ? null
                        : AppListReceiver.filePath(getApplicationContext());
                reply.writeNoException();
                reply.writeString(path);
                return true;
            }
            if (code == TRANSACTION_REQUEST_ICONS) {
                data.enforceInterface(DESCRIPTOR);
                String token = data.readString();
                String[] packages = data.createStringArray();
                String caller = resolveTrustedCaller(Binder.getCallingUid());
                boolean accepted = caller != null && validToken(token)
                        && validIconPackages(packages);
                reply.writeNoException();
                if (!accepted) {
                    reply.writeInt(RESULT_FAILED);
                    return true;
                }
                reply.writeInt(RESULT_OK);
                reply.writeInt(packages.length);
                Context context = getApplicationContext();
                for (String pkg : packages) {
                    reply.writeString(pkg);
                    byte[] icon = AppCatalog.iconPng(context, pkg);
                    reply.writeByteArray(icon == null ? new byte[0] : icon);
                }
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return bridge;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Bind-only bridge: never let Android restart the module service after we exit.
        return START_NOT_STICKY;
    }

    @Override public boolean onUnbind(Intent intent) {
        if (exitWhenUnbound) {
            exitWhenUnbound = false;
            SettingsExit.closeModule(this);
        }
        return false;
    }

    private String resolveTrustedCaller(int uid) {
        if (uid == Process.myUid()) return MODULE_PACKAGE;
        try {
            PackageManager pm = getPackageManager();
            return selectTrustedCaller(pm.getPackagesForUid(uid));
        } catch (Throwable ignored) {
            return null;
        }
    }

    static String selectTrustedCaller(String[] packages) {
        if (packages == null) return null;
        String module = null;
        for (String name : packages) {
            if (TARGET_PACKAGE.equals(name)) return TARGET_PACKAGE;
            if (MODULE_PACKAGE.equals(name)) module = MODULE_PACKAGE;
        }
        return module;
    }

    static boolean validToken(String token) {
        return token != null && token.length() >= 16 && token.length() <= 128;
    }

    static boolean validIconPackages(String[] packages) {
        if (packages == null || packages.length == 0
                || packages.length > MAX_ICON_BATCH) return false;
        for (String pkg : packages) {
            if (pkg == null || pkg.isEmpty() || pkg.length() > 255) return false;
        }
        return true;
    }
}
