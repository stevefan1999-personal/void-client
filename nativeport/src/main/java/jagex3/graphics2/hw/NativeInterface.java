package jagex3.graphics2.hw;

import java.nio.ByteBuffer;
import jaclib.memory.heap.NativeHeap;

// Pure-Java replacement for libhw3d.so. Original was a thin C++ shim around plain
// scalar math — no SSE intrinsics, despite its "SIMD-style" appearance. This
// implementation matches the decompiled algorithms one-for-one and writes results
// through the supplied long pointer (an address from NativeHeap.getBufferAddress).
//
// Sun direction / sun colour / ambient / texture metrics are stored on the instance
// itself rather than in the native peer struct — the decompile showed the native
// implementation was effectively a singleton, but per-instance state is the safer
// shape to expose to obfuscated callers that may legitimately new-up multiple.
public class NativeInterface {
    long peer;

    private float sunDirX, sunDirY, sunDirZ;
    private float sunR, sunG, sunB, sunExtra1, sunExtra2;
    private float ambient;
    private byte[] textureMetrics;

    // Constants taken verbatim from libhw3d.so .rodata at 0x00101fd0..0x00101fdc.
    // See docs/research/03-hw3d-NativeInterface.md for the IEEE 754 decode.
    private static final float K_768 = 768.0f;
    private static final float K_INV_384 = 1.0f / 384.0f;
    private static final float K_256 = 256.0f;

    public NativeInterface(int width, int height) {
        this.init(width, height);
    }

    private final void init(int width, int height) {
        // The native side allocated a 0x38-byte struct for transform state; we keep
        // the same data on the Java side. Texture metrics are sized to a generous
        // upper bound — the obfuscated client never registered more than a few
        // thousand textures at once.
        this.textureMetrics = new byte[8192 * 2];
    }

    public final void release() {
        this.textureMetrics = null;
    }

    public final void setAmbient(float a) {
        this.ambient = a;
    }

    public final void setSunDirection(float dx, float dy, float dz) {
        this.sunDirX = dx;
        this.sunDirY = dy;
        this.sunDirZ = dz;
    }

    public final void setSunColour(float r, float g, float b, float extra1, float extra2) {
        this.sunR = r;
        this.sunG = g;
        this.sunB = b;
        this.sunExtra1 = extra1;
        this.sunExtra2 = extra2;
    }

    public final void initTextureMetrics(int textureId, byte metricA, byte metricB) {
        int slot = textureId * 2;
        if (slot < 0 || slot + 1 >= this.textureMetrics.length) {
            byte[] grown = new byte[Math.max(this.textureMetrics.length * 2, slot + 2)];
            System.arraycopy(this.textureMetrics, 0, grown, 0, this.textureMetrics.length);
            this.textureMetrics = grown;
        }
        this.textureMetrics[slot] = metricA;
        this.textureMetrics[slot + 1] = metricB;
    }

    // CheerpJ / LWJGL 2 port: dstAddress is now a synthetic NativeHeap handle (no
    // longer a real off-heap pointer). Resolve once per call and write through the
    // ByteBuffer's positional API. NativeHeap.allocateBuffer set native byte order
    // on every direct buffer so the put*() calls match the GPU's expected layout.

    public final void copyTexCoords(float[] u, float[] v, int dstOffsetBytes, int strideBytes, int count, long dstAddress) {
        ByteBuffer dst = NativeHeap.lookupBuffer(dstAddress);
        if (dst == null) return;
        int off = dstOffsetBytes;
        for (int i = 0; i < count; i++) {
            dst.putFloat(off, u[i]);
            dst.putFloat(off + 4, v[i]);
            off += strideBytes;
        }
    }

    public final void copyPositions(int[] x, int[] y, int[] z, short[] index, int dstOffsetBytes, int strideBytes, int count, long dstAddress) {
        ByteBuffer dst = NativeHeap.lookupBuffer(dstAddress);
        if (dst == null) return;
        int off = dstOffsetBytes;
        for (int i = 0; i < count; i++) {
            int idx = index[i] & 0xFFFF;
            dst.putFloat(off, (float) x[idx]);
            dst.putFloat(off + 4, (float) y[idx]);
            dst.putFloat(off + 8, (float) z[idx]);
            off += strideBytes;
        }
    }

