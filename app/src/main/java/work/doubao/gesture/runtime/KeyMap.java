package work.doubao.gesture.runtime;

import android.graphics.Rect;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pure-Java replacement for the donor's native ButtonBase::PaintText capture.
 * KeyboardView.drawText() exposes the actual key captions and rectangles; we
 * retain the newest rectangle for each caption. Publish immutable entries
 * so taps and symbol draws can scan the small board without iterator churn.
 */
public final class KeyMap {
    private static final Map<Integer, Entry[]> KEYS = new ConcurrentHashMap<>();
    private static final String[] LETTERS = new String[26];
    static {
        for (int i = 0; i < LETTERS.length; i++) LETTERS[i] = String.valueOf((char) ('a' + i));
    }

    private KeyMap() {
    }

    public static boolean isNumberBoard(int kbdType) {
        return kbdType == 5 || kbdType == 8 || kbdType == 9 || kbdType == 10;
    }

    public static boolean isEnglishBoard(int kbdType) {
        return kbdType == 2;
    }

    public static boolean isSupportedBoard(int kbdType) {
        return kbdType == 0 || kbdType == 1 || kbdType == 2 || kbdType == 7 || kbdType == 11;
    }

    public static void record(int kbdType, String text, Rect rect, int viewWidth, int viewHeight) {
        if (!isSupportedBoard(kbdType) || text == null || rect == null) return;
        String trimmed = text.trim();
        int code = keycodeForText(trimmed);
        if (isMainKey(kbdType, code, trimmed.length())) {
            recordMain(kbdType, trimmed, code, rect, viewWidth, viewHeight);
        }
    }

    static void recordMain(int kbdType, String trimmed, int code, Rect rect, int viewWidth, int viewHeight) {
        if (kbdType == 0 || kbdType == 2 || kbdType == 7) {
            if (trimmed.length() == 1 && trimmed.charAt(0) >= 'A' && trimmed.charAt(0) <= 'Z') {
                if (!isUpperCase(kbdType)) UPPER_CASE.put(kbdType, Boolean.TRUE);
            } else if (trimmed.length() == 1 && trimmed.charAt(0) >= 'a' && trimmed.charAt(0) <= 'z') {
                if (isUpperCase(kbdType)) UPPER_CASE.put(kbdType, Boolean.FALSE);
            }
        }
        if (rect.width() < 12 || rect.height() < 12) return;
        if (viewWidth > 0 && viewHeight > 0) {
            // Small secondary captions drawn inside a key are not key rectangles.
            if (rect.width() < viewWidth * 0.035f || rect.height() < viewHeight * 0.07f) {
                return;
            }
        }
        Entry[] board = KEYS.get(kbdType);
        if (board != null && board[code] != null && board[code].rect.equals(rect)) return;
        // Geometry changes are uncommon. Only copy on a real layout change.
        synchronized (KEYS) {
            board = KEYS.get(kbdType);
            Entry[] next = board == null ? new Entry['Z' + 1] : board.clone();
            next[code] = new Entry(code, new Rect(rect));
            KEYS.put(kbdType, next);
            RuntimeBootstrap.publishThemeKey(kbdType, normalizeCaption(trimmed), next[code].rect);
        }
    }

    public static int lookup(int kbdType, int x, int y) {
        Entry[] board = KEYS.get(kbdType);
        if (board == null) return 0;
        for (int i = '0'; i < board.length; i++) {
            Entry e = board[i];
            if (e != null && e.rect.contains(x, y)) return e.code;
        }
        return 0;
    }

    public static void clear() {
        KEYS.clear();
        UPPER_CASE.clear();
    }

    private static final Map<Integer, Boolean> UPPER_CASE = new ConcurrentHashMap<>();

    public static boolean isUpperCase(int kbdType) {
        return Boolean.TRUE.equals(UPPER_CASE.get(kbdType));
    }

    /** Returns the key whose main-caption rectangle owns the supplied point. */
    public static int ownerAt(int kbdType, int x, int y) {
        Entry owner = nearestEntry(kbdType, x, y);
        return owner == null ? 0 : owner.code;
    }

    /** Returns a copy of the owning main-caption rectangle, or null. */
    public static Rect ownerRectAt(int kbdType, int x, int y) {
        Entry owner = nearestEntry(kbdType, x, y);
        return owner == null ? null : new Rect(owner.rect);
    }

    static Entry nearestEntry(int kbdType, int x, int y) {
        Entry[] board = KEYS.get(kbdType);
        if (board == null) return null;
        Entry best = null;
        long bestDistance = Long.MAX_VALUE;
        for (int i = '0'; i < board.length; i++) {
            Entry e = board[i];
            if (e == null) continue;
            Rect rect = e.rect;
            if (rect.contains(x, y)) return e;
            long dx = (long) rect.centerX() - x;
            long dy = (long) rect.centerY() - y;
            long distance = dx * dx + dy * dy;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = e;
            }
        }
        if (best == null) return null;
        long reach = Math.max(best.rect.width(), best.rect.height());
        return bestDistance <= reach * reach ? best : null;
    }

    static final class Entry {
        final int code;
        final Rect rect; // read only, never expose outside the runtime
        Entry(int code, Rect rect) {
            this.code = code;
            this.rect = rect;
        }
    }

    public static boolean isMainCaption(int kbdType, String text) {
        if (text == null) return false;
        String trimmed = text.trim();
        return isMainKey(kbdType, keycodeForText(trimmed), trimmed.length());
    }

    static boolean isMainKey(int board, int code, int length) {
        if (code == 0) return false;
        if (board == 1) return length > 1; // T9 groups, never their digit badges
        if (board == 11) return length == 1 && code <= '9';
        return (board == 0 || board == 2 || board == 7) && code >= 'A';
    }

    public static String normalizeCaption(String raw) {
        if (raw == null) return "";
        String text = raw.trim();
        if (text.length() == 1) {
            char c = text.charAt(0);
            if (c >= 'A' && c <= 'Z') return LETTERS[c - 'A'];
            return text;
        }
        String upper = text.toUpperCase(Locale.ROOT);
        switch (upper) {
            case "@#":
            case "ABC":
            case "DEF":
            case "GHI":
            case "JKL":
            case "MNO":
            case "PQRS":
            case "TUV":
            case "WXYZ":
                return upper;
            default:
                return text;
        }
    }

    public static int keycodeForText(String raw) {
        if (raw == null) return 0;
        String text = raw.trim();
        if (text.length() == 1) {
            char c = text.charAt(0);
            if (c >= '0' && c <= '9') return c;
            if (c >= 'A' && c <= 'Z') return c;
            if (c >= 'a' && c <= 'z') return c - 'a' + 'A';
            return 0;
        }
        switch (text.toUpperCase(Locale.ROOT)) {
            case "@#": return 49;
            case "ABC": return 50;
            case "DEF": return 51;
            case "GHI": return 52;
            case "JKL": return 53;
            case "MNO": return 54;
            case "PQRS": return 55;
            case "TUV": return 56;
            case "WXYZ": return 57;
            default: return 0;
        }
    }

}
