/*
 * Decompiled with CFR 0.152.
 */
package jaclib.hardware_info;

// Hardware-info introspection used by the launcher for crash reports. Linux/standalone
// has no DXDiag; populate with JDK-derived fallbacks so callers receive non-null arrays.
public class HardwareInfo {
    public static final String[][] getDXDiagDisplayDevicesProps() {
        return new String[0][];
    }

    public static final int[] getCPUInfo() {
        return new int[]{Runtime.getRuntime().availableProcessors(), 0, 0, 0};
    }

    public static final String[] getOpenGLProps() {
        return new String[0];
    }

    public static final String[] getDXDiagSystemProps() {
        String osName = System.getProperty("os.name", "");
        String osVer = System.getProperty("os.version", "");
        String arch = System.getProperty("os.arch", "");
        return new String[]{osName, osVer, arch};
    }
}

