/*
 * Decompiled with CFR 0.152.
 */
package jaclib.peer;

import jaclib.peer.NativeHeapPeerReference;
import jaclib.peer.Peer;
import jaclib.peer.hb;

public class uda
extends Peer {
    protected uda(hb hb2) {
        this.reference = new NativeHeapPeerReference(this, hb2);
    }
}

