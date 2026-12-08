package uz.dukeengine.core.data;

import java.io.IOException;
import java.net.URL;
import java.util.Enumeration;
import java.util.concurrent.locks.LockSupport;

/**
 * JDK calls a browser's class library (TeaVM) lacks, behind one door its build replaces: there a spin is a no-op, a
 * park a sleep, a loader enumerates nothing and a jar has no version.
 */
public final class Jdk {

    private Jdk() {
    }

    /** As {@code Thread.onSpinWait}. */
    public static void spinWait() {
        Thread.onSpinWait();
    }

    /** As {@code LockSupport.parkNanos}: the thread waits about {@code nanos} without holding a core. */
    public static void park(long nanos) {
        LockSupport.parkNanos(nanos);
    }

    /**
     * Whether {@link #park} wakes about on time here. shortcut: macOS is taken to say no, since its CI runners wake a
     * 21 ms park after 60 to 70 ms; measure on a real Mac and park there too if it keeps time.
     */
    public static boolean parks() {
        return !System.getProperty("os.name", "").startsWith("Mac");
    }

    /** As {@code ClassLoader.getResources}. */
    public static Enumeration<URL> resources(ClassLoader loader, String path) throws IOException {
        return loader.getResources(path);
    }

    /** As {@code Package.getImplementationVersion} of {@code type}'s package; null where there is none. */
    public static String implementationVersion(Class<?> type) {
        var in = type.getPackage();
        return in == null ? null : in.getImplementationVersion();
    }
}
