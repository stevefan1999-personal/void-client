/*
 * Decompiled with CFR 0.152.
 */
package jaclib.peer;

import jaclib.peer.IUnknown;
import jaclib.peer.PeerReference;
import jaclib.peer.hb;

class IUnknownReference
extends PeerReference {
    IUnknownReference(IUnknown iUnknown, hb hb2) {
        super(iUnknown, hb2);
    }

    // Pure-Java port: peer values are managed Java objects pinned in `Peers`; release
    // is just dereference + return previous handle.
    protected final long releasePeer(long var1) {
        return jaclib.peer.Peers.release(var1);
    }
}

