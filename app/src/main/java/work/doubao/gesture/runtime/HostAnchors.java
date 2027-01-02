package work.doubao.gesture.runtime;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.view.ViewGroup;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves host classes, methods, fields and resource ids across Doubao IME
 * 1.5.11 (versionCode 100511012) and 1.5.13 (versionCode 100513012).
 */
public final class HostAnchors {
    public static final String TARGET_PACKAGE = "com.bytedance.android.doubaoime";

    private static final Map<String, Method> METHOD_CACHE = new HashMap<>();
    /**
     * Field lookups used on every gesture/action path (isTranslateBoxVisible,
     * TextEditPanel).  They are keyed by the concrete host Class, read
     * lock-free from ConcurrentHashMap, and never rebuild a string key.
     * MISSING_FIELD records a failed lookup so it is not retried on every call.
     */
    private static final Object MISSING_FIELD = new Object();
    private static final Map<Class<?>, Object> ROOT_FIELD_CACHE = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Object> KEYBOARD_FIELD_CACHE = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Object> PHRASE_FIELD_CACHE = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Object> TRANSLATE_FIELD_CACHE = new ConcurrentHashMap<>();

    private HostAnchors() {
    }

    public static Class<?> loadFirst(ClassLoader loader, String... names) throws ClassNotFoundException {
        ClassNotFoundException last = null;
        for (String name : names) {
            try {
                return Class.forName(name, true, loader);
            } catch (Throwable error) {
                last = error instanceof ClassNotFoundException
                        ? (ClassNotFoundException) error : new ClassNotFoundException(name, error);
            }
        }
        throw last != null ? last : new ClassNotFoundException("no class candidates");
    }

