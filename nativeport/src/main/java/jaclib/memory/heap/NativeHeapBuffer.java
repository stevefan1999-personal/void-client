/*
 * Decompiled with CFR 0.152.
 */
package jaclib.memory.heap;

import jaclib.memory.Buffer;
import jaclib.memory.Source;
import jaclib.memory.heap.NativeHeap;

public final class NativeHeapBuffer
implements Buffer,
Source {
    private NativeHeap a;
    public int b;
    private boolean c = true;
    private int d;

    public final long getAddress() {
        return this.a.getBufferAddress(this.d);
    }

    private final synchronized boolean a() {
        return this.a.a() && this.c;
    }

    private final synchronized void b() {
        if (this.a()) {
            this.a.deallocateBuffer(this.d);
        }
        this.c = false;
        return;
    }

    public final synchronized void a(byte[] byArray, int n, int n2, int n3) {
        if (~n > -1 | (byArray == null | !this.a()) | n3 + n > byArray.length | ~n2 > -1 | this.b < n2 - -n3) {
            throw new RuntimeException();
        }
        this.a.put(this.d, byArray, n, n2, n3);
        return;
    }

    protected final synchronized void finalize() throws Throwable {
        super.finalize();
        this.b();
        return;
    }

    public final int getSize() {
        return this.b;
    }

    NativeHeapBuffer(NativeHeap nativeHeap, int n, int n2) {
        this.b = n2;
        this.a = nativeHeap;
        this.d = n;
        return;
    }
}

