/*
 * Decompiled with CFR 0.152.
 */
package jagdx;

import jaclib.peer.IUnknown;
import jaclib.peer.hb;
import jagdx.D3DADAPTER_IDENTIFIER;
import jagdx.D3DCAPS;
import jagdx.D3DDISPLAYMODE;
import jagdx.D3DPRESENT_PARAMETERS;
import jagdx.IDirect3DDevice;
import jagdx.fda;
import jagdx.ue;
import java.awt.Canvas;

public class IDirect3D
extends IUnknown {
    private hb b;

    public final int a(int n, D3DDISPLAYMODE d3DDISPLAYMODE) {
        return this._GetAdapterDisplayMode(n, d3DDISPLAYMODE);
    }

    public final IDirect3DDevice a(int n, int n2, Canvas canvas, int n3, D3DPRESENT_PARAMETERS d3DPRESENT_PARAMETERS) {
        IDirect3DDevice iDirect3DDevice = new IDirect3DDevice(this.b);
        int n4 = this._CreateDevice(n, n2, canvas, n3, d3DPRESENT_PARAMETERS, iDirect3DDevice);
        if (ue.a((byte)97, n4)) {
            throw new fda(String.valueOf(n4));
        }
        return iDirect3DDevice;
    }

    public final D3DADAPTER_IDENTIFIER a(int n, int n2) {
        D3DADAPTER_IDENTIFIER d3DADAPTER_IDENTIFIER = new D3DADAPTER_IDENTIFIER();
        int n3 = this._GetAdapterIdentifier(n, n2, d3DADAPTER_IDENTIFIER);
        if (ue.a((byte)97, n3)) {
            throw new fda(String.valueOf(n3));
        }
        return d3DADAPTER_IDENTIFIER;
    }

    public static final IDirect3D a(int n, hb hb2) {
        IDirect3D iDirect3D = new IDirect3D(hb2);
        int n2 = IDirect3D._Direct3DCreate(n, iDirect3D);
        if (ue.a((byte)97, n2)) {
            throw new fda(String.valueOf(n2));
        }
        return iDirect3D;
    }

    public final int CheckDeviceType(int var1, int var2, int var3, int var4, boolean var5) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private IDirect3D(hb hb2) {
        super(hb2);
        this.b = hb2;
    }

    public final D3DCAPS b(int n, int n2) {
        D3DCAPS d3DCAPS = new D3DCAPS();
        int n3 = this._GetDeviceCaps(n, n2, d3DCAPS);
        if (ue.a((byte)97, n3)) {
            throw new fda(String.valueOf(n3));
        }
        return d3DCAPS;
    }

    public final int CheckDeviceMultiSampleType(int var1, int var2, int var3, boolean var4, int var5) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private static final int _Direct3DCreate(int var0, IDirect3D var1) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final int _GetAdapterDisplayMode(int var1, D3DDISPLAYMODE var2) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final int _CreateDevice(int var1, int var2, Canvas var3, int var4, D3DPRESENT_PARAMETERS var5, IDirect3DDevice var6) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int CheckDepthStencilMatch(int var1, int var2, int var3, int var4, int var5) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int CheckDeviceFormat(int var1, int var2, int var3, int var4, int var5, int var6) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final int _GetAdapterIdentifier(int var1, int var2, D3DADAPTER_IDENTIFIER var3) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final int _GetDeviceCaps(int var1, int var2, D3DCAPS var3) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }
}

