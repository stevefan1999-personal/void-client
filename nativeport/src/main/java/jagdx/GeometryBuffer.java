/*
 * Decompiled with CFR 0.152.
 */
package jagdx;

import jaclib.memory.Buffer;
import jaclib.peer.hb;
import jaclib.peer.uda;
import jagdx.fda;

public class GeometryBuffer
extends uda
implements Buffer {
    public final long getAddress() {
        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");
    }

    public final void a(byte[] byArray, int n, int n2, int n3) {
        if (~n2 > -1 | (null == byArray | -1 < ~n | ~(n - -n3) < ~byArray.length) || n3 + n2 > this.getSize()) {
            throw new fda();
        }
        this.putub(byArray, n, n2, n3);
    }

    public GeometryBuffer(hb hb2) {
        super(hb2);
        this.init();
    }

    private final void getub(byte[] var1, int var2, int var3, int var4) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final void init() {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final void putub(byte[] var1, int var2, int var3, int var4) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int getSize() {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }
}