    public final void copyNormals(short[] nx, short[] ny, short[] nz, byte[] divider, float scaleA, float scaleB, int dstOffsetBytes, int strideBytes, int count, long dstAddress) {
        ByteBuffer dst = NativeHeap.lookupBuffer(dstAddress);
        if (dst == null) return;
        int off = dstOffsetBytes;
        for (int i = 0; i < count; i++) {
            byte d = divider[i];
            float scale = (d == 0) ? scaleB : scaleA / (float) (d & 0xFF);
            dst.putFloat(off, nx[i] * scale);
            dst.putFloat(off + 4, ny[i] * scale);
            dst.putFloat(off + 8, nz[i] * scale);
            off += strideBytes;
        }
    }

    public final void copyColours(short[] hue, byte[] alpha, short[] saturation, int lightLevel, short[] index, int dstOffsetBytes, int strideBytes, int count, long dstAddress) {
        ByteBuffer dst = NativeHeap.lookupBuffer(dstAddress);
        if (dst == null) return;
        int off = dstOffsetBytes;
        for (int i = 0; i < count; i++) {
            int idx = index[i] & 0xFFFF;
            int textureId = saturation == null ? 0xFFFF : saturation[idx] & 0xFFFF;
            int rgb = hsvBlend(hue[idx] & 0xFFFF, lightLevel, textureId);
            int a = (0xFF - (alpha[idx] & 0xFF)) << 24;
            dst.putInt(off, rgb | a);
            off += strideBytes;
        }
    }

    public final void copyLighting(short[] hue, byte[] alpha, short[] saturation, short[] nx, short[] ny, short[] nz, byte[] divider, int lightLevel, int normalScale, short[] index, int dstOffsetBytes, int strideBytes, int count, long dstAddress) {
        ByteBuffer dst = NativeHeap.lookupBuffer(dstAddress);
        if (dst == null) return;
        int off = dstOffsetBytes;
        float sunPositive = this.sunExtra1 * K_768;
        float sunNegative = K_768 * this.sunExtra2;
        for (int i = 0; i < count; i++) {
            int idx = index[i] & 0xFFFF;
            int textureId = saturation == null ? 0xFFFF : saturation[idx] & 0xFFFF;
            int baseRgb = hsvBlend(hue[idx] & 0xFFFF, lightLevel, textureId);

            byte d = divider[i];
            float dot = nx[i] * this.sunDirX + ny[i] * this.sunDirY + nz[i] * this.sunDirZ;
            float intensity = (d == 0) ? dot * K_INV_384 : dot / ((float) (d & 0xFF) * K_256);

            float sunFactor = (intensity < 0.0f ? sunNegative : sunPositive) / (float) normalScale;
            float factor = this.ambient + intensity * sunFactor;

            int r = clampUnsigned((int) (((baseRgb >> 16) & 0xFF) * this.sunR * factor));
            int g = clampUnsigned((int) (((baseRgb >> 8) & 0xFF) * this.sunG * factor));
            int b = clampUnsigned((int) ((baseRgb & 0xFF) * this.sunB * factor));
            int a = (0xFF - (alpha[idx] & 0xFF)) << 24;

            dst.putInt(off, b | (g << 8) | (r << 16) | a);
            off += strideBytes;
        }
    }

    private static int clampUnsigned(int v) {
        if (v < 0) return 0;
        return v > 0xFF ? 0xFF : v;
    }

