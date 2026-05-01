/*
 * Decompiled with CFR 0.152.
 */
package jaclib.memory;

import jaclib.memory.Buffer;

public final class Stream {
    private int a;
    private Buffer b;
    private int c;
    private int d;
    private byte[] e;

    public Stream() {
        this(4096);
    }

    public final void a(int n) {
        if (~(this.c + 1) <= ~this.e.length) {
            this.a();
        }
        this.e[this.c++] = (byte)n;
        this.e[this.c++] = (byte)(n >> -1838817912);
        return;
    }

    public final void a(float f) {
        if (this.e.length <= this.c + 3) {
            this.a();
        }
        int n = Stream.floatToRawIntBits(f);
        this.e[this.c++] = (byte)(n >> 1557407896);
        this.e[this.c++] = (byte)(n >> -870547280);
        this.e[this.c++] = (byte)(n >> 1680806024);
        this.e[this.c++] = (byte)n;
        return;
    }

    public final void a(int n, int n2, int n3, int n4) {
        if (~(3 + this.c) <= ~this.e.length) {
            this.a();
        }
        this.e[this.c++] = (byte)n;
        this.e[this.c++] = (byte)n2;
        this.e[this.c++] = (byte)n3;
        this.e[this.c++] = (byte)n4;
        return;
    }

    public final void a(Buffer buffer) {
        this.a(buffer, 0, buffer.getSize());
        return;
    }

    public Stream(Buffer buffer) {
        this(buffer, 0, buffer.getSize());
    }

    public static final int floatToRawIntBits(float var0) {
        return Float.floatToRawIntBits(var0);
    }

    public final void b(int n) {
        if (~(this.c + 3) <= ~this.e.length) {
            this.a();
        }
        this.e[this.c++] = (byte)n;
        this.e[this.c++] = (byte)(n >> -926620664);
        this.e[this.c++] = (byte)(n >> -856364112);
        this.e[this.c++] = (byte)(n >> -1398007080);
        return;
    }

    private static final byte getLSB(int var0) {
        return (byte) (var0 & 0xFF);
    }

    public final void a() {
        if (~this.c < -1) {
            if (this.a < this.c + this.d) {
                throw new RuntimeException();
            }
            this.b.a(this.e, 0, this.d, this.c);
            this.d += this.c;
            this.c = 0;
            return;
        }
    }

    private final void a(Buffer buffer, int n, int n2) {
        this.a();
        this.a = n + n2;
        this.d = n;
        this.b = buffer;
        if (~this.a < ~buffer.getSize()) {
            throw new RuntimeException();
        }
    }

    public final void b(int n, int n2, int n3, int n4) {
        if (~this.e.length >= ~(this.c + 3)) {
            this.a();
        }
        this.e[this.c++] = (byte)n3;
        this.e[this.c++] = (byte)n2;
        this.e[this.c++] = (byte)n;
        this.e[this.c++] = (byte)n4;
        return;
    }

    public final void c(int n) {
        if (~this.e.length >= ~(this.c + 3)) {
            this.a();
        }
        this.e[this.c++] = (byte)(n >> 1565685872);
        this.e[this.c++] = (byte)(n >> -1963352504);
        this.e[this.c++] = (byte)n;
        this.e[this.c++] = (byte)(n >> 2025336088);
        return;
    }

    public final int b() {
        return this.d + this.c;
    }

    public static final boolean c() {
        return ~Stream.getLSB(-65536) == 0;
    }

    public final void d(int n) {
        if (~this.e.length >= ~(this.c - -1)) {
            this.a();
        }
        this.e[this.c++] = (byte)(n >> -775622168);
        this.e[this.c++] = (byte)n;
        return;
    }

    public final void e(int n) {
        this.a();
        this.d = n;
        return;
    }

    public final void b(float f) {
        if (this.e.length <= 3 + this.c) {
            this.a();
        }
        int n = Stream.floatToRawIntBits(f);
        this.e[this.c++] = (byte)n;
        this.e[this.c++] = (byte)(n >> 1386948328);
        this.e[this.c++] = (byte)(n >> -489598576);
        this.e[this.c++] = (byte)(n >> -393389960);
        return;
    }

    public final void f(int n) {
        if (~this.c <= ~this.e.length) {
            this.a();
        }
        this.e[this.c++] = (byte)n;
        return;
    }

    public Stream(Buffer buffer, int n, int n2) {
        this(buffer.getSize() >= 4096 ? 4096 : buffer.getSize());
        this.a(buffer, n, n2);
        return;
    }

    private Stream(int n) {
        this.e = new byte[n];
        return;
    }
}

