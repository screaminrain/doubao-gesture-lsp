package work.doubao.gesture.runtime;

import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.ref.WeakReference;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Searchable "pick an installed app" dialog used by the per-key gesture
 * configuration screen.  Selecting an entry writes the package name into the
 * supplied target field.
 *
 * <p>App list sources, tried in order:
 *
 * <ol>
 *   <li><b>push</b> — the module process (full package visibility) broadcasts
 *       every app back to the picker; delivery does not depend on package
 *       visibility.</li>
 *   <li><b>root</b> — {@code su} triggers the same dump and {@code cat}s the
 *       resulting JSON file.</li>
 *   <li><b>provider</b> — module ContentProvider (only when the IME process can
 *       see the module package).</li>
 *   <li><b>local</b> — in-process launcher query; limited by package
 *       visibility.</li>
 * </ol>
 */
public final class AppPicker {

    private AppPicker() {
    }

    /** Invoked when the user picks an app. */
    public interface PickedCallback {
        void onPicked(String pkg, String activity);
    }

    private static final class Item {
        final String label;
        final String pkg;
        Drawable icon;
        byte[] iconBlob;
        final String activity;
        boolean iconLoaded;

        Item(String label, String pkg, Drawable icon) {
            this(label, pkg, icon, null);
        }

        Item(String label, String pkg, Drawable icon, String activity) {
            this.label = label;
            this.pkg = pkg;
            this.icon = icon;
            this.iconBlob = null;
            this.activity = activity;
            this.iconLoaded = true;
        }

        Item(String label, String pkg, byte[] iconBlob, String activity) {
            this.label = label;
            this.pkg = pkg;
            this.icon = null;
            this.iconBlob = iconBlob;
            this.activity = activity;
            this.iconLoaded = iconBlob != null && iconBlob.length > 0;
        }

        Item(String label, String pkg, String activity) {
            this.label = label;
            this.pkg = pkg;
            this.icon = null;
            this.iconBlob = null;
            this.activity = activity;
            this.iconLoaded = false;
        }

        Drawable icon(Context context) {
            if (icon == null && iconBlob != null) {
                icon = decodeIcon(context, iconBlob);
            }
            return icon;
        }

        boolean needsIcon() {
            return !iconLoaded && icon == null
                    && (iconBlob == null || iconBlob.length == 0);
        }

        void applyIcon(byte[] blob) {
            icon = null;
            iconBlob = blob == null || blob.length == 0 ? null : blob;
            iconLoaded = true;
        }

        boolean matches(String query) {
            if (query == null || query.isEmpty()) return true;
            String q = query.toLowerCase(Locale.ROOT);
            return label.toLowerCase(Locale.ROOT).contains(q)
                    || pkg.toLowerCase(Locale.ROOT).contains(q);
        }
    }

    private static final class RawItem {
        final String label;
        final String pkg;
        final String activity;
        final byte[] icon;

        RawItem(String label, String pkg, byte[] icon, String activity) {
            this.label = label;
            this.pkg = pkg;
            this.icon = icon;
            this.activity = activity;
        }
    }

    private static final class Collector {
        final List<RawItem> items = Collections.synchronizedList(new ArrayList<>());
        final CountDownLatch done = new CountDownLatch(1);
    }

    private static final class IconLoader {
        private static final int MAX_PENDING = 64;

