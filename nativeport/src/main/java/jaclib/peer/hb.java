/*
 * Decompiled with CFR 0.152.
 */
package jaclib.peer;

import jaclib.peer.PeerReference;
import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;

public final class hb {
    ReferenceQueue a = new ReferenceQueue();
    private PeerReference b;
    private PeerReference c;

    public final void a(byte by) {
        this.a(21492);
        while (this.b != null) {
            this.a(19236, this.b);
        }
        if (by != 13) {
            this.c = null;
        }
        this.a(21492);
    }

    final void a(PeerReference peerReference, int n) {
        peerReference.a = this.b;
        peerReference.b = null;
        if (null == this.c) {
            this.c = peerReference;
        } else {
            this.b.b = peerReference;
        }
        if (n != -22143) {
            this.a(71);
        }
        this.b = peerReference;
    }

    private final void a(int n) {
        Reference reference;
        while ((reference = this.a.poll()) != null) {
            PeerReference peerReference = (PeerReference)reference;
            this.a(19236, peerReference);
        }
        if (n != 21492) {
            this.a((byte)-70);
        }
    }

    public final void b(byte by) {
        this.a(by + 21574);
        if (by != -82) {
            this.c = null;
        }
    }

    private final void a(int n, PeerReference peerReference) {
        peerReference.a(false);
        if (n != 19236) {
            this.a(-104, null);
        }
        if (peerReference == this.b) {
            this.b = peerReference.a;
        }
        if (this.c == peerReference) {
            this.c = peerReference.b;
        }
        if (peerReference.b != null) {
            peerReference.b.a = peerReference.a;
        }
        if (null != peerReference.a) {
            peerReference.a.b = peerReference.b;
        }
    }
}

