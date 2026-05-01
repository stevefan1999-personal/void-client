/*
 * Decompiled with CFR 0.152.
 */
package jagdx;

import jaclib.peer.hb;
import jagdx.IDirect3DBaseTexture;
import jagdx.PixelBuffer;

public class IDirect3DCubeTexture
extends IDirect3DBaseTexture {
    public final int LockRect(int var1, int var2, int var3, int var4, int var5, int var6, int var7, PixelBuffer var8) {
        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");
    }

    IDirect3DCubeTexture(hb hb2) {
        super(hb2);
    }

    public final boolean UnlockRect(int var1, int var2) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }
}

