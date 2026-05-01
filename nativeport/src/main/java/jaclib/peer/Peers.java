package jaclib.peer;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

// Shared peer-handle registry. The native libs returned C heap addresses as `long`
// peer values; the pure-Java port keeps a map of synthetic IDs to backing objects so
// the peer-reference lifecycle (PeerReference.releasePeer) still has a meaningful
// release operation.
public final class Peers {
    private static final ConcurrentHashMap<Long, Object> REGISTRY = new ConcurrentHashMap<>();
    private static final AtomicLong NEXT_ID = new AtomicLong(1L);

    private Peers() {}

    public static long bind(Object value) {
        if (value == null) return 0L;
        long id = NEXT_ID.getAndIncrement();
        REGISTRY.put(id, value);
        return id;
    }

    public static Object resolve(long peer) {
        return peer == 0L ? null : REGISTRY.get(peer);
    }

    public static long release(long peer) {
        if (peer == 0L) return 0L;
        Object removed = REGISTRY.remove(peer);
        if (removed instanceof AutoCloseable) {
            try {
                ((AutoCloseable) removed).close();
            } catch (Exception ignored) {
            }
        }
        return peer;
    }
}
