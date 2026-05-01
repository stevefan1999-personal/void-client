/*
 * Decompiled with CFR 0.152.
 */
package jagdx;

import jaclib.memory.Buffer;
import jaclib.peer.hb;
import jaclib.peer.uda;
import jagdx.fda;

public class PixelBuffer
extends uda
implements Buffer {
    public final int getRowPitch() {
        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");
    }

    private final void getub(byte[] var1, int var2, int var3, int var4) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final void a(byte[] byArray, int n, int n2, int n3) {
        if (n2 < 0 | (null == byArray | 0 > n | ~(n3 + n) < ~byArray.length) || ~this.getSize() > ~(n3 + n2)) {
            throw new fda();
        }
        this.putub(byArray, n, n2, n3);
    }

    private final void putub(byte[] var1, int var2, int var3, int var4) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final void a(int[] nArray, int n, int n2, int n3) {
        if (n2 < 0 | (~(n + n3) < ~nArray.length | (n < 0 | nArray == null)) || ~(4 * n3 + n2) < ~this.getSize()) {
            throw new fda();
        }
        this.puti(nArray, n, n2, n3);
    }

    private final void init() {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final long getAddress() {
        return 0L;
    }

    public final int getSize() {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final void b(int[] nArray, int n, int n2, int n3) {
        if (-1 < ~n | nArray == null | ~(n3 + n) < ~nArray.length | -1 < ~n2 || this.getSize() < n3 * 4 + n2) {
            throw new fda();
        }
        this.geti(nArray, n, n2, n3);
    }

    public PixelBuffer(hb hb2) {
        super(hb2);
        this.init();
    }

    private final void puti(int[] var1, int var2, int var3, int var4) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final void geti(int[] var1, int var2, int var3, int var4) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int getSlicePitch() {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }
}