    public static Method methodBySignature(Class<?> type, Class<?> returnType, Class<?>... params) {
        for (Method m : type.getDeclaredMethods()) {
            if (!java.util.Arrays.equals(m.getParameterTypes(), params)) continue;
            if (returnType != null && m.getReturnType() != returnType) continue;
            try {
                m.setAccessible(true);
                return m;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /** InputViewRoot method showing a sub panel: (ViewGroup, boolean)V. */
    public static Method showSubViewMethod(Class<?> ivrClass) {
        synchronized (METHOD_CACHE) {
            String key = ivrClass.getName() + "#showSubView";
            if (METHOD_CACHE.containsKey(key)) return METHOD_CACHE.get(key);
            Method found = null;
            for (String name : new String[]{"Q0", "L0"}) {
                try {
                    Method m = ivrClass.getDeclaredMethod(name, ViewGroup.class, boolean.class);
                    if (m.getReturnType() == void.class) {
                        found = m;
                        break;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (found == null) {
                List<Method> candidates = new ArrayList<>();
                for (Method m : ivrClass.getDeclaredMethods()) {
                    if (m.getParameterTypes().length == 2
                            && m.getParameterTypes()[0] == ViewGroup.class
                            && m.getParameterTypes()[1] == boolean.class
                            && m.getReturnType() == void.class) {
                        candidates.add(m);
                    }
                }
                if (candidates.size() == 1) found = candidates.get(0);
            }
            if (found != null) found.setAccessible(true);
            METHOD_CACHE.put(key, found);
            return found;
        }
    }

    /** InputViewRoot toolbar height helper: ()I. */
    public static Method toolbarHeightMethod(Class<?> ivrClass) {
        synchronized (METHOD_CACHE) {
            String key = ivrClass.getName() + "#toolbarHeight";
            if (METHOD_CACHE.containsKey(key)) return METHOD_CACHE.get(key);
            Method found = null;
            for (String name : new String[]{"E", "H"}) {
                try {
                    Method m = ivrClass.getDeclaredMethod(name);
                    if (m.getReturnType() == int.class) {
                        found = m;
                        break;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (found != null) found.setAccessible(true);
            METHOD_CACHE.put(key, found);
            return found;
        }
    }

    /** InputViewRoot method hiding/showing panels: (boolean, int, boolean, Function0)V. */
    public static Method hidePanelMethod(Class<?> ivrClass) {
        synchronized (METHOD_CACHE) {
            String key = ivrClass.getName() + "#hidePanel";
            if (METHOD_CACHE.containsKey(key)) return METHOD_CACHE.get(key);
            Method found = null;
            for (String name : new String[]{"S0", "N0"}) {
                for (Method m : ivrClass.getDeclaredMethods()) {
                    if (!m.getName().equals(name)) continue;
                    Class<?>[] types = m.getParameterTypes();
                    if (types.length == 4 && types[0] == boolean.class && types[1] == int.class
                            && types[2] == boolean.class && isFunction0Interface(types[3])) {
                        found = m;
                        break;
                    }
                }
                if (found != null) break;
            }
            if (found == null) {
                for (Method m : ivrClass.getDeclaredMethods()) {
                    Class<?>[] types = m.getParameterTypes();
                    if (types.length == 4 && types[0] == boolean.class && types[1] == int.class
                            && types[2] == boolean.class && isFunction0Interface(types[3])) {
                        found = m;
                        break;
                    }
                }
            }
            if (found != null) found.setAccessible(true);
            METHOD_CACHE.put(key, found);
            return found;
        }
    }

    private static boolean isFunction0Interface(Class<?> type) {
        if (!type.isInterface() || type.getName().startsWith("android.")) return false;
        for (Method m : type.getMethods()) {
            if ("invoke".equals(m.getName()) && m.getParameterTypes().length == 0) return true;
        }
        return false;
    }

    /**
     * Builds the completion callback for hidePanelMethod via JDK Proxy so we do
     * not depend on obfuscated lambda classes (v2 / t2) or Kotlin Unit classes.
     */
    public static Object hidePanelCallback(Class<?> callbackInterface, Object inputRoot, boolean showBar) {
        final Method setBarVisible = methodBySignature(inputRoot.getClass(),
                void.class, boolean.class, String.class);
        return Proxy.newProxyInstance(callbackInterface.getClassLoader(),
                new Class<?>[]{callbackInterface}, (proxy, method, args) -> {
                    if ("equals".equals(method.getName())) return proxy == args[0];
                    if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                    if ("toString".equals(method.getName())) return "DoubaoGestureHideCallback";
                    try {
                        if (setBarVisible != null) {
                            setBarVisible.invoke(inputRoot, showBar, "showClipboardHistoryView");
                        }
                    } catch (Throwable ignored) {
                    }
                    return null;
                });
    }

    public static Object readField(Object target, Field field) {
        if (target == null || field == null) return null;
        try {
            return field.get(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Field cachedField(Map<Class<?>, Object> cache, Class<?> type, Field field) {
        Object value = field != null ? field : MISSING_FIELD;
        Object previous = cache.putIfAbsent(type, value);
        return previous instanceof Field ? (Field) previous : (previous == null ? field : null);
    }

    /** Main InputViewRoot field on InputView: d (1.5.11) -> h (1.5.13). */
    public static Object mainInputViewRoot(Object inputView) {
        if (inputView == null) return null;
        Class<?> type = inputView.getClass();
        Object cached = ROOT_FIELD_CACHE.get(type);
        if (cached == null) {
            Field f = null;
            String[] order = inputView instanceof android.view.View
                    && isAtLeast(((android.view.View) inputView).getContext(), 100512000)
                    ? new String[]{"h", "d"} : new String[]{"d", "h"};
            for (String name : order) {
                try {
                    Field c = type.getDeclaredField(name);
                    if (c.getType().getName().equals(
                            "com.bytedance.android.input.keyboard.areacontrol.InputViewRoot")) {
                        c.setAccessible(true);
                        f = c;
                        break;
                    }
                } catch (Throwable ignored) {
                }
            }
            cached = cachedField(ROOT_FIELD_CACHE, type, f);
        }
        return readField(inputView, cached instanceof Field ? (Field) cached : null);
    }

    /** Main KeyboardView field on InputViewRoot: o (1.5.11) -> p (1.5.13). */
    public static Object ivrKeyboardView(Object ivr) {
        if (ivr == null) return null;
        Class<?> type = ivr.getClass();
        Object cached = KEYBOARD_FIELD_CACHE.get(type);
        if (cached == null) {
            Field f = findTypedField(type, "KeyboardView", "p", "o");
            cached = cachedField(KEYBOARD_FIELD_CACHE, type, f);
        }
        return readField(ivr, cached instanceof Field ? (Field) cached : null);
    }

    /** Shared ClipboardCommonPhraseContainer field on InputViewRoot: e1 (1.5.11) -> g1 (1.5.13). */
    public static Object ivrCommonPhraseContainer(Object ivr) {
        if (ivr == null) return null;
        Class<?> type = ivr.getClass();
        Object cached = PHRASE_FIELD_CACHE.get(type);
        if (cached == null) {
            Field f = findTypedField(type, "ClipboardCommonPhraseContainer", "g1", "e1");
            cached = cachedField(PHRASE_FIELD_CACHE, type, f);
        }
        return readField(ivr, cached instanceof Field ? (Field) cached : null);
    }

    /** Translate-box visibility boolean on InputViewRoot: s (1.5.11) -> t (1.5.13). */
    public static boolean ivrTranslateVisible(Object ivr) {
        if (ivr == null) return false;
        Class<?> type = ivr.getClass();
        Object cached = TRANSLATE_FIELD_CACHE.get(type);
        if (cached == null) {
            Field f = null;
            String[] order = ivr instanceof android.view.View
                    && isAtLeast(((android.view.View) ivr).getContext(), 100512000)
                    ? new String[]{"t", "s"} : new String[]{"s", "t"};
            for (String name : order) {
                try {
                    Field c = type.getDeclaredField(name);
                    if (c.getType() == boolean.class) {
                        c.setAccessible(true);
                        f = c;
                        break;
                    }
                } catch (Throwable ignored) {
                }
            }
            cached = cachedField(TRANSLATE_FIELD_CACHE, type, f);
        }
        return Boolean.TRUE.equals(readField(ivr, cached instanceof Field ? (Field) cached : null));
    }

    private static Field findTypedField(Class<?> type, String suffix, String... preferred) {
        for (String name : preferred) {
            try {
                Field c = type.getDeclaredField(name);
                if (c.getType().getName().endsWith(suffix)) {
                    c.setAccessible(true);
                    return c;
                }
            } catch (Throwable ignored) {
            }
        }
        for (Field c : type.getDeclaredFields()) {
            if (!Modifier.isStatic(c.getModifiers()) && c.getType().getName().endsWith(suffix)) {
                c.setAccessible(true);
                return c;
            }
        }
        return null;
    }

    public static int resId(Context context, String name, String type, int fallback) {
        if (context == null || name == null) return fallback;
        try {
            int id = context.getResources().getIdentifier(name, type, TARGET_PACKAGE);
            return id != 0 ? id : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    public static boolean isAtLeast(Context context, int versionCodeThreshold) {
        if (context == null) return false;
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(TARGET_PACKAGE, 0);
            long vc = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                    ? info.getLongVersionCode() : info.versionCode;
            return vc >= versionCodeThreshold;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static Method declaredMethodAny(Class<?> type, Class<?>[] params, String... names) {
        for (String name : names) {
            try {
                Method m = type.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    public static Field declaredFieldAny(Class<?> type, Class<?> expectedType, String... names) {
        for (String name : names) {
            try {
                Field f = type.getDeclaredField(name);
                if (expectedType == null || f.getType() == expectedType) {
                    f.setAccessible(true);
                    return f;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }
}
