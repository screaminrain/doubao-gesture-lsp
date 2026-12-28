package work.doubao.gesture.runtime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.view.inputmethod.InputConnection;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.lang.reflect.Method;

@RunWith(RobolectricTestRunner.class)
public class BridgeCommitTextTest {

    public static class FakeImeService {
        private final InputConnection connection;

        public FakeImeService(InputConnection connection) {
            this.connection = connection;
        }

        public InputConnection getCurrentInputConnection() {
            return connection;
        }
    }

    public static class ThrowingWrapperService extends FakeImeService {
        public ThrowingWrapperService(InputConnection connection) {
            super(connection);
        }

        public Object M() {
            throw new IllegalStateException("M unavailable");
        }
    }

    public static class NonConnectionWrapperService extends FakeImeService {
        public NonConnectionWrapperService(InputConnection connection) {
            super(connection);
        }

        public Object M() {
            return "not an InputConnection";
        }
    }

    public static class NullFallbackService {
        public InputConnection getCurrentInputConnection() {
            return null;
        }
    }

    private static Object newHiddenConnection() throws Exception {
        Class<?> clazz = Class.forName("work.doubao.gesture.testsupport.HiddenInputConnection");
        var ctor = clazz.getDeclaredConstructor(View.class);
        ctor.setAccessible(true);
        return ctor.newInstance(new View(RuntimeEnvironment.getApplication()));
    }

    private static Object readProperty(Object target, String methodName) throws Exception {
        Method method = target.getClass().getDeclaredMethod(methodName);
        method.setAccessible(true);
        return method.invoke(target);
    }

    @Test
    public void commitsThroughInterfaceOnPackagePrivateConnection() throws Exception {
        Object hidden = newHiddenConnection();
        InputConnection ic = (InputConnection) hidden;

        // Reproduce original failure: invoking on the package-private class fails access check.
        assertThrows(IllegalAccessException.class, () ->
                ic.getClass().getMethod("commitText", CharSequence.class, int.class)
                        .invoke(ic, "7", 1));

        assertTrue(Bridge.commitText(ic, "7"));
        assertEquals("7", readProperty(hidden, "lastCommittedText"));
        assertEquals(1, readProperty(hidden, "lastNewCursorPosition"));
    }

    @Test
    public void commitTextHandlesInvalidArgsReturnValueAndExceptions() throws Exception {
        Object hidden = newHiddenConnection();
        InputConnection ic = (InputConnection) hidden;
        assertFalse(Bridge.commitText(null, "7"));
        assertFalse(Bridge.commitText(ic, null));
        assertFalse(Bridge.commitText(ic, ""));
        assertNull(readProperty(hidden, "lastCommittedText"));

        Method setter = hidden.getClass().getDeclaredMethod("setCommitResult", boolean.class);
        setter.setAccessible(true);
        setter.invoke(hidden, false);
        assertFalse(Bridge.commitText(ic, "8"));

        Method failureSetter = hidden.getClass()
                .getDeclaredMethod("setCommitFailure", RuntimeException.class);
        failureSetter.setAccessible(true);
        failureSetter.invoke(hidden, new IllegalStateException("dead"));
        assertFalse(Bridge.commitText(ic, "9"));
    }

    @Test
    public void resolveFallsBackWhenMIsMissingThrowsOrReturnsNonConnection() throws Exception {
        Object hidden = newHiddenConnection();
        InputConnection ic = (InputConnection) hidden;

        assertSame(ic, Bridge.resolveInputConnection(new FakeImeService(ic)));
        assertSame(ic, Bridge.resolveInputConnection(new ThrowingWrapperService(ic)));
        assertSame(ic, Bridge.resolveInputConnection(new NonConnectionWrapperService(ic)));
        assertNull(Bridge.resolveInputConnection(new NullFallbackService()));
        assertNull(Bridge.resolveInputConnection(null));
    }
}
