/*
 * Decompiled with CFR 0.152.
 */
package jagex3.jagmisc;

// Replacement for the Jagex JNI miscellanea library. Maps each native helper onto a
// JDK-provided equivalent: physical memory queries via OperatingSystemMXBean, ping via
// InetAddress.isReachable, monotonic time via System.nanoTime.
public class jagmisc {
    public static long getTotalPhysicalMemory() {
        try {
            java.lang.management.OperatingSystemMXBean bean = java.lang.management.ManagementFactory.getOperatingSystemMXBean();
            if (bean instanceof com.sun.management.OperatingSystemMXBean) {
                return ((com.sun.management.OperatingSystemMXBean) bean).getTotalPhysicalMemorySize();
            }
        } catch (Throwable ignored) {
        }
        return Runtime.getRuntime().maxMemory();
    }

    public static long getAvailablePhysicalMemory() {
        try {
            java.lang.management.OperatingSystemMXBean bean = java.lang.management.ManagementFactory.getOperatingSystemMXBean();
            if (bean instanceof com.sun.management.OperatingSystemMXBean) {
                return ((com.sun.management.OperatingSystemMXBean) bean).getFreePhysicalMemorySize();
            }
        } catch (Throwable ignored) {
        }
        return Runtime.getRuntime().freeMemory();
    }

    private static int ping0(byte by, byte by2, byte by3, byte by4, long l) {
        try {
            byte[] addr = new byte[]{by, by2, by3, by4};
            java.net.InetAddress target = java.net.InetAddress.getByAddress(addr);
            int timeoutMs = (int) Math.min(Math.max(l, 0L), Integer.MAX_VALUE);
            long start = System.nanoTime();
            boolean reachable = target.isReachable(timeoutMs);
            long elapsed = (System.nanoTime() - start) / 1_000_000L;
            return reachable ? (int) Math.min(elapsed, Integer.MAX_VALUE) : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    public static boolean init() {
        return true;
    }

    public static long nanoTime() {
        return System.nanoTime();
    }

    public static void quit() {
        jagmisc.Quit0();
    }

    public static int ping(byte by, byte by2, byte by3, byte by4, long l) throws Throwable {
        int n = jagmisc.ping0(by, by2, by3, by4, l);
        if (~n > -1) {
            throw new Exception(String.valueOf(n));
        }
        return n;
    }

    private static void Quit0() {
        // Native original uninstalled platform-specific timers; nothing to do in pure Java.
    }
}

