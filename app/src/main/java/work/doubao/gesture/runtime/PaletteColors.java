package work.doubao.gesture.runtime;

import android.content.Context;
import android.graphics.Color;
import android.os.Build;

/** System palette colors shared by immutable keyboard configuration snapshots. */
public final class PaletteColors {
    private static volatile Object version = new Object();

    private PaletteColors() {}

    /** Wallpaper overlays can change without replacing a keyboard preference snapshot. */
    public static void invalidate() {
        version = new Object();
    }

    static Value parse(String raw, Value fallback) {
        if (raw == null || raw.isEmpty() || "none".equals(raw)) return fallback;
        if (!raw.startsWith("monet:")) {
            try {
                return new Value(Color.parseColor(raw), null, 255, fallback);
            } catch (IllegalArgumentException ignored) {
                return fallback;
            }
        }
        String[] parts = raw.split(":", -1);
        if (parts.length < 2 || parts.length > 3 || parts[1].isEmpty()) return fallback;
        int alpha = 255;
        if (parts.length == 3) {
            if (parts[2].isEmpty() || parts[2].length() > 2) return fallback;
            try {
                alpha = Integer.parseInt(parts[2], 16);
                if (alpha < 0 || alpha > 255) return fallback;
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return new Value(null, parts[1], alpha, fallback);
    }

    static final class Value {
        final Integer literal;
        private final String resourceName;
        private final int alpha;
        private final Value fallback;
        private volatile Resolved cached;

        private Value(Integer literal, String resourceName, int alpha, Value fallback) {
            this.literal = literal;
            this.resourceName = resourceName;
            this.alpha = alpha;
            this.fallback = fallback;
        }

        Integer resolve(Context context, boolean night) {
            if (literal != null) return literal;
            if (context == null || Build.VERSION.SDK_INT < 31) return fallback(context, night);
            Object current = version;
            Resolved value = cached;
            if (value == null || value.version != current || value.context != context || value.night != night) {
                Integer color = null;
                try {
                    int id = context.getResources().getIdentifier(resourceName, "color", "android");
                    if (id != 0) color = (context.getColor(id) & 0xffffff) | (alpha << 24);
                } catch (RuntimeException ignored) {
                    // Missing host resources leave the original symbol color available.
                }
                value = new Resolved(context, night, current, color);
                cached = value;
            }
            return value.color != null ? value.color : fallback(context, night);
        }

        private Integer fallback(Context context, boolean night) {
            return fallback == null ? null : fallback.resolve(context, night);
        }
    }

    private static final class Resolved {
        final Context context;
        final boolean night;
        final Object version;
        final Integer color;

        Resolved(Context context, boolean night, Object version, Integer color) {
            this.context = context;
            this.night = night;
            this.version = version;
            this.color = color;
        }
    }
}
