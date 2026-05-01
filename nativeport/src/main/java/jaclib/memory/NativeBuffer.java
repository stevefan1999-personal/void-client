/*
 * Decompiled with CFR 0.152.
 */
package jaclib.memory;

import jaclib.memory.Buffer;
import jaclib.memory.Source;

public class NativeBuffer
implements Buffer,
Source {
    private long a;
    private int b = -1;

    public final long getAddress() {
        return this.a;
    }

    public void a(byte[] byArray, int n, int n2, int n3) {
        if (~(n2 + n3) < ~this.b | (~n2 > -1 | (~byArray.length > ~(n3 + n) | (~n > -1 | (byArray == null | this.a == 0L))))) {
            throw new RuntimeException();
        }
        this.put(this.a, byArray, n, n2, n3);
        return;
    }

    public final int getSize() {
        return this.b;
    }

    protected final void a(long l, int n) {
        this.b = n;
        this.a = l;
        return;
    }

    // CheerpJ / LWJGL 2 port: address is a synthetic NativeHeap handle. Resolve to
    // the backing direct ByteBuffer via NativeHeap.lookupBuffer (no raw pointer
    // arithmetic — that path is unavailable in LWJGL 2 and unsafe under CheerpJ).
    private final void get(long address, byte[] dst, int dstOffset, int srcOffset, int len) {
        java.nio.ByteBuffer buf = jaclib.memory.heap.NativeHeap.lookupBuffer(address);
        if (buf == null) return;
        java.nio.ByteBuffer dup = buf.duplicate();
        dup.position(srcOffset);
        dup.get(dst, dstOffset, len);
    }

    private final void put(long address, byte[] src, int srcOffset, int dstOffset, int len) {
        java.nio.ByteBuffer buf = jaclib.memory.heap.NativeHeap.lookupBuffer(address);
        if (buf == null) return;
        java.nio.ByteBuffer dup = buf.duplicate();
        dup.position(dstOffset);
        dup.put(src, srcOffset, len);
    }
}

