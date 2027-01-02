package swipe;

import android.graphics.Color;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;

import com.bytedance.android.input.basic.IAppGlobals;
import com.bytedance.android.input.keyboard.ClipboardHistory.ClipboardHistoryItemAdapter;
import com.bytedance.android.input.keyboard.KeyboardView;
import com.bytedance.android.input.keyboard.areacontrol.InputViewRoot;
import com.bytedance.android.input.keyboard.clipboardcommonphrase.ClipboardCommonPhraseContainer;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import work.doubao.gesture.runtime.Bridge;
import work.doubao.gesture.runtime.HostAnchors;
import work.doubao.gesture.runtime.KeyMap;

/** Swipe labels and host panel actions invoked by RuntimeBootstrap. */
public final class ThemeManager {
    private ThemeManager() {}

    // RuntimeBootstrap publishes the main key rectangles here via reflection.
    // Concurrent: recordMain publishes from the draw/touch thread while
    // keyAt() may iterate during a label draw.
    public static final Map<String, Rect> sKeyRects = new java.util.concurrent.ConcurrentHashMap<>();

    public static boolean isDarkMode() {
        return IAppGlobals.a.y();
    }

    public static boolean isNumberBoard() {
        return KeyMap.isNumberBoard(Bridge.currentKbdType());
    }

    // Immutable configuration names are shared by all draw threads.
    static final class LabelKeys {
        private static final LabelKeys[] BY_CODE = new LabelKeys['Z' + 1];
        static {
            BY_CODE[0] = new LabelKeys(0);
            for (int c = '0'; c <= '9'; c++) BY_CODE[c] = new LabelKeys(c);
            for (int c = 'A'; c <= 'Z'; c++) BY_CODE[c] = new LabelKeys(c);
        }

        private final String action, label, command, offsetX, offsetY, size, light, dark;

        private LabelKeys(int code) {
            action = Integer.toString(code);
            label = "label_" + code;
            command = "swipe_custom_command_" + code;
            offsetX = "swipe_label_offset_x_" + code;
            offsetY = "swipe_label_offset_y_" + code;
            size = "swipe_label_size_" + code;
            light = "swipe_label_color_light_" + code;
            dark = "swipe_label_color_dark_" + code;
        }

        static LabelKeys forCode(int code) {
            return BY_CODE[code]; // getKeycodeForKeyText returns 0, '0'..'9' or 'A'..'Z'.
        }

        String text() {
            String custom = SwipeManager.getConfigValue(label);
            if (!"none".equals(custom)) return custom;
            if (!"none".equals(SwipeManager.getConfigValue(command))) return "指令";
            String name = SwipeManager.getConfigValue(action);
            if ("none".equals(name)) return null;
            int index = FunctionManager.getActionIndex(name);
            return index == 0 ? null : FunctionManager.getDisplayName(index);
        }

        private static int number(String key, int fallback) {
            String value = SwipeManager.getConfigValue(key);
            if ("none".equals(value)) return fallback;
            try {
                return Integer.parseInt(value);
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }

        int x() {
            return number("swipe_label_offset_x", 0) + (this == BY_CODE[0] ? 0 : number(offsetX, 0));
        }

        int y() {
            return number("swipe_label_offset_y", 0) + (this == BY_CODE[0] ? 0 : number(offsetY, 0));
        }

        int textSize() {
            int local = this == BY_CODE[0] ? 0 : number(size, 0);
            return local > 0 ? local : number("swipe_label_size", 20);
        }

        int color(boolean night) {
            String local = SwipeManager.getConfigValue(night ? dark : light);
            if (!"none".equals(local)) {
                try {
                    return Color.parseColor(local);
                } catch (IllegalArgumentException ignored) {
                    // Fall through to the global color on invalid imported values.
                }
            }
            String global = SwipeManager.getConfigValue(
                    night ? "swipe_label_color_dark" : "swipe_label_color_light");
            if (!"none".equals(global)) {
                try {
                    return Color.parseColor(global);
                } catch (IllegalArgumentException ignored) {
                }
            }
            return night ? -218103809 : Color.BLACK;
        }
    }

    // Keep mutable drawing rectangles thread-local. Never retain a keyboard
    // view, context or host-owned rectangle. A wallpaper change can change
    // Monet colors independently of the preference snapshot.
    private static final ThreadLocal<LabelCache> LABELS = new ThreadLocal<>();
    private static volatile Object labelResources = new Object();

