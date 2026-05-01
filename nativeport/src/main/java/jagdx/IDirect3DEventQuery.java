/*
 * Decompiled with CFR 0.152.
 */
package jagdx;

import jaclib.peer.IUnknown;
import jaclib.peer.hb;

public class IDirect3DEventQuery
extends IUnknown {
    IDirect3DEventQuery(hb hb2) {
        super(hb2);
    }

    public final int Issue() {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int IsSignaled() {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }
}

