/*
 * Decompiled with CFR 0.152.
 */
package jagdx;

import jaclib.peer.hb;
import jagdx.IDirect3DBaseTexture;
import jagdx.PixelBuffer;

public class IDirect3DVolumeTexture
extends IDirect3DBaseTexture {
    public final boolean UnlockBox(int var1) {
        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");
    }

    IDirect3DVolumeTexture(hb hb2) {
        super(hb2);
    }

    public final int LockBox(int var1, int var2, int var3, int var4, int var5, int var6, int var7, int var8, PixelBuffer var9) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }
}

