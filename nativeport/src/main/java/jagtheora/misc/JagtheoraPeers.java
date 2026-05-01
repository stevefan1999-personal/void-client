package jagtheora.misc;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;

// Side-channel binding map: SimplePeer instance -> backing JOrbis state object.
// SimplePeer.peer is private and was originally a C heap address; rather than expose
// it, the pure-Java port stores the JOrbis adapter object alongside, keyed by the
// SimplePeer identity.
public final class JagtheoraPeers {
    private static final Map<SimplePeer, Object> BINDINGS =
            Collections.synchronizedMap(new IdentityHashMap<SimplePeer, Object>());

    private JagtheoraPeers() {}

    public static void bind(SimplePeer owner, Object state) {
        if (state == null) {
            BINDINGS.remove(owner);
            owner.markDead();
            return;
        }
        BINDINGS.put(owner, state);
        owner.markAlive();
    }

    @SuppressWarnings("unchecked")
    public static <T> T get(SimplePeer owner) {
        return (T) BINDINGS.get(owner);
    }

    public static void clear(SimplePeer owner) {
        BINDINGS.remove(owner);
        owner.markDead();
    }
}
