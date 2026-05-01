/*
 * Decompiled with CFR 0.152.
 */
package jaclib.peer;

import jaclib.peer.Peer;
import jaclib.peer.hb;
import java.lang.ref.WeakReference;

abstract class PeerReference
extends WeakReference {
    PeerReference a;
    private long peer;
    PeerReference b;

    protected abstract long releasePeer(long var1);

    PeerReference(Peer peer, hb hb2) {
        super(peer, hb2.a);
        hb2.a(this, -22143);
    }

    final boolean a(byte by) {
        if (by != -67) {
            return false;
        }
        return -1L != (this.peer ^ 0xFFFFFFFFFFFFFFFFL);
    }

    final void setPeer(long l) {
        this.a(false);
        this.peer = l;
    }

    final long a(boolean bl) {
        long l;
        if (bl) {
            this.setPeer(-51L);
        }
        if (0L == this.peer) {
            l = 0L;
        } else {
            l = this.releasePeer(this.peer);
            this.peer = 0L;
        }
        return l;
    }
}

