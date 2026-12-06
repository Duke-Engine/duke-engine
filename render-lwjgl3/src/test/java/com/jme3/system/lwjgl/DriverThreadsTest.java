package com.jme3.system.lwjgl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.Platform;

class DriverThreadsTest {

    private static final String NAME = "__GL_THREADED_OPTIMIZATIONS";
    private static final Linker LINKER = Linker.nativeLinker();

    private static MethodHandle libc(String name, FunctionDescriptor descriptor) {
        return LINKER.downcallHandle(LINKER.defaultLookup().find(name).orElseThrow(), descriptor);
    }

    /** The process's own environment, as the driver reads it (System.getenv is a copy from the start). */
    private static String getenv() throws Throwable {
        try (var arena = Arena.ofConfined()) {
            var value = (MemorySegment) libc("getenv", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS))
                    .invokeExact(arena.allocateFrom(NAME));
            return value.equals(MemorySegment.NULL) ? null : value.reinterpret(Long.MAX_VALUE).getString(0);
        }
    }

    @Test
    void offUnlessThePlayerChose() throws Throwable {
        assumeTrue(Platform.get() == Platform.LINUX);
        try (var arena = Arena.ofConfined()) {
            int unset = (int) libc("unsetenv", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS))
                    .invokeExact(arena.allocateFrom(NAME));
            assertEquals(0, unset);
            LwjglWindow.driverThreadsOff();
            assertEquals("0", getenv());

            int set = (int) libc("setenv", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS,
                    ValueLayout.ADDRESS, ValueLayout.JAVA_INT)).invokeExact(arena.allocateFrom(NAME), arena.allocateFrom("1"), 1);
            assertEquals(0, set);
            LwjglWindow.driverThreadsOff();
            assertEquals("1", getenv());
        }
    }
}
