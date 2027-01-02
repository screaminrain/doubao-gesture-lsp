package work.doubao.gesture.runtime;

import android.content.Context;
import android.os.SystemClock;
import android.util.Log;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;

import java.lang.reflect.Field;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Adapter between the recovered donor runtime (loaded in a child DexClassLoader)
 * and the LSPosed legacy Xposed bridge.  The donor's LSHook used LSPlant's native
 * trampoline; its patched doHook() now calls install() below.
 */
public final class Bridge {
    public static final String TAG = "DoubaoGesture";

    private static volatile KeyboardConfig keyboard = new KeyboardConfig(java.util.Collections.emptyMap());
    private static final ThreadLocal<ArrayDeque<Boolean>> AFTER_STACK =
            ThreadLocal.withInitial(ArrayDeque::new);

    public static final AtomicInteger hookAttempts = new AtomicInteger();
    public static final AtomicInteger hookInstalled = new AtomicInteger();
    public static final AtomicInteger hookFailed = new AtomicInteger();
    public static final AtomicInteger callbackErrors = new AtomicInteger();
    private static volatile String lastError = "";

    private static volatile int currentKeycode;
    private static volatile boolean swipeInProgress;
    private static volatile Context appContext;
    private static volatile Object cachedJni;
    private static volatile Method mGetKeyboardJni;
    private static volatile Method mGetCurrentKbdType;
    private static volatile Method mStopAndCommit;
    private static volatile Method mCommitSymbol;
    private static volatile Method mGetService;
    private static volatile Method mGetInputConnection;
    private static volatile Field mImeInputViewField;
    private static volatile Method mGetInternalEditorIc;
    private static volatile Method mHasPreedit;
    private static volatile int kbdTypeCache = -2;
    private static volatile long kbdTypeAt;

    private Bridge() {
    }

    public static void attachContext(Context context) {
        if (context != null) {
            appContext = context.getApplicationContext() != null
                    ? context.getApplicationContext() : context;
        }
    }

    public static Context context() {
        return appContext;
    }

    public static void log(String message) {
        try {
            Log.i(TAG, message);
        } catch (Throwable ignored) {
        }
    }

    public static void logError(String message, Throwable error) {
        lastError = message + ": " + error;
        try {
            Log.e(TAG, message, error);
        } catch (Throwable ignored) {
        }
    }

    public static String diagnostics() {
        return "hooks=" + hookInstalled.get() + "/" + hookAttempts.get()
                + " failed=" + hookFailed.get() + " callbackErrors=" + callbackErrors.get()
                + (lastError.isEmpty() ? "" : " last=" + lastError);
    }

