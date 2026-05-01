/*
 * Decompiled with CFR 0.152.
 */
package jagtheora.theora;

import jagtheora.misc.SimplePeer;

public class Frame
extends SimplePeer {
    public int a;
    public int b;
    public int[] pixels;

    public Frame(int n, int n2) {
        this.b = n2;
        this.a = n;
        this.pixels = new int[this.a * this.b];
        return;
    }

    protected final void clear() {

    }

    private static final void init() {

    }

    static {
        Frame.init();
    }
}

