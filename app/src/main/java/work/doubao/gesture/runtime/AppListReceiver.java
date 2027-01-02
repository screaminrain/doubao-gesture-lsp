package work.doubao.gesture.runtime;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class AppListReceiver {
    public static final String ACTION_ITEM = "work.doubao.gesture.action.APP_ITEM";
    public static final String ACTION_BATCH = "work.doubao.gesture.action.APP_BATCH";
    public static final String ACTION_DONE = "work.doubao.gesture.action.APP_DONE";

    public static final String EXTRA_LABEL = "label";
    public static final String EXTRA_PKG = "pkg";
    public static final String EXTRA_ACTIVITY = "activity";
    public static final String EXTRA_ICON = "icon";
    public static final String EXTRA_COUNT = "count";
    public static final String EXTRA_BATCH = "batch";
    public static final String EXTRA_TOKEN = "token";

    static final int BATCH_SIZE = 24;
    public static final String FILE_NAME = "applist.json";

    private static final ThreadPoolExecutor EXECUTOR =
            new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
                    new ArrayBlockingQueue<>(2), r -> {
                        Thread thread = new Thread(r, "doubao-app-list");
                        thread.setDaemon(true);
                        return thread;
                    }, new ThreadPoolExecutor.AbortPolicy());

    private AppListReceiver() {
    }

    static boolean submit(Context context, String replyTo, String token,
                          boolean push, boolean writeFile) {
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        if (app == null || token == null || token.isEmpty()) return false;
        final Context targetContext = app;
        try {
            Future<?> task = EXECUTOR.submit(() -> {
                try {
                    AppCatalog.Snapshot snapshot = AppCatalog.snapshot(targetContext);
                    if (writeFile) writeFile(targetContext, snapshot);
                    if (push && isAllowedReplyTarget(replyTo)) {
                        push(targetContext, replyTo, token, snapshot);
                    }
                } catch (Throwable error) {
                    Bridge.logError("deliver app list", error);
                }
            });
            task.get();
            return true;
        } catch (RejectedExecutionException full) {
            Bridge.log("app list request dropped: worker queue full");
            return false;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException failure) {
            Bridge.logError("deliver app list", failure.getCause());
            return false;
        }
    }

    private static boolean isAllowedReplyTarget(String replyTo) {
        return HostBridgeService.TARGET_PACKAGE.equals(replyTo)
                || HostBridgeService.MODULE_PACKAGE.equals(replyTo);
    }

    static String filePath(Context context) {
        Context app = context == null ? null : context.getApplicationContext();
        if (app == null) app = context;
        if (app == null) return null;
        File dir = app.getFilesDir();
        return dir == null ? null : new File(dir, FILE_NAME).getAbsolutePath();
    }

    private static void push(Context context, String replyTo, String token,
                             AppCatalog.Snapshot snapshot) {
        List<Object[]> rows = new ArrayList<>(snapshot.entries.size());
        for (AppCatalog.Entry entry : snapshot.entries) {
            rows.add(new Object[]{entry.label, entry.pkg, null, entry.activity});
        }
        for (int start = 0; start < rows.size(); start += BATCH_SIZE) {
            int end = Math.min(rows.size(), start + BATCH_SIZE);
            Intent batch = new Intent(ACTION_BATCH);
            batch.setPackage(replyTo);
            batch.putExtra(EXTRA_TOKEN, token);
            batch.putParcelableArrayListExtra(EXTRA_BATCH, packBatch(rows, start, end));
            try {
                context.sendBroadcast(batch);
            } catch (Throwable error) {
                Bridge.logError("push app batch", error);
                return;
            }
        }
        Intent done = new Intent(ACTION_DONE);
        done.setPackage(replyTo);
        done.putExtra(EXTRA_TOKEN, token);
        done.putExtra(EXTRA_COUNT, rows.size());
        try {
            context.sendBroadcast(done);
        } catch (Throwable error) {
            Bridge.logError("push app list done", error);
        }
    }

    static ArrayList<Bundle> packBatch(List<Object[]> rows, int start, int end) {
        ArrayList<Bundle> batch = new ArrayList<>(Math.max(0, end - start));
        for (int i = start; i < end; i++) {
            Object[] row = rows.get(i);
            Bundle item = new Bundle();
            item.putString(EXTRA_LABEL, (String) row[0]);
            item.putString(EXTRA_PKG, (String) row[1]);
            if (row[2] != null) item.putByteArray(EXTRA_ICON, (byte[]) row[2]);
            if (row.length > 3 && row[3] != null) item.putString(EXTRA_ACTIVITY, (String) row[3]);
            batch.add(item);
        }
        return batch;
    }

    private static void writeFile(Context context, AppCatalog.Snapshot snapshot) {
        File temp = null;
        try {
            JSONArray apps = new JSONArray();
            for (AppCatalog.Entry entry : snapshot.entries) {
                JSONObject item = new JSONObject();
                item.put("label", entry.label);
                item.put("pkg", entry.pkg);
                byte[] icon = entry.iconPng(context);
                if (icon != null) item.put("icon", Base64.encodeToString(icon, Base64.NO_WRAP));
                if (entry.activity != null) item.put("activity", entry.activity);
                apps.put(item);
            }
            JSONObject root = new JSONObject();
            root.put("time", System.currentTimeMillis());
            root.put("apps", apps);

            File dir = context.getFilesDir();
            if (dir == null || (!dir.isDirectory() && !dir.mkdirs())) {
                throw new IllegalStateException("module files directory unavailable");
            }
            temp = File.createTempFile(FILE_NAME + ".", ".tmp", dir);
            try (FileOutputStream stream = new FileOutputStream(temp)) {
                stream.write(root.toString().getBytes(StandardCharsets.UTF_8));
                stream.flush();
                stream.getFD().sync();
            }
            File out = new File(dir, FILE_NAME);
            try {
                Files.move(temp.toPath(), out.toPath(), StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temp.toPath(), out.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            temp = null;
        } catch (Throwable error) {
            Bridge.logError("write app list file", error);
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp.toPath());
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
