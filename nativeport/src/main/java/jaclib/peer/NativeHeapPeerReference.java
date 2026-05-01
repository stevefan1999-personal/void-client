/*
 * Decompiled with CFR 0.152.
 */
package jaclib.peer;

import jaclib.peer.PeerReference;
import jaclib.peer.hb;
import jaclib.peer.uda;

class NativeHeapPeerReference
extends PeerReference {
    protected final long releasePeer(long var1) {
        return jaclib.peer.Peers.release(var1);
    }

    NativeHeapPeerReference(uda uda2, hb hb2) {
        super(uda2, hb2);
    }
}

