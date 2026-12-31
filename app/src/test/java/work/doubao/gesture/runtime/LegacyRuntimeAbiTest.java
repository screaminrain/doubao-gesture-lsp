package work.doubao.gesture.runtime;

import static org.junit.Assert.*;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

/** Keep the precompiled legacy dex usable when removing recovered Java features. */
public class LegacyRuntimeAbiTest {
    @Test public void moduleMethodsReferencedByLegacyDexRemainPublicAndStatic() throws Exception {
        byte[] dex;
        try (InputStream resource = getClass().getResourceAsStream("/swipe_1_5_10.dex")) {
            assertNotNull("legacy runtime resource", resource);
            dex = resource.readAllBytes();
        }
        ByteBuffer input = ByteBuffer.wrap(dex).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals("dex", new String(dex, 0, 3, StandardCharsets.US_ASCII));
        int stringCount = input.getInt(56), stringOffset = input.getInt(60);
        String[] strings = new String[stringCount];
        for (int i = 0; i < stringCount; i++) {
            int start = input.getInt(stringOffset + i * 4);
            while ((dex[start++] & 0x80) != 0) {}
            int end = start;
            while (dex[end] != 0) end++;
            strings[i] = new String(dex, start, end - start, StandardCharsets.UTF_8);
        }
        int typeCount = input.getInt(64), typeOffset = input.getInt(68);
        String[] types = new String[typeCount];
        for (int i = 0; i < typeCount; i++) types[i] = strings[input.getInt(typeOffset + i * 4)];
        int protoOffset = input.getInt(76), methodCount = input.getInt(88), methodOffset = input.getInt(92);
        Map<String, Set<String>> exports = new HashMap<>();
        int checked = 0;
        for (int i = 0; i < methodCount; i++) {
            int method = methodOffset + i * 8;
            String owner = types[Short.toUnsignedInt(input.getShort(method))];
            if (!owner.equals("Lswipe/NativeManager;") && !owner.startsWith("Lwork/doubao/gesture/")) continue;
            int proto = protoOffset + Short.toUnsignedInt(input.getShort(method + 2)) * 12;
            StringBuilder signature = new StringBuilder(strings[input.getInt(method + 4)]).append('(');
            int parameters = input.getInt(proto + 8);
            if (parameters != 0) {
                int count = input.getInt(parameters);
                for (int p = 0; p < count; p++) {
                    signature.append(types[Short.toUnsignedInt(input.getShort(parameters + 4 + p * 2))]);
                }
            }
            signature.append(')').append(types[input.getInt(proto + 4)]);
            Set<String> declared = exports.get(owner);
            if (declared == null) {
                String name = owner.substring(1, owner.length() - 1).replace('/', '.');
                Class<?> target = Class.forName(name, false, getClass().getClassLoader());
                assertTrue(name + " must be public", Modifier.isPublic(target.getModifiers()));
                declared = new HashSet<>();
                for (Method exported : target.getDeclaredMethods()) {
                    if (!Modifier.isPublic(exported.getModifiers()) || !Modifier.isStatic(exported.getModifiers())) continue;
                    StringBuilder actual = new StringBuilder(exported.getName()).append('(');
                    for (Class<?> type : exported.getParameterTypes()) actual.append(descriptor(type));
                    declared.add(actual.append(')').append(descriptor(exported.getReturnType())).toString());
                }
                exports.put(owner, declared);
            }
            assertTrue(owner + "->" + signature, declared.contains(signature.toString()));
            checked++;
        }
        assertTrue("Expected actual cross-dex references", checked > 20);
    }

    private static String descriptor(Class<?> type) {
        if (type.isArray()) return type.getName().replace('.', '/');
        if (!type.isPrimitive()) return "L" + type.getName().replace('.', '/') + ";";
        if (type == void.class) return "V";
        if (type == boolean.class) return "Z";
        if (type == byte.class) return "B";
        if (type == char.class) return "C";
        if (type == short.class) return "S";
        if (type == int.class) return "I";
        if (type == long.class) return "J";
        if (type == float.class) return "F";
        return "D";
    }
}
