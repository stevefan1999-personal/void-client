package jaclib.memory.heap;

// Pure-Java replacement for the libjaclib slab allocator.
//
// The native side (see docs/research/02-jaclib-memory.md) maintained a 0x828-byte heap
// with 128 buckets keyed by `id & 0x7f`, where each entry stored the malloc'd address.
// This Java replacement keeps the same observable surface: synthetic int IDs map to
// direct ByteBuffers allocated via LWJGL's MemoryUtil so addresses returned from
// getBufferAddress() are genuine off-heap pointers consumable by glBufferDataARBa.
public final class NativeHeap {
    private boolean a;
    private int b;
    long peer;

    private final java.util.concurrent.ConcurrentHashMap<Integer, java.nio.ByteBuffer> buffers = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicInteger nextId = new java.util.concurrent.atomic.AtomicInteger(1);

    private final void allocateHeap(int initialSize) {
        // Native arena setup is reduced to marking the heap live; LWJGL handles
        // per-buffer arena management for us via MemoryUtil.
    }

    final synchronized boolean a() {
        return this.a;
    }

    public final NativeHeapBuffer a(int n, boolean bl) {
        if (!this.a) {
            throw new IllegalStateException();
        }
        return new NativeHeapBuffer(this, this.allocateBuffer(n, bl), n);
    }

    protected final synchronized void finalize() throws Throwable {
        super.finalize();
        this.b();
    }

    public final synchronized void b() {
        if (this.a) {
            this.deallocateHeap();
        }
        this.a = false;
    }

    final synchronized int allocateBuffer(int size, boolean zeroed) {
        java.nio.ByteBuffer buf = zeroed
                ? org.lwjgl.system.MemoryUtil.memCalloc(size)
                : org.lwjgl.system.MemoryUtil.memAlloc(size);
        int id = this.nextId.getAndIncrement();
        this.buffers.put(id, buf);
        return id;
    }

    final synchronized void get(int id, byte[] dst, int dstOffset, int srcOffset, int len) {
        java.nio.ByteBuffer buf = this.buffers.get(id);
        if (buf == null) {
            throw new IllegalStateException("buffer " + id + " not allocated");
        }
        java.nio.ByteBuffer dup = buf.duplicate();
        dup.position(srcOffset);
        dup.get(dst, dstOffset, len);
    }

    final synchronized void put(int id, byte[] src, int srcOffset, int dstOffset, int len) {
        java.nio.ByteBuffer buf = this.buffers.get(id);
        if (buf == null) {
            throw new IllegalStateException("buffer " + id + " not allocated");
        }
        java.nio.ByteBuffer dup = buf.duplicate();
        dup.position(dstOffset);
        dup.put(src, srcOffset, len);
    }

    private final void deallocateHeap() {
        for (java.nio.ByteBuffer buf : this.buffers.values()) {
            org.lwjgl.system.MemoryUtil.memFree(buf);
        }
        this.buffers.clear();
    }

    final synchronized long getBufferAddress(int id) {
        java.nio.ByteBuffer buf = this.buffers.get(id);
        return buf == null ? 0L : org.lwjgl.system.MemoryUtil.memAddress(buf);
    }

    final synchronized void deallocateBuffer(int id) {
        java.nio.ByteBuffer buf = this.buffers.remove(id);
        if (buf != null) {
            org.lwjgl.system.MemoryUtil.memFree(buf);
        }
    }

    public NativeHeap(int n) {
        this.b = n;
        this.allocateHeap(this.b);
        this.a = true;
    }
}