    public static void invalidateSwipeLabels() {
        labelResources = new Object();
    }

    static LabelCache labelCache() {
        Object config = Bridge.configToken();
        Object resources = labelResources;
        LabelCache cache = LABELS.get();
        if (cache == null || cache.config != config || cache.resources != resources) {
            cache = new LabelCache(config, resources);
            LABELS.set(cache);
        }
        return cache;
    }

    static final class LabelCache {
        private final Object config, resources;
        private final boolean enabled;
        private final String[] text = new String['Z' + 1];
        private final boolean[] resolved = new boolean['Z' + 1];
        private final LabelStyle[] styles = new LabelStyle['Z' + 1];

        private LabelCache(Object config, Object resources) {
            this.config = config;
            this.resources = resources;
            enabled = "true".equals(SwipeManager.getConfigValue("show_swipe_label"));
        }

        String text(int code) {
            if (!resolved[code]) {
                text[code] = LabelKeys.forCode(code).text();
                resolved[code] = true; // Missing labels are the most common result.
            }
            return text[code];
        }

        LabelStyle style(int code) {
            LabelStyle style = styles[code];
            if (style == null) styles[code] = style = new LabelStyle(LabelKeys.forCode(code));
            return style;
        }
    }

    static final class LabelStyle {
        private final LabelKeys keys;
        final int size;
        private final int x, y;
        private boolean colorReady, night;
        private int color;
        private int board;
        private String caption, mapKey;
        private final Rect previous = new Rect();
        private final Rect target = new Rect();
        private final Rect scratch = new Rect();
        private boolean positioned;

        LabelStyle(LabelKeys keys) {
            this.keys = keys;
            size = keys.textSize();
            x = keys.x();
            y = keys.y();
        }

        int color(boolean dark) {
            if (!colorReady || night != dark) {
                color = keys.color(dark);
                night = dark;
                colorReady = true;
            }
            return color;
        }

        Rect owner(int board, String caption, Rect source) {
            // Only retain recognized key captions. The host can replace a key's
            // rectangle without replacing the entire keyboard, so look it up
            // by the cached name each time instead of retaining the old rect.
            if (keys != LabelKeys.forCode(0)) {
                if (this.board != board || !caption.equals(this.caption)) {
                    this.board = board;
                    this.caption = caption;
                    mapKey = board + "_" + KeyMap.normalizeCaption(caption);
                }
                Rect key = sKeyRects.get(mapKey);
                if (key != null && key.contains(source.centerX(), source.centerY())) return key;
            }
            String ownerKey = keyAt(board, source);
            return ownerKey == null ? null : sKeyRects.get(ownerKey);
        }

        Rect bounds(Rect source) {
            if (!positioned || !previous.equals(source)) {
                previous.set(source);
                target.set(source);
                target.top += source.height() / 3 * 2;
                target.offset(x, y);
                positioned = true;
            }
            // drawText may modify its argument. Restore it even on a cache hit.
            scratch.set(target);
            return scratch;
        }
    }

    public static void drawSwipeLabel(KeyboardView keyboardView, String caption, Rect rect) {
        if (rect == null) return;
        LabelCache cache = labelCache();
        if (!cache.enabled) return;
        int board = Bridge.currentKbdType();
        int code = getKeycodeForKeyText(caption);
        String label = resolveSwipeLabel(cache, caption, rect, board, code);
        if (label == null) return;

        // An inferred key supplies text only. Unknown captions historically use
        // global offsets and size, rather than the inferred key's style.
        LabelStyle style = cache.style(code);
        Rect key = style.owner(board, caption, rect);
        if (key == null || Math.abs(key.left - rect.left) > 2 || Math.abs(key.top - rect.top) > 2) return;
        if (key.height() > 0 && (rect.height() < key.height() * 6 / 10
                || rect.width() < key.width() * 6 / 10)) return;

        keyboardView.drawText(label, null, style.size, 37, style.color(isDarkMode()),
                false, 0.0f, 0.0f, style.bounds(rect), true);
    }

    // Per-board key lists, rebuilt when the rectangle map's size changes.
    // Unknown captions are looked up on every redraw; scanning only this
    // board's keys avoids walking every board and prefix-checking each key.
    private static volatile int keyRectKeyCount = -1;
    private static volatile Map<Integer, List<String>> keyRectKeysByBoard;

