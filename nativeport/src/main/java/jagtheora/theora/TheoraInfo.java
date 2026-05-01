/*
 * Decompiled with CFR 0.152.
 */
package jagtheora.theora;

import jagtheora.misc.SimplePeer;

public class TheoraInfo
extends SimplePeer {
    public int colourSpace;
    public byte versionSubMinor;
    public int fpsNumerator;
    public int pixelFormat;
    public int picY;
    public int aspectDenominator;
    public int picWidth;
    public byte versionMinor;
    public int picX;
    public int picHeight;
    public int fpsDenominator;
    public byte versionMajor;
    public int frameWidth;
    public int aspectNumerator;
    public int frameHeight;

    protected final void clear() {

    }

    private static final void initFields() {

    }

    private final void init() {

    }

    public TheoraInfo() {
        this.init();
        if (this.b()) {
            throw new IllegalStateException();
        }
    }

    static {
        TheoraInfo.initFields();
    }
}

