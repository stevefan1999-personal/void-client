/*
 * Decompiled with CFR 0.152.
 */
package jaclib.peer;

import jaclib.peer.PeerReference;

abstract class Peer {
    protected PeerReference reference;
    static /* synthetic */ Class a;

    protected Peer() {
    }

    // Originally registered the JNI helpers used by `setPeer` reflection. Pure-Java port
    // accesses `peer` directly, so the bootstrap hook is a no-op.
    private static final void init(Class var0) {
    }

    public final boolean a(boolean bl) {
        if (!bl) {
            return true;
        }
        return this.reference.a((byte)-67);
    }

    protected long a() {
        return this.reference.a(false);
    }

    static /* synthetic */ Class a(String string) {
        try {
            return Class.forName(string);
        }
        catch (ClassNotFoundException classNotFoundException) {
            throw new NoClassDefFoundError(classNotFoundException.getMessage());
        }
    }

    static {
        Peer.init(a == null ? (a = Peer.a("jaclib.peer.PeerReference")) : a);
    }
}