    private static List<String> keysForBoard(int board) {
        Map<Integer, List<String>> cache = keyRectKeysByBoard;
        if (cache == null || keyRectKeyCount != sKeyRects.size()) {
            Map<Integer, List<String>> next = new HashMap<>();
            for (String key : sKeyRects.keySet()) {
                int sep = key.indexOf('_');
                if (sep <= 0) continue;
                try {
                    int b = Integer.parseInt(key.substring(0, sep));
                    List<String> list = next.get(b);
                    if (list == null) {
                        list = new java.util.ArrayList<>();
                        next.put(b, list);
                    }
                    list.add(key);
                } catch (NumberFormatException ignored) {
                }
            }
            keyRectKeysByBoard = next;
            keyRectKeyCount = sKeyRects.size();
            cache = next;
        }
        List<String> keys = cache.get(board);
        return keys == null ? java.util.Collections.<String>emptyList() : keys;
    }

    /** Returns the key ("&lt;board&gt;_&lt;caption&gt;") owning the point, or null. */
    private static String keyAt(int board, Rect source) {
        int cx = source.centerX();
        int cy = source.centerY();
        for (String key : keysForBoard(board)) {
            Rect rect = sKeyRects.get(key);
            if (rect != null && rect.contains(cx, cy)) return key;
        }
        // The key list is only rebuilt on a size change.  A same-size key
        // replacement is rare; fall back to the full scan so it still works.
        String prefix = board + "_";
        for (Map.Entry<String, Rect> entry : sKeyRects.entrySet()) {
            if (entry.getKey().startsWith(prefix)
                    && entry.getValue().contains(cx, cy)) {
                return entry.getKey();
            }
        }
        return null;
    }

    // Only exact captions get per-key styling. An inferred caption uses global styling.
    private static int getKeycodeForKeyText(String caption) {
        if (caption == null) return 0;
        if (caption.length() == 1) return KeyMap.keycodeForText(caption);
        switch (caption) {
            case "@#": return '1';
            case "ABC": return '2';
            case "DEF": return '3';
            case "GHI": return '4';
            case "JKL": return '5';
            case "MNO": return '6';
            case "PQRS": return '7';
            case "TUV": return '8';
            case "WXYZ": return '9';
            default: return 0;
        }
    }

    private static String resolveSwipeLabel(LabelCache cache, String caption, Rect rect, int board, int code) {
        if (caption == null || KeyMap.isNumberBoard(board)) return null;
        if (board == 1 ? caption.isEmpty() : board != 11 && caption.length() != 1) return null;
        if (code == 0) {
            String name = keyAt(board, rect);
            if (name == null) return null;
            code = getKeycodeForKeyText(name.substring(name.indexOf('_') + 1));
        }
        return code == 0 ? null : cache.text(code);
    }

    public static void closeCommonPhrasePanelByRoot(InputViewRoot inputViewRoot) {
        if ("true".equals(SwipeManager.getConfigValue("common_phrase_auto_close"))
                && inputViewRoot != null) {
            hideCommonPhraseContainer(inputViewRoot);
        }
    }

    private static void hideCommonPhraseContainer(InputViewRoot inputViewRoot) {
        try {
            Object container = HostAnchors.ivrCommonPhraseContainer(inputViewRoot);
            if (container instanceof ClipboardCommonPhraseContainer
                    && ((View) container).getVisibility() != View.VISIBLE) {
                return;
            }
            Method m = HostAnchors.hidePanelMethod(inputViewRoot.getClass());
            if (m == null) return;
            Object callback = HostAnchors.hidePanelCallback(m.getParameterTypes()[3], inputViewRoot, true);
            m.invoke(inputViewRoot, Boolean.FALSE, Integer.valueOf(0), Boolean.FALSE, callback);
        } catch (Throwable th) {
            Log.e("ThemeManager", "[cp.close] 关闭常用语面板失败", th);
        }
    }

    // Host clipboard holders can inherit the row field from a base class.
    static Object clipboardField(Object target, String name) {
        if (target == null) return null;
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            Field field = HostAnchors.declaredFieldAny(type, null, name);
            if (field != null) return HostAnchors.readField(target, field);
        }
        return null;
    }

