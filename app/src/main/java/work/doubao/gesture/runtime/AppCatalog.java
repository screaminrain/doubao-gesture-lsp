package work.doubao.gesture.runtime;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

final class AppCatalog {
    private static final int ICON_PX = 64;
    private static final Object LOCK = new Object();
    private static final AtomicLong GENERATION = new AtomicLong();
    private static final AtomicBoolean WATCHING = new AtomicBoolean();
    private static volatile Snapshot cached;

    private AppCatalog() {
    }

    static Snapshot snapshot(Context context) {
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        watchPackages(app);
        long generation = GENERATION.get();
        Snapshot current = cached;
        if (current != null && current.generation == generation) return current;
        synchronized (LOCK) {
            generation = GENERATION.get();
            current = cached;
            if (current != null && current.generation == generation) return current;
            Snapshot built = build(app, generation);
            if (generation == GENERATION.get()) cached = built;
            return built;
        }
    }

    static void invalidate() {
        GENERATION.incrementAndGet();
        cached = null;
    }

    static byte[] iconPng(Context context, String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        Entry entry = snapshot(context).byPackage.get(pkg);
        return entry == null ? null : entry.iconPng(context);
    }

    private static void watchPackages(Context context) {
        if (!WATCHING.compareAndSet(false, true)) return;
        try {
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    invalidate();
                }
            };
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_PACKAGE_ADDED);
            filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
            filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
            filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
            filter.addDataScheme("package");
            context.registerReceiver(receiver, filter,
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                            ? Context.RECEIVER_NOT_EXPORTED : 0);
        } catch (Throwable error) {
            WATCHING.set(false);
            Bridge.logError("watch app catalog", error);
        }
    }

    private static Snapshot build(Context context, long generation) {
        PackageManager pm = context.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = pm.queryIntentActivities(main, 0);
        List<Entry> entries = new ArrayList<>();
        if (resolved != null) {
            for (ResolveInfo info : resolved) {
                if (info == null || info.activityInfo == null
                        || info.activityInfo.packageName == null) {
                    continue;
                }
                String pkg = info.activityInfo.packageName;
                CharSequence rawLabel = null;
                try {
                    rawLabel = info.loadLabel(pm);
                } catch (Throwable ignored) {
                }
                String label = rawLabel == null ? pkg : rawLabel.toString();
                entries.add(new Entry(label, pkg, info.activityInfo.name, info));
            }
        }
        final Collator collator = Collator.getInstance(Locale.CHINA);
        Collections.sort(entries, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                int byLabel = collator.compare(a.label, b.label);
                return byLabel != 0 ? byLabel : a.pkg.compareTo(b.pkg);
            }
        });
        Map<String, Entry> byPackage = new HashMap<>();
        for (Entry entry : entries) {
            if (!byPackage.containsKey(entry.pkg)) byPackage.put(entry.pkg, entry);
        }
        return new Snapshot(Collections.unmodifiableList(entries),
                Collections.unmodifiableMap(byPackage), generation);
    }

    static final class Snapshot {
        final List<Entry> entries;
        final Map<String, Entry> byPackage;
        final long generation;

        Snapshot(List<Entry> entries, Map<String, Entry> byPackage, long generation) {
            this.entries = entries;
            this.byPackage = byPackage;
            this.generation = generation;
        }
    }

    static final class Entry {
        final String label;
        final String pkg;
        final String activity;
        private final ResolveInfo info;
        private volatile byte[] iconPng;
        private volatile boolean iconLoaded;

        Entry(String label, String pkg, String activity, ResolveInfo info) {
            this.label = label;
            this.pkg = pkg;
            this.activity = activity;
            this.info = info;
        }

        byte[] iconPng(Context context) {
            if (iconLoaded) return emptyToNull(iconPng);
            synchronized (this) {
                if (iconLoaded) return emptyToNull(iconPng);
                byte[] bytes = null;
                try {
                    bytes = encodeIcon(info.loadIcon(context.getPackageManager()));
                } catch (Throwable ignored) {
                }
                iconPng = bytes == null ? new byte[0] : bytes;
                iconLoaded = true;
                return bytes;
            }
        }

        private static byte[] emptyToNull(byte[] value) {
            return value == null || value.length == 0 ? null : value;
        }

        private static byte[] encodeIcon(Drawable drawable) {
            if (drawable == null) return null;
            Bitmap bitmap = null;
            Bitmap scaled = null;
            boolean ownsBitmap = false;
            try {
                if (drawable instanceof BitmapDrawable
                        && ((BitmapDrawable) drawable).getBitmap() != null) {
                    bitmap = ((BitmapDrawable) drawable).getBitmap();
                } else {
                    bitmap = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888);
                    ownsBitmap = true;
                    Canvas canvas = new Canvas(bitmap);
                    drawable.setBounds(0, 0, ICON_PX, ICON_PX);
                    drawable.draw(canvas);
                }
                scaled = Bitmap.createScaledBitmap(bitmap, ICON_PX, ICON_PX, true);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                scaled.compress(Bitmap.CompressFormat.PNG, 100, out);
                return out.toByteArray();
            } catch (Throwable error) {
                return null;
            } finally {
                if (scaled != null && scaled != bitmap) scaled.recycle();
                if (ownsBitmap && bitmap != null) bitmap.recycle();
            }
        }
    }
}
