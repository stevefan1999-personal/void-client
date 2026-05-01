/*
 * Decompiled with CFR 0.152.
 */
package jagdx;

import jaclib.peer.hb;
import jagdx.IDirect3DBaseTexture;
import jagdx.PixelBuffer;

public class IDirect3DTexture
extends IDirect3DBaseTexture {
    IDirect3DTexture(hb hb2) {
        super(hb2);
    }

    public final int LockRect(int var1, int var2, int var3, int var4, int var5, int var6, PixelBuffer var7) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final boolean UnlockRect(int var1) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }
}

