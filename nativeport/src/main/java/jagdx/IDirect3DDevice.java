/*
 * Decompiled with CFR 0.152.
 */
package jagdx;

import jaclib.peer.IUnknown;
import jaclib.peer.hb;
import jagdx.D3DLIGHT;
import jagdx.D3DPRESENT_PARAMETERS;
import jagdx.IDirect3DBaseTexture;
import jagdx.IDirect3DCubeTexture;
import jagdx.IDirect3DEventQuery;
import jagdx.IDirect3DIndexBuffer;
import jagdx.IDirect3DPixelShader;
import jagdx.IDirect3DSurface;
import jagdx.IDirect3DSwapChain;
import jagdx.IDirect3DTexture;
import jagdx.IDirect3DVertexBuffer;
import jagdx.IDirect3DVertexDeclaration;
import jagdx.IDirect3DVertexShader;
import jagdx.IDirect3DVolumeTexture;
import jagdx.VertexElementCollection;
import jagdx.fda;
import jagdx.ue;

public final class IDirect3DDevice
extends IUnknown {
    private hb b;
    private static float[] c = new float[4];

    public final IDirect3DEventQuery b() {
        IDirect3DEventQuery iDirect3DEventQuery = new IDirect3DEventQuery(this.b);
        if (ue.a(this._CreateEventQuery(iDirect3DEventQuery), false)) {
            return !iDirect3DEventQuery.a(true) ? null : iDirect3DEventQuery;
        }
        return null;
    }

    public final IDirect3DSwapChain b(int n) {
        IDirect3DSwapChain iDirect3DSwapChain = new IDirect3DSwapChain(this.b);
        int n2 = this._GetSwapChain(n, iDirect3DSwapChain);
        if (ue.a((byte)97, n2)) {
            throw new fda(String.valueOf(n2));
        }
        return iDirect3DSwapChain;
    }

    public final int SetStreamSource(int var1, IDirect3DVertexBuffer var2, int var3, int var4) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final int _CreateEventQuery(IDirect3DEventQuery var1) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int a(int n, float[] fArray) {
        return this.SetVertexShaderConstantF(n, fArray, fArray.length / 4);
    }

    public final int _CreateCubeTexture(int var1, int var2, int var3, int var4, int var5, IDirect3DCubeTexture var6) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int a(int n, boolean bl) {
        return this.SetRenderStateb(n, bl);
    }

    private final int SetRenderStateb(int var1, boolean var2) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int Clear(int var1, int var2, float var3, int var4) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final int _CreateVertexBuffer(int var1, int var2, int var3, int var4, IDirect3DVertexBuffer var5) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final IDirect3DTexture a(int n, int n2, int n3, int n4, int n5, int n6) {
        IDirect3DTexture iDirect3DTexture = new IDirect3DTexture(this.b);
        int n7 = this._CreateTexture(n, n2, n3, n4, n5, n6, iDirect3DTexture);
        if (ue.a((byte)97, n7)) {
            throw new fda(String.valueOf(n7));
        }
        return iDirect3DTexture;
    }

    public final int EndScene() {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int _CreateVolumeTexture(int var1, int var2, int var3, int var4, int var5, int var6, int var7, IDirect3DVolumeTexture var8) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int SetTransform(int var1, float[] var2) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final int SetRenderStatef(int var1, float var2) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int a(int n, float f) {
        return this.SetRenderStatef(n, f);
    }

    public final int BeginScene() {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final int _GetBackBuffer(int var1, int var2, int var3, IDirect3DSurface var4) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int SetViewport(int var1, int var2, int var3, int var4, float var5, float var6) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int SetLight(int var1, D3DLIGHT var2) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final IDirect3DPixelShader a(byte[] byArray) {
        if (null == byArray) {
            return null;
        }
        IDirect3DPixelShader iDirect3DPixelShader = new IDirect3DPixelShader(this.b);
        int n = this._CreatePixelShader(byArray, iDirect3DPixelShader);
        if (ue.a((byte)97, n)) {
            throw new fda(String.valueOf(n));
        }
        return iDirect3DPixelShader;
    }

    public final IDirect3DCubeTexture a(int n, int n2, int n3, int n4, int n5) {
        IDirect3DCubeTexture iDirect3DCubeTexture = new IDirect3DCubeTexture(this.b);
        int n6 = this._CreateCubeTexture(n, n2, n3, n4, n5, iDirect3DCubeTexture);
        if (ue.a((byte)97, n6)) {
            throw new fda(String.valueOf(n6));
        }
        return iDirect3DCubeTexture;
    }

    IDirect3DDevice(hb hb2) {
        super(hb2);
        this.b = hb2;
    }

    public final int Reset(D3DPRESENT_PARAMETERS var1) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int SetScissorRect(int var1, int var2, int var3, int var4) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int DrawIndexedPrimitive(int var1, int var2, int var3, int var4, int var5, int var6) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int SetPixelShaderConstantF(int var1, float[] var2, int var3) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final int _CreateDepthStencilSurface(int var1, int var2, int var3, int var4, int var5, boolean var6, IDirect3DSurface var7) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final int _CreateVertexDeclaration(VertexElementCollection var1, IDirect3DVertexDeclaration var2) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final int _GetDepthStencilSurface(IDirect3DSurface var1) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int SetTextureStageState(int var1, int var2, int var3) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int SetSamplerState(int var1, int var2, int var3) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final int _CreateRenderTarget(int var1, int var2, int var3, int var4, int var5, boolean var6, IDirect3DSurface var7) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int SetFVF(int var1) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int SetVertexDeclaration(IDirect3DVertexDeclaration var1) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int DrawPrimitive(int var1, int var2, int var3) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int _CreateTexture(int var1, int var2, int var3, int var4, int var5, int var6, IDirect3DTexture var7) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final int _CreateIndexBuffer(int var1, int var2, int var3, int var4, IDirect3DIndexBuffer var5) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int SetPixelShader(IDirect3DPixelShader var1) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int SetVertexShaderConstantF(int var1, float[] var2, int var3) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final boolean LightEnable(int var1, boolean var2) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final IDirect3DSurface c(int n) {
        IDirect3DSurface iDirect3DSurface = new IDirect3DSurface(this.b);
        int n2 = this._GetRenderTarget(n, iDirect3DSurface);
        if (ue.a((byte)97, n2)) {
            throw new fda(String.valueOf(n2));
        }
        return iDirect3DSurface;
    }

    public final IDirect3DSurface c() {
        IDirect3DSurface iDirect3DSurface = new IDirect3DSurface(this.b);
        int n = this._GetDepthStencilSurface(iDirect3DSurface);
        if (ue.a((byte)97, n)) {
            throw new fda(String.valueOf(n));
        }
        return iDirect3DSurface;
    }

    public final int StretchRect(IDirect3DSurface var1, int var2, int var3, int var4, int var5, IDirect3DSurface var6, int var7, int var8, int var9, int var10, int var11) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int SetIndices(IDirect3DIndexBuffer var1) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final IDirect3DVertexDeclaration a(VertexElementCollection vertexElementCollection, IDirect3DVertexDeclaration iDirect3DVertexDeclaration) {
        if (null != iDirect3DVertexDeclaration) {
            iDirect3DVertexDeclaration.a(9275);
        } else {
            iDirect3DVertexDeclaration = new IDirect3DVertexDeclaration(this.b);
        }
        int n = this._CreateVertexDeclaration(vertexElementCollection, iDirect3DVertexDeclaration);
        if (ue.a((byte)97, n)) {
            throw new fda(String.valueOf(n));
        }
        return iDirect3DVertexDeclaration;
    }

    public final IDirect3DVertexShader b(byte[] byArray) {
        if (null == byArray) {
            return null;
        }
        IDirect3DVertexShader iDirect3DVertexShader = new IDirect3DVertexShader(this.b);
        int n = this._CreateVertexShader(byArray, iDirect3DVertexShader);
        if (ue.a((byte)97, n)) {
            throw new fda(String.valueOf(n));
        }
        return iDirect3DVertexShader;
    }

    private final int _GetRenderTarget(int var1, IDirect3DSurface var2) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int SetVertexShader(IDirect3DVertexShader var1) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final IDirect3DIndexBuffer a(int n, int n2, int n3, int n4, IDirect3DIndexBuffer iDirect3DIndexBuffer) {
        if (null != iDirect3DIndexBuffer) {
            iDirect3DIndexBuffer.a(9275);
        } else {
            iDirect3DIndexBuffer = new IDirect3DIndexBuffer(this.b);
        }
        int n5 = this._CreateIndexBuffer(n, n2, n3, n4, iDirect3DIndexBuffer);
        if (ue.a((byte)97, n5)) {
            throw new fda(String.valueOf(n5));
        }
        return iDirect3DIndexBuffer;
    }

    public final int _CreateVertexShader(byte[] var1, IDirect3DVertexShader var2) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int a(int n, float f, float f2, float f3, float f4) {
        IDirect3DDevice.c[0] = f;
        IDirect3DDevice.c[2] = f3;
        IDirect3DDevice.c[3] = f4;
        IDirect3DDevice.c[1] = f2;
        return this.SetVertexShaderConstantF(n, c, 1);
    }

    public final int b(int n, float f, float f2, float f3, float f4) {
        IDirect3DDevice.c[3] = f4;
        IDirect3DDevice.c[0] = f;
        IDirect3DDevice.c[1] = f2;
        IDirect3DDevice.c[2] = f3;
        return this.SetPixelShaderConstantF(n, c, 1);
    }

    public final IDirect3DVolumeTexture a(int n, int n2, int n3, int n4, int n5, int n6, int n7) {
        IDirect3DVolumeTexture iDirect3DVolumeTexture = new IDirect3DVolumeTexture(this.b);
        int n8 = this._CreateVolumeTexture(n, n2, n3, n4, n5, n6, n7, iDirect3DVolumeTexture);
        if (ue.a((byte)97, n8)) {
            throw new fda(String.valueOf(n8));
        }
        return iDirect3DVolumeTexture;
    }

    public final IDirect3DSurface a(int n, int n2, int n3, int n4, int n5, boolean bl) {
        IDirect3DSurface iDirect3DSurface = new IDirect3DSurface(this.b);
        int n6 = this._CreateRenderTarget(n, n2, n3, n4, n5, bl, iDirect3DSurface);
        if (ue.a((byte)97, n6)) {
            throw new fda(String.valueOf(n6));
        }
        return iDirect3DSurface;
    }

    public final IDirect3DVertexBuffer a(int n, int n2, int n3, int n4, IDirect3DVertexBuffer iDirect3DVertexBuffer) {
        if (iDirect3DVertexBuffer != null) {
            iDirect3DVertexBuffer.a(9275);
        } else {
            iDirect3DVertexBuffer = new IDirect3DVertexBuffer(this.b);
        }
        int n5 = this._CreateVertexBuffer(n, n2, n3, n4, iDirect3DVertexBuffer);
        if (ue.a((byte)97, n5)) {
            throw new fda(String.valueOf(n5));
        }
        iDirect3DVertexBuffer.b = n;
        return iDirect3DVertexBuffer;
    }

    public final int SetTexture(int var1, IDirect3DBaseTexture var2) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int SetRenderState(int var1, int var2) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int TestCooperativeLevel() {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final int _CreateOffscreenPlainSurface(int var1, int var2, int var3, int var4, IDirect3DSurface var5) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    public final int _CreatePixelShader(byte[] var1, IDirect3DPixelShader var2) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }

    private final int _GetSwapChain(int var1, IDirect3DSwapChain var2) {

        throw new UnsupportedOperationException("D3D9 path disabled in pure-Java port");

    }
}

