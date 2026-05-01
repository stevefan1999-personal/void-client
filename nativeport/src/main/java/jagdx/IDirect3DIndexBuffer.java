/*
 * Decompiled with CFR 0.152.
 */
package jagdx;

import jaclib.peer.IUnknown;
import jaclib.peer.hb;
import jagdx.GeometryBuffer;

public class IDirect3DIndexBuffer
extends IUnknown {
    protected final long a() {
        return super.a();
    }

    public final int Unlock() {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int Lock(int var1, int var2, int var3, GeometryBuffer var4) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final boolean _Update(long var1, int var3, int var4) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    IDirect3DIndexBuffer(hb hb2) {
        super(hb2);
    }
}

