package work.doubao.gesture.runtime;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReferenceArray;

/** One snapshot per configuration change. Never retain a View or editor here. */
final class KeyboardConfig {
    final Map<String, String> values;
    private final AtomicReferenceArray<Key> keys = new AtomicReferenceArray<>('Z' + 1);
    private final PaletteColors.Value symbolLight, symbolDark;
    final float swipeDp, horizontalDp, verticalDp;
    final boolean labels, symbols;

    KeyboardConfig(Map<String, String> values) {
        this.values = values;
        symbolLight = PaletteColors.parse(values.get("swipe_symbol_color_light"), null);
        symbolDark = PaletteColors.parse(values.get("swipe_symbol_color_dark"), null);
        swipeDp = distance("swipe_down_threshold", 30f);
        horizontalDp = distance("move_threshold_lr", 15f);
        verticalDp = distance("move_threshold_ud", 25f);
        labels = "true".equals(values.get("show_swipe_label"));
        boolean found = false;
        for (String name : values.keySet()) {
            if (name.startsWith("swipe_symbol_display_") || (name.startsWith("swipe_symbol_")
                    && name.length() > "swipe_symbol_".length()
                    && Character.isDigit(name.charAt("swipe_symbol_".length())))) {
                found = true;
                break;
            }
        }
        symbols = found;
    }

    private float distance(String name, float fallback) {
        String raw = values.get(name);
        if (raw == null) return fallback;
        try {
            float value = Float.parseFloat(raw);
            return Float.isFinite(value) ? Math.max(1f, value) : fallback;
        } catch (NumberFormatException ignored) { return fallback; }
    }

    Key key(int code) {
        if (code <= 0 || code >= keys.length()) return Key.EMPTY;
        Key cached = keys.get(code);
        if (cached != null) return cached;
        Key parsed = new Key(values, code, symbolLight, symbolDark);
        keys.set(code, parsed);
        return parsed;
    }

    static final class Key {
        static final Key EMPTY = new Key(java.util.Collections.emptyMap(), 0, null, null);
        final String action, symbol, display;
        private final String englishSymbol, englishDisplay;
        final int offsetX, offsetY, size;
        final Integer light, dark;
        private final PaletteColors.Value lightValue, darkValue;

        Key(Map<String, String> values, int code, PaletteColors.Value globalLight, PaletteColors.Value globalDark) {
            String custom = values.get("swipe_custom_command_" + code);
            action = custom != null ? custom : values.getOrDefault(String.valueOf(code), "");
            symbol = values.getOrDefault("swipe_symbol_" + code, "");
            display = values.getOrDefault("swipe_symbol_display_" + code, symbol);
            englishSymbol = SwipeSymbols.forEnglish(symbol);
            englishDisplay = SwipeSymbols.forEnglish(display);
            if (display.isEmpty()) {
                offsetX = offsetY = size = 0;
                light = dark = null;
                lightValue = darkValue = null;
                return;
            }
            offsetX = integer(values.get("swipe_symbol_offset_x_" + code));
            offsetY = integer(values.get("swipe_symbol_offset_y_" + code));
            int perKey = integer(values.get("swipe_symbol_size_" + code));
            size = perKey > 0 ? perKey : integer(values.get("swipe_symbol_size"));
            lightValue = PaletteColors.parse(values.get("swipe_symbol_color_light_" + code), globalLight);
            darkValue = PaletteColors.parse(values.get("swipe_symbol_color_dark_" + code), globalDark);
            light = lightValue == null ? null : lightValue.literal;
            dark = darkValue == null ? null : darkValue.literal;
        }

        String symbol(int kbdType) {
            return KeyMap.isEnglishBoard(kbdType) ? englishSymbol : symbol;
        }

        String display(int kbdType) {
            return KeyMap.isEnglishBoard(kbdType) ? englishDisplay : display;
        }

        private static int integer(String value) {
            if (value == null) return 0;
            try { return Integer.parseInt(value); }
            catch (NumberFormatException ignored) { return 0; }
        }

        Integer color(boolean night) {
            PaletteColors.Value value = night ? darkValue : lightValue;
            return value == null ? null : value.resolve(Bridge.context(), night);
        }
    }
}
