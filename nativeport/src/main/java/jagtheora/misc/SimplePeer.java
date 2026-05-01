/*
 * Decompiled with CFR 0.152.
 */
package jagtheora.misc;

public abstract class SimplePeer {
    // The original `peer` field held a C heap address. The pure-Java port keeps it as
    // a sentinel: any non-zero value means "alive" — actual state lives in a side map
    // (jagtheora.misc.JagtheoraPeers) so JOrbis adapter objects can carry through.
    private long peer;

    protected abstract void clear();

    // Native version registered the JNI helpers used by `setPeer` reflection. Pure-Java
    // port doesn't need that bootstrap.
    private static final void init() {
    }

    public final void a() {
        if (!this.b()) {
            this.clear();
        }
    }

    protected final void finalize() throws Throwable {
        if (!this.b()) {
            this.a();
        }
        super.finalize();
    }

    public final boolean b() {
        return this.peer == 0L;
    }

    private final void setPeer(long l) {
        this.peer = l;
    }

    // Package-public hooks used by JagtheoraPeers to keep the alive/dead bit in sync
    // with the side-binding map.
    final void markAlive() {
        this.peer = 1L;
    }

    final void markDead() {
        this.peer = 0L;
    }

    static {
        SimplePeer.init();
    }
}

