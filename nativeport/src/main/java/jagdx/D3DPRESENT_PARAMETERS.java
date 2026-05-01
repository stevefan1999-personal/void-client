/*
 * Decompiled with CFR 0.152.
 */
package jagdx;

import java.awt.Canvas;

public class D3DPRESENT_PARAMETERS {
    public boolean Windowed;
    public int PresentationInterval = 0;
    public int Flags;
    public int BackBufferFormat = 0;
    public int BackBufferCount = 0;
    public int SwapEffect = 1;
    public int BackBufferHeight = 0;
    public int FullScreen_RefreshRateInHz;
    public Canvas DeviceWindow;
    public int MultiSampleType = 0;
    public int AutoDepthStencilFormat = 0;
    public int MultiSampleQuality = 0;
    public int BackBufferWidth = 0;
    public boolean EnableAutoDepthStencil;

    public D3DPRESENT_PARAMETERS(Canvas canvas) {
        this.DeviceWindow = canvas;
    }
}

