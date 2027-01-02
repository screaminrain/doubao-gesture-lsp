package work.doubao.gesture.runtime;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Process;

public class AppListProvider extends ContentProvider {
    public static final String AUTHORITY = "work.doubao.gesture.applist";
    public static final Uri LIST_URI = Uri.parse("content://" + AUTHORITY + "/list");
    public static final String COL_LABEL = "label";
    public static final String COL_PKG = "pkg";
    public static final String COL_ICON = "icon";
    public static final String COL_ACTIVITY = "activity";

    private static final String TARGET_PACKAGE = HostBridgeService.TARGET_PACKAGE;
    private static final String MODULE_PACKAGE = HostBridgeService.MODULE_PACKAGE;

    @Override
    public boolean onCreate() {
        return true;
    }

    private boolean isAllowedCaller() {
        int uid = Binder.getCallingUid();
        if (uid == Process.myUid()) return true;
        Context context = getContext();
        if (context == null) return false;
        try {
            String[] packages = context.getPackageManager().getPackagesForUid(uid);
            if (packages == null) return false;
            for (String name : packages) {
                if (TARGET_PACKAGE.equals(name) || MODULE_PACKAGE.equals(name)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        try {
            if (!isAllowedCaller()) {
                Bridge.log("app list query rejected for uid=" + Binder.getCallingUid());
                return null;
            }
            Context context = getContext();
            if (context == null) return null;
            boolean includeIcon = projection == null;
            if (projection != null) {
                for (String column : projection) {
                    if (COL_ICON.equals(column)) {
                        includeIcon = true;
                        break;
                    }
                }
            }
            AppCatalog.Snapshot snapshot = AppCatalog.snapshot(context);
            MatrixCursor cursor = new MatrixCursor(
                    new String[]{"_id", COL_LABEL, COL_PKG, COL_ICON, COL_ACTIVITY});
            int id = 0;
            for (AppCatalog.Entry entry : snapshot.entries) {
                byte[] icon = includeIcon ? entry.iconPng(context) : null;
                cursor.addRow(new Object[]{id++, entry.label, entry.pkg, icon, entry.activity});
            }
            return cursor;
        } catch (Throwable error) {
            Bridge.logError("query app list", error);
            return null;
        }
    }

    @Override
    public String getType(Uri uri) {
        return "vnd.android.cursor.dir/vnd.work.doubao.gesture.app";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