    // ---------------------------------------------------------------------
    // Called by the patched swipe.LSHook.doHook(Member, LSHook, Method).
    // ---------------------------------------------------------------------
    public static Object install(Member target, Object hookObject) {
        if (!(target instanceof Method) && !(target instanceof Constructor)) {
            return null;
        }
        if (hookObject == null) {
            return null;
        }
        hookAttempts.incrementAndGet();
        final String tag = stringField(hookObject, "tag", "?");
        if (!HookPolicy.allow(tag)) {
            log("skip hook " + tag);
            return null;
        }
        final Member targetMember = target;
        final boolean targetStatic = targetMember instanceof Method
                && Modifier.isStatic(targetMember.getModifiers());
        final Class<?> targetReturnType = targetMember instanceof Method
                ? ((Method) targetMember).getReturnType() : void.class;
        try {
            // Cache the donor hook's callback objects and reflective methods
            // once at installation time.  Looking them up in every key frame
            // was a major source of typing latency.
            final int expectedArity = intField(hookObject, "expectedArity", -1);
            final Object beforeCallback = field(hookObject, "before");
            final Object afterCallback = field(hookObject, "after");
            // Resolve the donor's reflective callback surface once.  The old
            // invokeBefore() walked getMethods()/getDeclaredConstructor() and
            // looked up both Decision fields on every hooked call (i.e. on
            // every key frame), even though none of them can change later.
            final BeforeInvoker beforeInvoker = beforeCallback == null
                    ? null : BeforeInvoker.create(beforeCallback);
            final Method afterMethod = afterCallback == null ? null
                    : findOneParamMethod(afterCallback.getClass(), "after");
            if (afterMethod != null) afterMethod.setAccessible(true);
            XposedBridge.hookMethod(targetMember, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    ArrayDeque<Boolean> stack = AFTER_STACK.get();
                    boolean handled = false;
                    try {
                        Object[] all = allArgs(param, targetStatic);
                        int expected = expectedArity < 0 ? all.length : expectedArity;
                        if (expected != all.length) {
                            logError("arity mismatch for " + tag + " expected=" + expected
                                    + " actual=" + all.length, new IllegalArgumentException("arity"));
                        } else if (beforeInvoker != null) {
                            Invocation invocation = beforeInvoker.invoke(all);
                            // The donor callbacks receive the live argument array and may
                            // rewrite parameters (e.g. prepareSwipeSymbol edits drawText's
                            // caption).  Propagate those edits to the real hook parameter.
                            if (!targetStatic && param.args != null) {
                                System.arraycopy(all, 1, param.args, 0, param.args.length);
                            }
                            if (invocation.handled) {
                                handled = true;
                                Object result = invocation.result;
                                if (result == null && targetReturnType.isPrimitive()
                                        && targetReturnType != void.class) {
                                    result = defaultValue(targetReturnType);
                                }
                                param.setResult(result);
                            }
                        }
                    } catch (Throwable error) {
                        callbackErrors.incrementAndGet();
                        logError("before callback failed: " + tag, unwrap(error));
                    } finally {
                        stack.push(handled);
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    ArrayDeque<Boolean> stack = AFTER_STACK.get();
                    Boolean handled = stack.isEmpty() ? null : stack.pop();
                    if (handled != null && handled) {
                        return;
                    }
                    if (param.hasThrowable()) {
                        return;
                    }
                    try {
                        if (afterCallback == null || afterMethod == null) {
                            return;
                        }
                        Object[] all = allArgs(param, targetStatic);
                        int expected = expectedArity < 0 ? all.length : expectedArity;
                        if (expected != all.length) {
                            return;
                        }
                        afterMethod.invoke(afterCallback, new Object[]{all});
                    } catch (Throwable error) {
                        callbackErrors.incrementAndGet();
                        logError("after callback failed: " + tag, unwrap(error));
                    }
                }
            });
            hookInstalled.incrementAndGet();
            log("hook installed: " + tag + " -> " + targetMember.getDeclaringClass().getName()
                    + "#" + targetMember.getName());
            return targetMember;
        } catch (Throwable error) {
            hookFailed.incrementAndGet();
            logError("hook failed: " + tag + " -> " + target, unwrap(error));
            return null;
        }
    }

    private static Object[] allArgs(XC_MethodHook.MethodHookParam param, boolean targetStatic) {
        Object[] raw = param.args == null ? new Object[0] : param.args;
        if (targetStatic) {
            return raw;
        }
        Object[] all = new Object[raw.length + 1];
        all[0] = param.thisObject;
        System.arraycopy(raw, 0, all, 1, raw.length);
        return all;
    }

    private static final class Invocation {
        boolean handled;
        Object result;
    }

    /**
     * Cached reflective surface of one donor {@code before(Object[], Decision)}
     * callback.  All lookups happen once at install time; a call only creates
     * the Decision instance and invokes the already-resolved method/fields.
     */
    private static final class BeforeInvoker {
        private final Object target;
        private final Method method;
        private final Constructor<?> decisionCtor;
        private final Field handledField;
        private final Field valueField;
        private final Throwable resolveError;

        private BeforeInvoker(Object target, Method method, Constructor<?> decisionCtor,
                              Field handledField, Field valueField, Throwable resolveError) {
            this.target = target;
            this.method = method;
            this.decisionCtor = decisionCtor;
            this.handledField = handledField;
            this.valueField = valueField;
            this.resolveError = resolveError;
        }

        static BeforeInvoker create(Object target) {
            try {
                Method method = findBeforeMethod(target.getClass());
                if (method == null) {
                    throw new NoSuchMethodException("before(Object[], Decision)");
                }
                Class<?> decisionClass = method.getParameterTypes()[1];
                Constructor<?> ctor = decisionClass.getDeclaredConstructor();
                try {
                    ctor.setAccessible(true);
                } catch (Throwable ignored) {
                }
                Field handled = decisionClass.getField("handled");
                Field value = decisionClass.getField("value");
                method.setAccessible(true);
                return new BeforeInvoker(target, method, ctor, handled, value, null);
            } catch (Throwable error) {
                return new BeforeInvoker(target, null, null, null, null, error);
            }
        }

        Invocation invoke(Object[] args) throws Exception {
            if (resolveError != null) {
                if (resolveError instanceof Exception) throw (Exception) resolveError;
                throw new RuntimeException(resolveError);
            }
            Object decision = decisionCtor.newInstance();
            method.invoke(target, args, decision);
            Invocation out = new Invocation();
            out.handled = handledField.getBoolean(decision);
            out.result = valueField.get(decision);
            return out;
        }
    }

    private static Method findBeforeMethod(Class<?> type) {
        for (Method candidate : type.getMethods()) {
            if (candidate.getName().equals("before") && candidate.getParameterTypes().length == 2) {
                return candidate;
            }
        }
        return null;
    }

    private static Method findOneParamMethod(Class<?> type, String name) {
        for (Method candidate : type.getMethods()) {
            if (candidate.getName().equals(name) && candidate.getParameterTypes().length == 1) {
                return candidate;
            }
        }
        return null;
    }

    private static Object field(Object owner, String name) throws Exception {
        Field f = owner.getClass().getField(name);
        f.setAccessible(true);
        return f.get(owner);
    }

    private static String stringField(Object owner, String name, String fallback) {
        try {
            Object value = field(owner, name);
            return value == null ? fallback : String.valueOf(value);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static int intField(Object owner, String name, int fallback) {
        try {
            Object value = field(owner, name);
            return value instanceof Number ? ((Number) value).intValue() : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static Object defaultValue(Class<?> type) {
        if (type == boolean.class) return Boolean.FALSE;
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0f;
        if (type == double.class) return 0d;
        if (type == char.class) return '\0';
        return null;
    }

    private static Throwable unwrap(Throwable error) {
        if (error instanceof InvocationTargetException && error.getCause() != null) {
            return error.getCause();
        }
        return error;
    }

    // ---------------------------------------------------------------------
    // NativeManager compatibility surface
    // ---------------------------------------------------------------------
    public static int getCurrentKeycode() {
        return currentKeycode;
    }

    public static void setCurrentKeycode(int code) {
        currentKeycode = code;
    }

    public static void resetCurrentKeycode() {
        currentKeycode = 0;
    }

    public static void setSwipeInProgress(boolean value) {
        swipeInProgress = value;
    }

    public static boolean isSwipeInProgress() {
        return swipeInProgress;
    }

    // Expose only identity to the separately loaded swipe runtime.
    public static Object configToken() {
        return keyboard;
    }

    static KeyboardConfig keyboardConfig() {
        return keyboard;
    }

    private static boolean configured(String value) {
        return value != null && !value.isEmpty() && !"none".equals(value);
    }

    // Full loads must also discard keys that disappeared during backup restore.
    public static synchronized void replaceConfig(Map<String, String> values) {
        Map<String, String> next = new HashMap<>();
        for (Map.Entry<String, String> e : values.entrySet()) {
            if (e.getKey() != null && configured(e.getValue())) next.put(e.getKey(), e.getValue());
        }
        keyboard = new KeyboardConfig(java.util.Collections.unmodifiableMap(next));
    }

    public static synchronized void putConfig(String key, String value) {
        if (key == null) return;
        String nextValue = configured(value) ? value : null;
        if (java.util.Objects.equals(keyboard.values.get(key), nextValue)) return;
        Map<String, String> next = new HashMap<>(keyboard.values);
        if (nextValue == null) next.remove(key);
        else next.put(key, nextValue);
        keyboard = new KeyboardConfig(java.util.Collections.unmodifiableMap(next));
    }

    public static boolean hasSwipeSymbols() {
        return keyboard.symbols;
    }

    public static String getConfig(String key) {
        return keyboard.values.getOrDefault(key, "none");
    }

    // ---------------------------------------------------------------------
    // Host reflection helpers (official Doubao IME 1.5.11.12 / 1.5.13.12)
    // ---------------------------------------------------------------------
    private static volatile long keyboardJniRetryAt;

    public static Object keyboardJni() {
        Object cached = cachedJni;
        if (cached != null) return cached;
        // When the host class/method is missing, do not repeat Class.forName
        // and four getMethod() lookups on every touch for a few seconds.
        if (SystemClock.uptimeMillis() < keyboardJniRetryAt) return null;
        synchronized (Bridge.class) {
            if (cachedJni != null) return cachedJni;
            if (SystemClock.uptimeMillis() < keyboardJniRetryAt) return null;
            try {
                ClassLoader loader = RuntimeBootstrap.targetLoader();
                Class<?> c = Class.forName("com.bytedance.android.doubaoime.KeyboardJni", true, loader);
                mGetKeyboardJni = c.getMethod("getKeyboardJni");
                mGetCurrentKbdType = c.getMethod("getCurrentKbdType");
                mStopAndCommit = c.getMethod("stopInputAndCommitPinyin");
                mGetService = c.getMethod("getService");
                try {
                    mCommitSymbol = c.getMethod("commitSymbol", String.class, boolean.class);
                } catch (NoSuchMethodException ignored) {
                    // Keep the existing text-commit fallback for older hosts.
                    mCommitSymbol = null;
                }
                Object value = mGetKeyboardJni.invoke(null);
                if (value != null) cachedJni = value;
                return value;
            } catch (Throwable error) {
                keyboardJniRetryAt = SystemClock.uptimeMillis() + 5000L;
                return null;
            }
        }
    }

    public static int currentKbdType() {
        long now = SystemClock.uptimeMillis();
        int cached = kbdTypeCache;
        if (cached != -2 && now - kbdTypeAt < 150L) return cached;
        return refreshKbdType();
    }

    /**
     * Drops the cached board type.  Call this right before the host may
     * switch boards (e.g. on touch up for the 123 / 返回 keys) so the next
     * draw reads the new native type instead of the previous board's.
     */
    public static void invalidateKbdType() {
        probedFamilies = 0;
        kbdTypeCache = -2;
        kbdTypeAt = 0L;
    }

    private static java.lang.ref.WeakReference<android.view.View> probedView;
    private static long probedFrame;
    private static int probedBoard;
    private static volatile int probedFamilies;

    static int checkDrawBoard(android.view.View view, int cached, int family) {
        long frame = view.getDrawingTime();
        if (frame <= 0 || cached < 0) return refreshKbdType();
        if (probedView == null || probedView.get() != view) {
            probedView = new java.lang.ref.WeakReference<>(view);
            probedFamilies = 0;
        }
        if (frame != probedFrame || cached != probedBoard) {
            probedFrame = frame;
            probedBoard = cached;
            probedFamilies = 0;
        }
        if ((probedFamilies & family) != 0) return cached;
        int fresh = refreshKbdType();
        if (fresh == cached) probedFamilies |= family;
        else probedFamilies = 0;
        return fresh;
    }

    /** Forces a native board-type read after keyboard switches. */
    public static int refreshKbdType() {
        try {
            Object jni = keyboardJni();
            if (jni == null || mGetCurrentKbdType == null) return -1;
            PerformanceDiagnostics.Session session = PerformanceDiagnostics.active;
            if (session != null) session.boardRead();
            Object value = mGetCurrentKbdType.invoke(jni);
            int type = value instanceof Integer ? (Integer) value : -1;
            kbdTypeCache = type;
            kbdTypeAt = SystemClock.uptimeMillis();
            return type;
        } catch (Throwable error) {
            return -1;
        }
    }

    public static Object imeService() {
        try {
            if (mGetService == null) keyboardJni();
            return mGetService == null ? null : mGetService.invoke(null);
        } catch (Throwable error) {
            return null;
        }
    }

    public static void stopInputAndCommitPinyin() {
        try {
            Object jni = keyboardJni();
            if (jni != null && mStopAndCommit != null) {
                mStopAndCommit.invoke(jni);
            }
        } catch (Throwable error) {
            logError("stopInputAndCommitPinyin", unwrap(error));
        }
    }

    private static volatile Method mImeConnectionWrapper;

    /** Let the host flush its pending English composition before the symbol. */
    public static boolean commitSymbol(String text) {
        if (text == null || text.isEmpty()) return false;
        try {
            Object jni = keyboardJni();
            Method commit = mCommitSymbol;
            if (jni == null || commit == null) return false;
            // false: do not append a custom swipe symbol to recent-symbol history.
            commit.invoke(jni, text, false);
            return true;
        } catch (Throwable error) {
            logError("commitSymbol", unwrap(error));
            return false;
        }
    }

    public static void commitText(String text) {
        Object service = imeService();
        if (service == null) return;
        InputConnection ic = resolveInputConnection(service);
        commitText(ic, text);
    }

    public static boolean commitText(InputConnection ic, String text) {
        if (ic == null || text == null || text.isEmpty()) return false;
        try {
            return ic.commitText(text, 1);
        } catch (Throwable error) {
            logError("commitText", unwrap(error));
            return false;
        }
    }

    public static InputConnection resolveInputConnection(Object service) {
        if (service == null) return null;
        try {
            Method wrapperMethod = mImeConnectionWrapper;
            if (wrapperMethod == null || !wrapperMethod.getDeclaringClass().isInstance(service)) {
                wrapperMethod = service.getClass().getMethod("M");
                mImeConnectionWrapper = wrapperMethod;
            }
            Object wrapper = wrapperMethod.invoke(service);
            if (wrapper instanceof InputConnection) return (InputConnection) wrapper;
        } catch (Throwable ignored) {
        }
        try {
            Method getIc = android.inputmethodservice.InputMethodService.class
                    .getMethod("getCurrentInputConnection");
            Object ic = getIc.invoke(service);
            if (ic instanceof InputConnection) return (InputConnection) ic;
        } catch (Throwable ignored) {
        }
        try {
            Method getIc = service.getClass().getMethod("getCurrentInputConnection");
            Object ic = getIc.invoke(service);
            return ic instanceof InputConnection ? (InputConnection) ic : null;
        } catch (Throwable error) {
            return null;
        }
    }

    /**
     * True when the current editor has a non-empty text selection (start != end).
     * Read-only: used before a swipe-capable key is allowed to reach the host IME,
     * so the host's ACTION_DOWN handling cannot rewrite the selected composing text.
     */
    public static boolean hasTextSelection() {
        try {
            Object service = imeService();
            if (service == null) return false;
            Method getIc = mGetInputConnection;
            if (getIc == null) {
                getIc = service.getClass().getMethod("getCurrentInputConnection");
                mGetInputConnection = getIc;
            }
            Object connection = getIc.invoke(service);
            if (!(connection instanceof InputConnection)) return false;
            PerformanceDiagnostics.Session session = PerformanceDiagnostics.active;
            long startNs = session == null ? 0 : System.nanoTime();
            ExtractedText extracted;
            try {
                extracted = ((InputConnection) connection).getExtractedText(new ExtractedTextRequest(), 0);
            } finally {
                if (session != null) session.selection(System.nanoTime() - startNs);
            }
            if (extracted == null || extracted.text == null) return false;
            int start = extracted.selectionStart;
            int end = extracted.selectionEnd;
            return start >= 0 && end >= 0 && start != end;
        } catch (Throwable error) {
            return false;
        }
    }

    /**
     * True only when pinyin is being shown inside the editor ("显示在输入框") AND
     * there is an active composing preedit.  In that specific mode, delivering
     * ACTION_DOWN to a swipe-action key lets the host's native DOWN handler
     * rewrite the composing preedit and collapse its selection.  For ordinary
     * text selections without composing preedit, real-time touch delivery is
     * safe and keeps the host's own press/up-swipe animations intact.
     */
    public static boolean hasComposingPreeditInEditor() {
        try {
            ClassLoader loader = RuntimeBootstrap.targetLoader();
            if (loader == null) return false;
            if (mImeInputViewField == null) {
                Class<?> imeClass = Class.forName("com.bytedance.android.doubaoime.ImeService", false, loader);
                mImeInputViewField = imeClass.getField("P");
            }
            Object inputView = mImeInputViewField.get(null);
            if (inputView == null) return false;
            if (mGetInternalEditorIc == null) {
                mGetInternalEditorIc = inputView.getClass().getMethod("getInternalEditorIC");
            }
            Object ic = mGetInternalEditorIc.invoke(inputView);
            if (ic == null) return false;
            if (mHasPreedit == null) {
                Class<?> jniClass = Class.forName("com.bytedance.android.doubaoime.KeyboardJni", false, loader);
                mHasPreedit = jniClass.getMethod("hasPreedit");
            }
            Object value = mHasPreedit.invoke(null);
            return value instanceof Boolean && (Boolean) value;
        } catch (Throwable error) {
            return false;
        }
    }

    public static boolean setTranslateCursorText(String before, String after) {
        try {
            Object jni = keyboardJni();
            if (jni == null) return false;
            Method a = jni.getClass().getMethod("setTextBeforeCursor", String.class);
            Method b = jni.getClass().getMethod("setTextAfterCursor", String.class);
            a.invoke(jni, before == null ? "" : before);
            b.invoke(jni, after == null ? "" : after);
            return true;
        } catch (Throwable error) {
            logError("setTranslateCursorText", unwrap(error));
            return false;
        }
    }
}
