/*
 * Decompiled with CFR 0.152.
 */
package jagdx;

import jaclib.peer.IUnknown;
import jaclib.peer.hb;
import jagdx.IDirect3DSurface;
import jagdx.fda;
import jagdx.ue;

public class IDirect3DSwapChain
extends IUnknown {
    private hb b;

    public final IDirect3DSurface a(int n, int n2) {
        IDirect3DSurface iDirect3DSurface = new IDirect3DSurface(this.b);
        int n3 = this._GetBackBuffer(n, n2, iDirect3DSurface);
        if (ue.a((byte)97, n3)) {
            throw new fda(String.valueOf(n3));
        }
        return iDirect3DSurface;
    }

    IDirect3DSwapChain(hb hb2) {
        super(hb2);
        this.b = hb2;
    }

    private final int _GetBackBuffer(int var1, int var2, IDirect3DSurface var3) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int Present(int var1) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }
}

