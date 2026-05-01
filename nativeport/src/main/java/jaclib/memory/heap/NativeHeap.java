package jaclib.memory.heap;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

// Pure-Java replacement for the libjaclib slab allocator.
//
// LWJGL 2.9.3 / CheerpJ port: previously this class returned the real native
// address of a direct ByteBuffer (via LWJGL 3's MemoryUtil.memAddress). LWJGL 2
// has no nXxx-with-long entrypoints and CheerpJ's WebGL backend doesn't honour
// raw native pointers, so the "long pointer" returned by getBufferAddress is
// now a synthetic ID that lookupBuffer translates back into a ByteBuffer at
// the OpenGL.java boundary. Net effect: the obfuscated client carries an
// opaque handle through (which it always treated as opaque anyway), and the
// jaggl shim resolves it to a real direct buffer when handing off to LWJGL.
public final class NativeHeap {
    private boolean a;
    private int b;
    long peer;

    private final ConcurrentHashMap<Integer, ByteBuffer> buffers = new ConcurrentHashMap<>();
    private final AtomicInteger nextId = new AtomicInteger(1);

    // Reverse map shared across all NativeHeap instances so OpenGL.java can resolve
    // a synthetic long handle without knowing which heap minted it. Buffer IDs are
    // globally unique within the process via a process-wide AtomicInteger seed.
    private static final ConcurrentHashMap<Integer, ByteBuffer> GLOBAL_BUFFERS = new ConcurrentHashMap<>();
    private static final AtomicInteger GLOBAL_NEXT_ID = new AtomicInteger(1);

    private final void allocateHeap(int initialSize) {
        // Native arena setup is a no-op in pure Java — direct buffers are
        // allocated lazily per allocateBuffer call.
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
        ByteBuffer buf = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder());
        // ByteBuffer.allocateDirect zeroes by contract; the boolean parameter
        // is honoured implicitly. The original native shim used calloc/malloc
        // for the same distinction.
        int id = GLOBAL_NEXT_ID.getAndIncrement();
        this.buffers.put(id, buf);
        GLOBAL_BUFFERS.put(id, buf);
        return id;
    }

    final synchronized void get(int id, byte[] dst, int dstOffset, int srcOffset, int len) {
        ByteBuffer buf = this.buffers.get(id);
        if (buf == null) {
            throw new IllegalStateException("buffer " + id + " not allocated");
        }
        ByteBuffer dup = buf.duplicate();
        dup.position(srcOffset);
        dup.get(dst, dstOffset, len);
    }

    final synchronized void put(int id, byte[] src, int srcOffset, int dstOffset, int len) {
        ByteBuffer buf = this.buffers.get(id);
        if (buf == null) {
            throw new IllegalStateException("buffer " + id + " not allocated");
        }
        ByteBuffer dup = buf.duplicate();
        dup.position(dstOffset);
        dup.put(src, srcOffset, len);
    }

    private final void deallocateHeap() {
        for (java.util.Map.Entry<Integer, ByteBuffer> e : this.buffers.entrySet()) {
            GLOBAL_BUFFERS.remove(e.getKey());
        }
        this.buffers.clear();
    }

    final synchronized long getBufferAddress(int id) {
        ByteBuffer buf = this.buffers.get(id);
        return buf == null ? 0L : ((long) id) & 0xFFFFFFFFL;
    }

    final synchronized void deallocateBuffer(int id) {
        this.buffers.remove(id);
        GLOBAL_BUFFERS.remove(id);
    }

    /**
     * Resolve a synthetic long handle minted by getBufferAddress back to its
     * direct ByteBuffer. Used by jaggl.OpenGL to forward buffer-data calls to
     * LWJGL's ByteBuffer-accepting overloads.
     */
    public static ByteBuffer lookupBuffer(long syntheticAddress) {
        int id = (int) (syntheticAddress & 0xFFFFFFFFL);
        return GLOBAL_BUFFERS.get(id);
    }

    public NativeHeap(int n) {
        this.b = n;
        this.allocateHeap(this.b);
        this.a = true;
    }
}