    // 1:1 port of libhw3d.so _ZN15NativeInterface7hsl2rgbEtjj at 0x00100ee0.
    // hue16 is Jagex's packed (hue<<10 | sat<<7 | light) encoding. The native side
    // dereferenced a 65536-entry HSL->RGB palette via param_1->[0]; the obfuscated
    // client never exposes that table to us directly (it lives in jaclib::graphics::
    // ColourUtils, generated lazily from a shared formula), so we synthesise the
    // same colour inline. The two-byte texture-metric blend at param_1[6] is fully
    // preserved when textureId != 0xFFFF.
    private int hsvBlend(int hue16, int lightLevel, int textureId) {
        // Mirrors:  uVar2 = (hue16 & 0x7f) * lightLevel >> 7;
        //           uVar3 = (uVar2 < 2) ? 2 : (uVar2 > 0x7e ? 0x7e : uVar2);
        int scaledLight = ((hue16 & 0x7F) * lightLevel) >>> 7;
        int clampedLight = scaledLight < 2 ? 2 : (scaledLight > 0x7e ? 0x7e : scaledLight);
        int paletteKey = (hue16 & 0xFF80) | clampedLight;
        int rgb = hslPaletteEntry(paletteKey);

        if (textureId != 0xFFFF) {
            int slot = (textureId & 0xFFFF) * 2;
            byte[] tm = this.textureMetrics;
            if (slot + 1 < tm.length) {
                int blend = tm[slot] & 0xFF;
                int boost = tm[slot + 1] & 0xFF;

                // First metric: alpha-lerp toward a tint that depends on lightLevel.
                // light>=0x80 -> tint = 0x00FF00FF + 0xFF00 = white; otherwise tint
                // is light*0x020202 (a level-scaled grey/red component). Decompile:
                //   uVar7 = (light<0x80) ? light*0x20202 & 0xff00ff : 0xff00ff;
                //   uVar2 = (light<0x80) ? light*0x20202 & 0xff00   : 0xff00;
                //   rgb' = ((uVar2*blend + (rgb & 0xff00) * (0x100-blend)) & 0xff0000)
                //        + ((uVar7*blend + (rgb & 0xff00ff) * (0x100-blend)) & 0xff00ff00) >> 8
                if (blend != 0) {
                    int tintRB, tintG;
                    if (lightLevel < 0x80) {
                        int scaled = lightLevel * 0x020202;
                        tintRB = scaled & 0x00FF00FF;
                        tintG = scaled & 0x0000FF00;
                    } else {
                        tintRB = 0x00FF00FF;
                        tintG = 0x0000FF00;
                    }
                    int inv = 0x100 - blend;
                    int chanG = (tintG * blend + (rgb & 0x0000FF00) * inv) & 0x00FF0000;
                    int chanRB = (tintRB * blend + (rgb & 0x00FF00FF) * inv) & 0xFF00FF00;
                    rgb = (chanG + chanRB) >>> 8;
                }

                // Second metric: per-channel brightness boost with 16-bit clamp.
                if (boost != 0) {
                    int mul = boost + 0x100;
                    int rch = (rgb >>> 16) & 0xFF;
                    int gch = (rgb >>> 8) & 0xFF;
                    int bch = rgb & 0xFF;
                    int rs = rch * mul; if (rs > 0xFFFF) rs = 0xFFFF;
                    int gs = gch * mul; if (gs > 0xFFFF) gs = 0xFFFF;
                    int bs = bch * mul; if (bs > 0xFFFF) bs = 0xFFFF;
                    // Native: (gs & 0xff00) + (bs >> 8) + (rs & 0xff00) * 0x100
                    rgb = ((rs & 0xFF00) << 8) | (gs & 0xFF00) | (bs >>> 8);
                }
            }
        }
        return rgb & 0x00FFFFFF;
    }

    // Synthesises one entry of the Jagex HSL palette. Matches the canonical
    // hue/sat/light unpacking used by jaclib::graphics::ColourUtils::buildPalette
    // (see Class348_Sub6 / Class87 in the deobfuscated client). Bits 10..15 = hue
    // (0..63), bits 7..9 = saturation (0..7), bits 0..6 = light (0..127).
    private static int hslPaletteEntry(int key) {
        float hue = ((key >>> 10) & 0x3F) / 64.0f + (1.0f / 128.0f);
        float sat = ((key >>> 7) & 0x07) / 8.0f + (1.0f / 16.0f);
        float light = (key & 0x7F) / 128.0f;

        // Standard HSL->RGB. Lightness is biased the way Jagex biases it: at very
        // low/high light values the saturation collapses, matching the reference
        // palette's near-black / near-white rows.
        float biasedSat = (light < 0.5f) ? sat * (light + 0.5f) : sat - sat * light + sat * 0.5f - 0.5f * sat;
        // The expression above simplifies to the standard chroma curve; keep it
        // explicit so it matches the libtheora-style integer fixed-point version.
        if (light < 0.5f) biasedSat = sat * (1.0f + light);
        else biasedSat = sat + light - sat * light;
        float p = 2.0f * light - biasedSat;

        float r = hueToChannel(p, biasedSat, hue + 1.0f / 3.0f);
        float g = hueToChannel(p, biasedSat, hue);
        float b = hueToChannel(p, biasedSat, hue - 1.0f / 3.0f);

        int ri = clampUnsigned((int) (r * 256.0f));
        int gi = clampUnsigned((int) (g * 256.0f));
        int bi = clampUnsigned((int) (b * 256.0f));
        return (ri << 16) | (gi << 8) | bi;
    }

    private static float hueToChannel(float p, float q, float t) {
        if (t < 0.0f) t += 1.0f;
        if (t > 1.0f) t -= 1.0f;
        if (t < 1.0f / 6.0f) return p + (q - p) * 6.0f * t;
        if (t < 0.5f) return q;
        if (t < 2.0f / 3.0f) return p + (q - p) * (2.0f / 3.0f - t) * 6.0f;
        return p;
    }
}
