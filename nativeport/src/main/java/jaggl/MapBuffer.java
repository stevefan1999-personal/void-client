/*
 * Decompiled with CFR 0.152.
 */
package jaggl;

import jaclib.memory.NativeBuffer;
import jaggl.OpenGL;

public class MapBuffer
extends NativeBuffer {
    private int c;

    public final void a(byte[] byArray, int n, int n2, int n3) {
        if (this.c == 0) {
            throw new RuntimeException();
        }
        super.a(byArray, n, n2, n3);
        return;
    }

    public final boolean a(int n, int n2, int n3) {
        if (this.c != 0) {
            return false;
        }
        long l = OpenGL.glMapBufferARB(n, n3);
        if (l == 0L) {
            return false;
        }
        this.a(l, n2);
        this.c = n;
        return true;
    }

    public final boolean a() {
        return this.c != 0;
    }

    public final boolean b() {
        boolean bl = true;
        if (this.c != 0) {
            bl = OpenGL.glUnmapBufferARB(this.c);
            this.a(0L, 0);
            this.c = 0;
        }
        return bl;
    }
}

