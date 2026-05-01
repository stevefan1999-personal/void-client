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

    // Direct memory access via LWJGL MemoryUtil. The `address` is a raw pointer into
    // off-heap memory allocated by the same NativeHeap arena.
    private final void get(long address, byte[] dst, int dstOffset, int srcOffset, int len) {
        java.nio.ByteBuffer view = org.lwjgl.system.MemoryUtil.memByteBuffer(address + srcOffset, len);
        view.get(dst, dstOffset, len);
    }

    private final void put(long address, byte[] src, int srcOffset, int dstOffset, int len) {
        java.nio.ByteBuffer view = org.lwjgl.system.MemoryUtil.memByteBuffer(address + dstOffset, len);
        view.put(src, srcOffset, len);
    }
}

