/*
 * Decompiled with CFR 0.152.
 */
package jagdx;

import jaclib.memory.Source;
import jaclib.peer.IUnknown;
import jaclib.peer.hb;
import jagdx.GeometryBuffer;
import jagdx.fda;

public class IDirect3DVertexBuffer
extends IUnknown {
    int b;

    private final boolean _Update(long var1, int var3, int var4, int var5) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final boolean a(Source source, int n, int n2, int n3, int n4) {
        if (source == null || ~n > -1 || ~n3 < ~(source.getSize() + n)) {
            throw new fda("");
        }
        if (0 > n2 || ~n3 < ~(n2 + this.b)) {
            throw new fda("");
        }
        return this._Update((long)n + source.getAddress(), n2, n3, n4);
    }

    public final int Unlock() {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    protected final long a() {
        this.b = 0;
        return super.a();
    }

    IDirect3DVertexBuffer(hb hb2) {
        super(hb2);
    }

    public final int Lock(int var1, int var2, int var3, GeometryBuffer var4) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }
}

