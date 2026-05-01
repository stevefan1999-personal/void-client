/*
 * Decompiled with CFR 0.152.
 */
package jagdx;

import jaclib.peer.IUnknown;
import jaclib.peer.hb;
import jagdx.PixelBuffer;

public class IDirect3DSurface
extends IUnknown {
    public final int LockRect(int var1, int var2, int var3, int var4, int var5, PixelBuffer var6) {
        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");
    }

    IDirect3DSurface(hb hb2) {
        super(hb2);
    }

    public final boolean UnlockRect() {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }
}