    public static void moveClipboardToTop(ClipboardHistoryItemAdapter.ItemHolder itemHolder,
                                          ClipboardHistoryItemAdapter adapter) {
        if (!"true".equals(SwipeManager.getConfigValue("clipboard_move_to_top"))) return;
        try {
            Object item = clipboardField(itemHolder, "u");
            if (item == null) return;
            Object id = clipboardField(item, "a");
            Object phrase = clipboardField(item, "b");
            if (!(phrase instanceof String) || ((String) phrase).isEmpty()) return;
            String text = (String) phrase;
            ClipboardStore.Result result = new ClipboardStore().move(
                    id instanceof String ? (String) id : "", text, item);
            if (result == ClipboardStore.Result.FAILED) {
                Log.w("ThemeManager", "[clip.top] 写入失败，保留原条目");
                return;
            }
            if (result == ClipboardStore.Result.UNCONFIRMED) {
                Log.w("ThemeManager", "[clip.top] 无法确认新条目或清理结果，重新加载列表");
            }
            // The engine reload is asynchronous. Request it once after the click.
            if (!itemHolder.itemView.post(() -> refreshClipboardList(adapter, text))) {
                refreshClipboardList(adapter, text);
            }
        } catch (Throwable th) {
            Log.e("ThemeManager", "[clip.top] 置顶失败", th);
        }
    }

    static class ClipboardStore {
        enum Result { FAILED, MOVED, UNCONFIRMED }

        Result move(String oldId, String text, Object item) {
            String newId = insert(text);
            if (missingId(newId)) newId = insertForOwner(text, item);
            if (missingId(newId)) return Result.FAILED;
            // Some engines deduplicate by updating the original row in place.
            if (missingId(oldId) || oldId.equals(newId)) return Result.MOVED;
            // Never remove the previous copy on a write acknowledgement alone.
            // If the engine has already deduplicated, deleting the old id may
            // return false. Reload without attempting to undo the new write.
            if (!matchesFirstRow(firstPage(), newId, text) || !delete(oldId)) {
                return Result.UNCONFIRMED;
            }
            return Result.MOVED;
        }

        private static boolean missingId(String id) {
            return id == null || id.trim().isEmpty();
        }

        private static boolean matchesFirstRow(String page, String id, String text) {
            if (page == null) return false;
            try {
                JSONArray rows = new JSONObject(page).optJSONArray("items");
                JSONObject first = rows == null ? null : rows.optJSONObject(0);
                return first != null && id.equals(first.optString("id", ""))
                        && text.equals(first.optString("phrase", ""));
            } catch (JSONException ignored) {
                return false;
            }
        }

        String insert(String text) {
            return NativeManager.clipEngineInsert(text);
        }

        String insertForOwner(String text, Object item) {
            Object owner = clipboardField(item, "f");
            if (!(owner instanceof String) || ((String) owner).isEmpty()) return null;
            return clipEngineInsertForOwner(text, (String) owner);
        }

        String firstPage() {
            return NativeManager.clipEnginePage(0, 1);
        }

        boolean delete(String id) {
            return NativeManager.clipEngineDelete(id);
        }
    }

    private static String clipEngineInsertForOwner(String text, String owner) {
        Object jni = Bridge.keyboardJni();
        if (jni == null) return null;
        try {
            Method m = jni.getClass().getMethod("insertClipboardHistoryForOwner", String.class, String.class);
            Object r = m.invoke(jni, text, owner);
            return r instanceof String ? (String) r : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean reloadClipboardListView(View root, int depth) {
        if (root == null || depth > 6) return false;
        if (root.getClass().getName().contains("ClipboardHistoryListView")) {
            try {
                Method reload = root.getClass().getMethod("d", int.class, boolean.class);
                reload.invoke(root, 50, true);
                return true;
            } catch (Throwable ignored) {
            }
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (reloadClipboardListView(child, depth + 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void refreshClipboardList(ClipboardHistoryItemAdapter adapter, String text) {
        if (adapter == null) return;
        try {
            // Prefer the engine's asynchronous reload. Reorder the visible rows
            // only when the host has no compatible reload method.
            Object view = clipboardField(adapter, "b");
            if (view instanceof View && reloadClipboardListView((View) view, 0)) return;
            Object rows = clipboardField(adapter, "a");
            if (!(rows instanceof List)) return;
            moveVisibleRowToTop((List<?>) rows, text);
            adapter.notifyDataSetChanged();
        } catch (Throwable th) {
            Log.e("ThemeManager", "[clip.top] 刷新界面失败", th);
        }
    }

    static <T> void moveVisibleRowToTop(List<T> rows, String text) {
        for (int i = 0; i < rows.size(); i++) {
            if (text.equals(clipboardField(rows.get(i), "b"))) {
                if (i > 0) rows.add(0, rows.remove(i));
                return;
            }
        }
    }
}