        private final Context appContext;
        private final String token;
        private final Handler main = new Handler(Looper.getMainLooper());
        private final WeakReference<Adapter> adapterRef;
        private final Object lock = new Object();
        private final LinkedHashSet<String> pending = new LinkedHashSet<>();
        private final Set<String> requested = new HashSet<>();
        private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "doubao-app-icons");
            thread.setDaemon(true);
            return thread;
        });
        private boolean scheduled;
        private volatile boolean closed;

        IconLoader(Context context, String token, Adapter adapter) {
            this.appContext = context;
            this.token = token;
            this.adapterRef = new WeakReference<>(adapter);
        }

        void request(String pkg) {
            if (pkg == null || pkg.isEmpty()) return;
            synchronized (lock) {
                if (closed || requested.contains(pkg) || pending.size() >= MAX_PENDING) return;
                requested.add(pkg);
                pending.add(pkg);
                if (!scheduled) {
                    scheduled = true;
                    try {
                        executor.execute(this::drain);
                    } catch (RuntimeException rejected) {
                        scheduled = false;
                        requested.remove(pkg);
                        pending.remove(pkg);
                    }
                }
            }
        }

        private void drain() {
            while (true) {
                final List<String> batch = new ArrayList<>(HostBridgeService.MAX_ICON_BATCH);
                synchronized (lock) {
                    if (closed || pending.isEmpty()) {
                        scheduled = false;
                        return;
                    }
                    Iterator<String> iterator = pending.iterator();
                    while (iterator.hasNext()
                            && batch.size() < HostBridgeService.MAX_ICON_BATCH) {
                        batch.add(iterator.next());
                        iterator.remove();
                    }
                }
                final Map<String, byte[]> icons =
                        HostBridgeClient.requestIcons(appContext, token, batch);
                if (closed) return;
                main.post(() -> {
                    if (closed) return;
                    Adapter adapter = adapterRef.get();
                    if (adapter != null) adapter.applyIcons(batch, icons);
                });
            }
        }

        void close() {
            synchronized (lock) {
                if (closed) return;
                closed = true;
                pending.clear();
                requested.clear();
            }
            executor.shutdownNow();
        }
    }

    private static boolean isModuleSender(Context context, int uid) {
        try {
            String[] packages = context.getPackageManager().getPackagesForUid(uid);
            if (packages == null) return false;
            for (String name : packages) {
                if ("work.doubao.gesture".equals(name)) return true;
            }
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static Drawable decodeIcon(Context context, byte[] blob) {
        if (blob == null || blob.length == 0) return null;
        try {
            Bitmap bitmap = BitmapFactory.decodeByteArray(blob, 0, blob.length);
            if (bitmap == null) return null;
            return new BitmapDrawable(context.getResources(), bitmap);
        } catch (Throwable error) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Sources
    // ------------------------------------------------------------------

    /** Root channel: module process dumps the list, {@code su} reads the file. */
    private static List<Item> queryRootDump(Context context) {
        if (!AppLauncher.hasRoot()) {
            return null;
        }
        String filePath = HostBridgeClient.appListFilePath(context);
        if (filePath == null || filePath.isEmpty()) {
            Bridge.log("root app list: module file path unavailable");
            return null;
        }
        String quotedPath = shellQuote(filePath);
        AppLauncher.runSuCommand("rm -f " + quotedPath, 4);
        // Remove the previous dump first: the wait loop below only checks that
        // the file exists, so a stale file would otherwise be returned
        // immediately and newly installed apps would never show up.
        String token = UUID.randomUUID().toString();
        if (!HostBridgeClient.requestAppList(context, token,
                HostBridgeService.APP_LIST_WRITE_FILE)) {
            return null;
        }
        String command = "file=" + quotedPath + "; i=0; while [ $i -lt 120 ]; do "
                + "if [ -f \"$file\" ]; then cat \"$file\"; break; fi; "
                + "sleep 0.25; i=$((i+1)); done";
        String json = AppLauncher.runSuCommand(command, 40);
        if (json == null) {
            Bridge.log("root app list: no output");
            return null;
        }
        int start = json.indexOf('{');
        int end = json.lastIndexOf('}');
        if (start < 0 || end <= start) {
            Bridge.log("root app list: no json in output");
            return null;
        }
        try {
            JSONObject root = new JSONObject(json.substring(start, end + 1));
            JSONArray apps = root.optJSONArray("apps");
            if (apps == null) {
                return null;
            }
            List<Item> items = new ArrayList<>();
            for (int i = 0; i < apps.length(); i++) {
                JSONObject entry = apps.optJSONObject(i);
                if (entry == null) continue;
                String pkg = entry.optString("pkg", null);
                if (pkg == null || pkg.isEmpty()) continue;
                String label = entry.optString("label", pkg);
                byte[] iconBlob = null;
                String encoded = entry.optString("icon", null);
                if (encoded != null && !encoded.isEmpty()) {
                    try {
                        iconBlob = Base64.decode(encoded, Base64.DEFAULT);
                    } catch (Throwable ignored) {
                    }
                }
                items.add(new Item(label, pkg, iconBlob, entry.optString("activity", null)));
            }
            Bridge.log("root app list: " + items.size() + " apps");
            return items.isEmpty() ? null : items;
        } catch (Throwable error) {
            Bridge.logError("parse root app list", error);
            return null;
        }
    }

    static String shellQuote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    /** Module ContentProvider (needs the module package to be visible). */
    private static List<Item> queryProvider(Context context) {
        Cursor cursor = null;
        try {
            // Do not pull the icon blobs through the provider: hundreds of
            // 96px PNGs can exceed the CursorWindow/Binder limit and fail the
            // whole fallback.  The push channel still carries icons.
            cursor = context.getContentResolver().query(AppListProvider.LIST_URI,
                    new String[]{"_id", AppListProvider.COL_LABEL,
                            AppListProvider.COL_PKG, AppListProvider.COL_ACTIVITY},
                    null, null, null);
            if (cursor == null) {
                Bridge.log("provider app list: null cursor");
                return null;
            }
            int iLabel = cursor.getColumnIndex(AppListProvider.COL_LABEL);
            int iPkg = cursor.getColumnIndex(AppListProvider.COL_PKG);
            int iIcon = cursor.getColumnIndex(AppListProvider.COL_ICON);
            int iActivity = cursor.getColumnIndex(AppListProvider.COL_ACTIVITY);
            if (iLabel < 0 || iPkg < 0) return null;
            List<Item> items = new ArrayList<>();
            while (cursor.moveToNext()) {
                String label = cursor.getString(iLabel);
                String pkg = cursor.getString(iPkg);
                byte[] blob = iIcon >= 0 ? cursor.getBlob(iIcon) : null;
                String activity = iActivity >= 0 ? cursor.getString(iActivity) : null;
                if (pkg == null) continue;
                items.add(new Item(label == null ? pkg : label, pkg,
                        decodeIcon(context, blob), activity));
            }
            Bridge.log("provider app list: " + items.size() + " apps");
            return items;
        } catch (Throwable error) {
            Bridge.logError("query app list provider", error);
            return null;
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** Fallback: what this process itself is allowed to see. */
    private static List<Item> queryLocal(Context context) {
        List<Item> items = new ArrayList<>();
        try {
            PackageManager pm = context.getPackageManager();
            Intent main = new Intent(Intent.ACTION_MAIN);
            main.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> resolved = pm.queryIntentActivities(main, 0);
            if (resolved == null) return items;
            for (ResolveInfo info : resolved) {
                if (info == null || info.activityInfo == null
                        || info.activityInfo.packageName == null) {
                    continue;
                }
                String pkg = info.activityInfo.packageName;
                CharSequence rawLabel = null;
                Drawable icon = null;
                try {
                    rawLabel = info.loadLabel(pm);
                    icon = info.loadIcon(pm);
                } catch (Throwable ignored) {
                }
                items.add(new Item(rawLabel == null ? pkg : rawLabel.toString(), pkg, icon,
                        info.activityInfo.name));
            }
            Bridge.log("local app list: " + items.size() + " apps");
        } catch (Throwable error) {
            Bridge.logError("query local launcher activities", error);
        }
        return items;
    }

    private static void sortItems(List<Item> items) {
        final Collator collator = Collator.getInstance(Locale.CHINA);
        Collections.sort(items, new Comparator<Item>() {
            @Override
            public int compare(Item a, Item b) {
                int byLabel = collator.compare(a.label, b.label);
                return byLabel != 0 ? byLabel : a.pkg.compareTo(b.pkg);
            }
        });
    }

    // ------------------------------------------------------------------
    // Adapter
    // ------------------------------------------------------------------

    private static final class Adapter extends BaseAdapter {
        private final Context context;
        private final List<Item> all = new ArrayList<>();
        private final List<Item> shown = new ArrayList<>();
        private IconLoader iconLoader;
        private String query = "";

        Adapter(Context context) {
            this.context = context;
        }

        void attachIconLoader(IconLoader loader) {
            iconLoader = loader;
        }

        void setItems(List<Item> items) {
            all.clear();
            all.addAll(items);
            filter(query);
        }

        void filter(String value) {
            query = value == null ? "" : value;
            shown.clear();
            for (Item item : all) {
                if (item.matches(query)) shown.add(item);
            }
            notifyDataSetChanged();
        }

        void applyIcons(List<String> requested, Map<String, byte[]> icons) {
            Set<String> packages = new HashSet<>(requested);
            for (Item item : all) {
                if (packages.contains(item.pkg) && !item.iconLoaded) {
                    item.applyIcon(icons.get(item.pkg));
                }
            }
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return shown.size();
        }

        @Override
        public Item getItem(int position) {
            return shown.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        private static final class Holder {
            final ImageView icon;
            final TextView label;
            final TextView pkg;

            Holder(ImageView icon, TextView label, TextView pkg) {
                this.icon = icon;
                this.label = label;
                this.pkg = pkg;
            }
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout row;
            Holder holder;
            if (convertView instanceof LinearLayout && convertView.getTag() instanceof Holder) {
                row = (LinearLayout) convertView;
                holder = (Holder) convertView.getTag();
            } else {
                row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(context, 8), dp(context, 8), dp(context, 8), dp(context, 8));

                ImageView icon = new ImageView(context);
                LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(context, 40), dp(context, 40));
                iconLp.rightMargin = dp(context, 12);
                icon.setLayoutParams(iconLp);
                row.addView(icon);

                LinearLayout texts = new LinearLayout(context);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                SettingsStyle ui = new SettingsStyle(context);
                TextView label = new TextView(context);
                label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                label.setTextColor(ui.ink);
                label.setSingleLine(true);
                texts.addView(label);

                TextView pkg = new TextView(context);
                pkg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                pkg.setTextColor(ui.secondary);
                pkg.setSingleLine(true);
                texts.addView(pkg);

                row.addView(texts);
                holder = new Holder(icon, label, pkg);
                row.setTag(holder);
            }

            Item item = getItem(position);
            Drawable icon = item.icon(context);
            holder.icon.setImageDrawable(icon);
            if (icon == null && item.needsIcon() && iconLoader != null) {
                iconLoader.request(item.pkg);
            }
            holder.label.setText(item.label);
            holder.pkg.setText(item.pkg);
            return row;
        }
    }

    // ------------------------------------------------------------------
    // Dialog
    // ------------------------------------------------------------------

    /**
     * Shows the picker.
     *
     * @param context  activity context of the settings screen
     * @param target   field receiving the selected package name
     * @param onPicked optional callback invoked after the field was updated
     */
    public static void show(final Context context, final EditText target, final Runnable onPicked) {
        show(context, target, onPicked == null ? null : (pkg, activity) -> onPicked.run());
    }

    /**
     * Shows the picker and reports the selected package together with its
     * launch activity (needed to start packages this process cannot see).
     */
    public static void show(final Context context, final EditText target,
                            final PickedCallback callback) {
        if (context == null || target == null) return;
        try {
            final Context appContext = context.getApplicationContext() == null
                    ? context : context.getApplicationContext();
            final String requestToken = UUID.randomUUID().toString();
            final AtomicBoolean cancelled = new AtomicBoolean();
            final Thread[] workerThread = new Thread[1];
            final Adapter adapter = new Adapter(context);
            final IconLoader iconLoader = new IconLoader(appContext, requestToken, adapter);
            adapter.attachIconLoader(iconLoader);
            final Collector collector = new Collector();

            final BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    if (intent == null || intent.getAction() == null) return;
                    if (!requestToken.equals(
                            intent.getStringExtra(AppListReceiver.EXTRA_TOKEN))) return;
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        int sender = getSentFromUid();
                        if (sender >= 0 && !isModuleSender(appContext, sender)) return;
                    }
                    if (AppListReceiver.ACTION_ITEM.equals(intent.getAction())) {
                        String pkg = intent.getStringExtra(AppListReceiver.EXTRA_PKG);
                        if (pkg == null || pkg.isEmpty()) return;
                        String label = intent.getStringExtra(AppListReceiver.EXTRA_LABEL);
                        byte[] icon = intent.getByteArrayExtra(AppListReceiver.EXTRA_ICON);
                        String activity = intent.getStringExtra(AppListReceiver.EXTRA_ACTIVITY);
                        collector.items.add(new RawItem(label == null ? pkg : label, pkg, icon, activity));
                    } else if (AppListReceiver.ACTION_BATCH.equals(intent.getAction())) {
                        ArrayList<Bundle> batch = intent.getParcelableArrayListExtra(AppListReceiver.EXTRA_BATCH);
                        if (batch == null) return;
                        for (Bundle entry : batch) {
                            if (entry == null) continue;
                            String pkg = entry.getString(AppListReceiver.EXTRA_PKG);
                            if (pkg == null || pkg.isEmpty()) continue;
                            String label = entry.getString(AppListReceiver.EXTRA_LABEL);
                            byte[] icon = entry.getByteArray(AppListReceiver.EXTRA_ICON);
                            String activity = entry.getString(AppListReceiver.EXTRA_ACTIVITY);
                            collector.items.add(new RawItem(label == null ? pkg : label, pkg, icon, activity));
                        }
                    } else if (AppListReceiver.ACTION_DONE.equals(intent.getAction())) {
                        collector.done.countDown();
                    }
                }
            };

            boolean registered = false;
            try {
                IntentFilter filter = new IntentFilter();
                filter.addAction(AppListReceiver.ACTION_ITEM);
                filter.addAction(AppListReceiver.ACTION_BATCH);
                filter.addAction(AppListReceiver.ACTION_DONE);
                // Replies cross from the module's :applist process into the host IME.
                // API 26 added this overload, with implicit export before API 33.
                int receiverFlags = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        ? Context.RECEIVER_EXPORTED : 0;
                appContext.registerReceiver(receiver, filter, receiverFlags);
                registered = true;
            } catch (Throwable error) {
                Bridge.logError("register app list receiver", error);
            }
            final boolean canUnregister = registered;

            SettingsStyle ui = new SettingsStyle(context);
            LinearLayout root = new LinearLayout(context);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 4));

            EditText search = new EditText(context);
            ui.styleInput(search);
            search.setHint("搜索应用");
            search.setSingleLine(true);
            search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            root.addView(search, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            final TextView status = new TextView(context);
            status.setText("正在加载应用列表…");
            status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            status.setTextColor(ui.secondary);
            LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            statusLp.topMargin = dp(context, 6);
            root.addView(status, statusLp);

            ListView list = new ListView(context);
            LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            listLp.topMargin = dp(context, 6);
            list.setLayoutParams(listLp);
            list.setAdapter(adapter);
            root.addView(list);

            final AlertDialog dialog = ui.dialog()
                    .setTitle("选择应用")
                    .setView(root)
                    .setNegativeButton("取消", null)
                    .create();

            list.setOnItemClickListener((parent, view, position, id) -> {
                Item item = adapter.getItem(position);
                if (item != null) {
                    target.setText(item.pkg);
                    target.setSelection(item.pkg.length());
                    if (callback != null) {
                        try {
                            callback.onPicked(item.pkg, item.activity);
                        } catch (Throwable error) {
                            Bridge.logError("app picker callback", error);
                        }
                    }
                }
                dialog.dismiss();
            });

            search.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    adapter.filter(s == null ? "" : s.toString());
                }
            });

            dialog.setOnDismissListener(d -> {
                cancelled.set(true);
                iconLoader.close();
                Thread worker = workerThread[0];
                if (worker != null) worker.interrupt();
                if (canUnregister) {
                    try {
                        appContext.unregisterReceiver(receiver);
                    } catch (Throwable ignored) {
                    }
                }
            });

            dialog.show();
            ui.decorate(dialog);

            final Handler main = new Handler(Looper.getMainLooper());
            Thread worker = new Thread(() -> {
                workerThread[0] = Thread.currentThread();
                if (cancelled.get()) return;
                List<Item> items = null;
                String source = "";
                try {
                    if (canUnregister) {
                        boolean accepted = HostBridgeClient.requestAppList(
                                appContext, requestToken, HostBridgeService.APP_LIST_PUSH);
                        boolean finished = accepted
                                && collector.done.await(8, TimeUnit.SECONDS);
                        if (cancelled.get()) return;
                        if (!collector.items.isEmpty()) {
                            List<RawItem> raw;
                            synchronized (collector.items) {
                                raw = new ArrayList<>(collector.items);
                            }
                            List<Item> pushed = new ArrayList<>(raw.size());
                            for (RawItem entry : raw) {
                                pushed.add(new Item(entry.label, entry.pkg,
                                        entry.icon, entry.activity));
                            }
                            items = pushed;
                            source = finished ? "模块推送" : "模块推送（未完整）";
                        } else {
                            Bridge.log("push app list: no items (finished=" + finished + ")");
                        }
                    }
                    if (cancelled.get()) return;
                    if (items == null || items.isEmpty()) {
                        List<Item> root2 = queryRootDump(appContext);
                        if (root2 != null && !root2.isEmpty()) {
                            items = root2;
                            source = "root";
                        }
                    }
                    if (cancelled.get()) return;
                    if (items == null || items.isEmpty()) {
                        List<Item> provider = queryProvider(appContext);
                        if (provider != null && !provider.isEmpty()) {
                            items = provider;
                            source = "Provider";
                        }
                    }
                    if (cancelled.get()) return;
                    if (items == null || items.isEmpty()) {
                        items = queryLocal(appContext);
                        source = "本进程（受可见性限制）";
                    }
                    sortItems(items);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Throwable error) {
                    if (cancelled.get()) return;
                    Bridge.logError("load app list", error);
                    items = queryLocal(appContext);
                    source = "本进程（加载异常）";
                } finally {
                    if (canUnregister) {
                        try {
                            appContext.unregisterReceiver(receiver);
                        } catch (Throwable ignored) {
                        }
                    }
                }
                if (cancelled.get()) return;
                final List<Item> finalItems = items == null ? new ArrayList<>() : items;
                final String finalSource = source;
                main.post(() -> {
                    if (cancelled.get() || !dialog.isShowing()) return;
                    try {
                        adapter.setItems(finalItems);
                        if (finalItems.isEmpty()) {
                            status.setText("未找到可启动的应用");
                        } else if (finalSource.startsWith("本进程")) {
                            status.setTextColor(ui.danger);
                            status.setText("共 " + finalItems.size() + " 个应用（本进程受限，列表不全）。"
                                    + "请先点一次桌面上的「豆包下滑手势」图标，再重新打开本对话框；"
                                    + "或给「豆包输入法」授予 root。");
                        } else {
                            status.setTextColor(ui.secondary);
                            status.setText("共 " + finalItems.size() + " 个应用（来源：" + finalSource + "）");
                        }
                    } catch (Throwable error) {
                        Bridge.logError("apply app list", error);
                    }
                });
            }, "doubao-app-list");
            worker.setDaemon(true);
            worker.start();
        } catch (Throwable error) {
            Bridge.logError("show app picker", error);
        }
    }
}
