/*
 * Decompiled with CFR 0.152.
 */
package jaclib.peer;

import jaclib.peer.IUnknownReference;
import jaclib.peer.Peer;
import jaclib.peer.hb;

public class IUnknown
extends Peer {
    protected IUnknown(hb hb2) {
        this.reference = new IUnknownReference(this, hb2);
    }

    // Pure-Java replacement: peer ownership is single-rooted in PeerReference.
    public final long AddRef() {
        return this.a(9275);
    }

    public final long a(int n) {
        if (n != 9275) {
            this.a(-95);
        }
        return super.a();
    }
}

