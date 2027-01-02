package work.doubao.gesture.runtime;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** Shared footer. Only accept a project release or an explicit stable repository tag. */
public final class UpdateChecker {
    /** Keep in sync with app/build.gradle versionName. */
    public static final String CURRENT_VERSION = "2.1.71";

    private static final String REPO = "screaminrain/doubao-gesture-lsp";
    public static final String PROJECT_URL = "https://github.com/" + REPO;
    public static final String RELEASES_PAGE = PROJECT_URL + "/releases/latest";

    private static final int REQUEST_TIMEOUT_MS = 1800;
    private static final long TOTAL_TIMEOUT_MS = 6000L;
    private static final Pattern STABLE_TAG = Pattern.compile("[vV]?[0-9]{1,9}[.][0-9]{1,9}[.][0-9]{1,9}");
    private static final String JSDELIVR_DATA =
            "https://data.jsdelivr.com/v1/packages/gh/" + REPO;
    private static final String GITHUB_API =
            "https://api.github.com/repos/" + REPO + "/releases/latest";

    private UpdateChecker() {
    }

    /** Compact footer shared by the launcher and the in-IME screen. */
    public static void addSection(LinearLayout parent, Context context) {
        if (context == null || parent == null) return;
        SettingsStyle ui = new SettingsStyle(context);
        LinearLayout row = ui.row();
        Button check = link(ui, "检查更新", SettingsIcon.Shape.REFRESH);
        Button github = link(ui, "GitHub", SettingsIcon.Shape.CODE);
        addLink(ui, row, check);
        View rule = new View(context);
        rule.setBackgroundColor(ui.dark ? 0xff3a4254 : 0xffd9e0ed);
        row.addView(rule, new LinearLayout.LayoutParams(ui.dp(1), ui.dp(14)));
        addLink(ui, row, github);
        parent.addView(row, ui.block(10));
        TextView status = ui.text("", 12, ui.secondary, false);
        status.setGravity(Gravity.CENTER);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setVisibility(View.GONE);
        status.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6));
        parent.addView(status, ui.block(0));
        check.setOnClickListener(v -> checkUpdate(status, check));
        github.setOnClickListener(v -> openUrl(context, PROJECT_URL));
    }

    private static void addLink(SettingsStyle ui, LinearLayout row, Button button) {
        // The equal-width slot centers the complete icon + text. Let Android measure the font.
        LinearLayout slot = ui.row();
        slot.setGravity(Gravity.CENTER);
        slot.addView(button, new LinearLayout.LayoutParams(-2, -2));
        row.addView(slot, ui.flex());
    }

    private static Button link(SettingsStyle ui, String label, SettingsIcon.Shape icon) {
        Button b = ui.button(label, false);
        b.setTextSize(13);
        b.setTextColor(ui.secondary);
        b.setBackground(ui.touch(Color.TRANSPARENT, 16));
        b.setSingleLine(true);
        b.setHorizontallyScrolling(false);
        b.setGravity(Gravity.CENTER);
        b.setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6));
        b.setCompoundDrawables(new SettingsIcon(icon, ui.secondary, ui.dp(17)), null, null, null);
        b.setCompoundDrawablePadding(ui.dp(7));
        return b;
    }

    private static void checkUpdate(TextView status, Button button) {
        button.setEnabled(false);
        showResult(status, "正在检查更新…", false);
        WeakReference<TextView> statusRef = new WeakReference<>(status);
        WeakReference<Button> buttonRef = new WeakReference<>(button);
        new Thread(() -> {
            String message;
            boolean hasUpdate = false;
            try {
                String version = stripVersionPrefix(fetchLatest());
                int cmp = compareVersions(version, CURRENT_VERSION);
                if (cmp > 0) {
                    hasUpdate = true;
                    message = "发现新版本 v" + version + "  ·  前往下载";
                } else if (cmp < 0) {
                    message = "当前版本 v" + CURRENT_VERSION + " 高于已发布版本 v" + version;
                } else {
                    message = "当前已是最新版本（v" + CURRENT_VERSION + "）";
                }
            } catch (Exception error) {
                message = "暂时无法检查更新，请稍后重试";
            }
            final String result = message;
            final boolean available = hasUpdate;
            new Handler(Looper.getMainLooper()).post(() -> {
                TextView label = statusRef.get();
                Button check = buttonRef.get();
                if (check != null) check.setEnabled(true);
                if (label != null && label.isAttachedToWindow()) showResult(label, result, available);
            });
        }, "doubao-update-check").start();
    }

    static void showResult(TextView status, String result, boolean available) {
        SettingsStyle ui = new SettingsStyle(status.getContext());
        status.setText(result);
        status.setTextColor(available ? ui.accent : ui.secondary);
        status.setBackground(available ? ui.touch(ui.tint, 14) : null);
        status.setMinimumHeight(available ? ui.dp(48) : 0);
        status.setOnClickListener(available ? v -> openUrl(v.getContext(), RELEASES_PAGE) : null);
        status.setClickable(available);
        status.setFocusable(available);
        status.setVisibility(View.VISIBLE);
        // Only reveal a fresh result. Later section changes must not pull the user back to the footer.
        status.post(() -> {
            if (status.isShown()) status.requestRectangleOnScreen(new android.graphics.Rect(0, 0,
                    status.getWidth(), status.getHeight()));
        });
    }

    private static void openUrl(Context context, String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Throwable error) {
            Bridge.logError("open release page", error);
            try {
                Toast.makeText(context, "无法打开浏览器： " + url, Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {
            }
        }
    }

    /** Prefer GitHub Releases. The tag index is a fallback when both GitHub endpoints fail. */
    private static String fetchLatest() throws Exception {
        final long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TOTAL_TIMEOUT_MS);
        ExecutorService pool = Executors.newFixedThreadPool(3, r -> {
            Thread thread = new Thread(r, "doubao-update-source");
            thread.setDaemon(true);
            return thread;
        });
        CompletionService<String> completed = new ExecutorCompletionService<>(pool);
        completed.submit(() -> requireTag(tagFromReleaseUrl(latestReleaseUrl(deadline))));
        completed.submit(() -> fetchFromGitHub(deadline));
        Future<String> index = completed.submit(() -> fetchFromJsdelivr(deadline));
        String fallback = null;
        Throwable lastError = null;
        try {
            for (int i = 0; i < 3; i++) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) break;
                Future<String> result = completed.poll(remaining, TimeUnit.NANOSECONDS);
                if (result == null) break;
                try {
                    String info = result.get();
                    if (result != index) return info;
                    fallback = info;
                } catch (ExecutionException failure) {
                    lastError = failure.getCause();
                }
            }
        } finally {
            pool.shutdownNow();
        }
        if (fallback != null) return fallback;
        throw lastError == null ? new IOException("所有更新源均失败") : asIOException(lastError);
    }

    private static String fetchFromJsdelivr(long deadline) throws Exception {
        return tagFromIndex(new JSONObject(fetchText(JSDELIVR_DATA, "application/json", deadline)));
    }

    static String tagFromIndex(JSONObject data) throws IOException {
        JSONArray versions = data.optJSONArray("versions");
        String best = "";
        if (versions != null) {
            for (int i = 0; i < versions.length(); i++) {
                JSONObject item = versions.optJSONObject(i);
                if (item == null) continue;
                String candidate = item.optString("version", "").trim();
                if (isStableTag(candidate) && compareVersions(candidate, best) > 0) best = candidate;
            }
        }
        if (best.isEmpty()) throw new IOException("jsDelivr 未返回版本");
        return best;
    }

    private static String fetchFromGitHub(long deadline) throws Exception {
        return tagFromApi(new JSONObject(fetchText(GITHUB_API, "application/json", deadline)));
    }

    static String tagFromApi(JSONObject api) throws IOException {
        if (api.optBoolean("draft") || api.optBoolean("prerelease")) throw new IOException("非正式发布");
        return requireTag(api.optString("tag_name", "").trim());
    }

    static boolean isStableTag(String tag) {
        return tag != null && STABLE_TAG.matcher(tag).matches();
    }

    static String tagFromReleaseUrl(String url) {
        String prefix = PROJECT_URL + "/releases/tag/";
        if (url == null || !url.startsWith(prefix)) return null;
        String tag = url.substring(prefix.length());
        return isStableTag(tag) ? tag : null;
    }

    private static String requireTag(String tag) throws IOException {
        if (!isStableTag(tag)) throw new IOException("未找到正式版本标签");
        return tag;
    }

    private static IOException asIOException(Throwable error) {
        if (error instanceof IOException) return (IOException) error;
        String detail = error.getMessage();
        return new IOException(error.getClass().getSimpleName()
                + (detail == null || detail.isEmpty() ? "" : ": " + detail), error);
    }

    private static HttpURLConnection connection(String url, String accept, long deadline) throws IOException {
        int timeout = Math.min(REQUEST_TIMEOUT_MS, remainingTimeoutMillis(deadline));
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(timeout);
        connection.setReadTimeout(timeout);
        connection.setRequestProperty("Accept", accept);
        connection.setRequestProperty("User-Agent", "DoubaoGestureLSP/" + CURRENT_VERSION);
        return connection;
    }

    private static String latestReleaseUrl(long deadline) throws IOException {
        HttpURLConnection connection = connection(RELEASES_PAGE, "text/html", deadline);
        try {
            connection.setRequestMethod("HEAD");
            connection.setInstanceFollowRedirects(true);
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) throw new IOException("HTTP " + code);
            return connection.getURL().toString();
        } finally {
            connection.disconnect();
        }
    }

    private static String fetchText(String url, String accept, long deadline) throws IOException {
        HttpURLConnection connection = connection(url, accept, deadline);
        try {
            connection.setInstanceFollowRedirects(true);
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) throw new IOException("HTTP " + code);
            return readAll(connection.getInputStream(), deadline);
        } finally {
            connection.disconnect();
        }
    }

    private static int remainingTimeoutMillis(long deadline) throws IOException {
        long remaining = deadline - System.nanoTime();
        if (remaining <= 0) throw new SocketTimeoutException("更新检查超时");
        long millis = Math.max(1L, TimeUnit.NANOSECONDS.toMillis(remaining));
        return (int) Math.min(Integer.MAX_VALUE, millis);
    }

    static String readAll(InputStream stream, long deadlineNanos) throws IOException {
        if (stream == null) return "";
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            char[] buffer = new char[4096];
            int count;
            while ((count = reader.read(buffer)) > 0) {
                if (deadlineNanos - System.nanoTime() <= 0) {
                    throw new SocketTimeoutException("更新检查超时");
                }
                builder.append(buffer, 0, count);
                if (builder.length() > 512 * 1024) break;
            }
        }
        return builder.toString();
    }

    /** Compares dotted numeric versions ("2.1.19" / "v2.1.19"). */
    public static int compareVersions(String a, String b) {
        if (a == null) a = "";
        if (b == null) b = "";
        String[] pa = stripVersionPrefix(a.trim()).split("[.]");
        String[] pb = stripVersionPrefix(b.trim()).split("[.]");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int va = parsePart(pa, i);
            int vb = parsePart(pb, i);
            if (va != vb) return Integer.compare(va, vb);
        }
        return 0;
    }

    private static String stripVersionPrefix(String value) {
        return !value.isEmpty() && (value.charAt(0) == 'v' || value.charAt(0) == 'V')
                ? value.substring(1) : value;
    }

    private static int parsePart(String[] parts, int i) {
        if (i >= parts.length) return 0;
        String value = parts[i].trim();
        int end = 0;
        while (end < value.length() && Character.isDigit(value.charAt(end))) end++;
        if (end == 0) return 0;
        try {
            return Integer.parseInt(value.substring(0, end));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }
}
