# 03 — `libhw3d.so` / `jagex3.graphics2.hw.NativeInterface`

## Binary

| | |
|---|---|
| Path | `/home/steve/git/github.com/stevefan1999-personal/void-client/libhw3d.so` |
| Size | 17 KB |
| Class | ELF64 x86-64, dynamically linked, not stripped |
| `Java_*` exports | 11 (all on `jagex3.graphics2.hw.NativeInterface`) |
| `NEEDED` | **`libjaclib.so`**, libstdc++/libm/libgcc_s/libc |

The `libjaclib.so` link is **not** because hw3d uses jaclib's heap directly — the C++ symbol cross-link is the helper `func_0x00100dc0` (an HSV/RGB blend used by `copyColours` and `copyLighting`) which lives in jaclib. Verify by symbol-resolving once. Either way, the port must keep `jaclib.memory.*` available before this layer activates, but functionally the port can self-contain the math.

**Surprise**: the C code is **not actually SIMD**. Decompiled output shows plain scalar loops — no SSE/AVX intrinsics. The "SIMD-style" descriptor on this layer was based on the multi-array argument shape, not the implementation. **Pure Java with plain `float` arithmetic will match or beat this on a modern JIT.** The Vector API (Phase 4) is optional, not required.

## Per-instance state (singleton, 0x38 bytes)

`init(int width, int height)` allocates a 0x38 struct via `operator new(0x38)` and stores it in **a single global** `nativeInterfacePeerField` — meaning **the NativeInterface is a process-wide singleton**, not per-instance. Multiple Java `NativeInterface` objects would share state. Java side currently creates exactly one (`ha_Sub3.aNativeInterface7924`).

Layout (recovered from `setSunDirection`, `setSunColour`, `setAmbient`, `initTextureMetrics`, plus reads in `copyLighting`):

```c
struct NativeInterfaceState {
    /* [0x00..0x08] reserved (likely w,h ints from init) */
    int  width;       // [0x00]   (from init param_3)
    int  height;      // [0x04]   (from init param_4)
    /* sun direction (set by setSunDirection) */
    float sun_dir_x;  // [0x08]
    float sun_dir_y;  // [0x0c]
    float sun_dir_z;  // [0x10]
    /* sun colour (set by setSunColour) — note positional argument shuffle */
    float sun_r;      // [0x14]   ← setSunColour param_1
    float sun_g;      // [0x18]   ← setSunColour param_2
    float sun_b;      // [0x1c]   ← setSunColour param_3
    /* ambient + sun-extra (set by setSunColour params 4, 5 / setAmbient) */
    float ambient;    // [0x20]   ← setAmbient param_1
    float sun_extra1; // [0x24]   ← setSunColour param_4
    float sun_extra2; // [0x28]   ← setSunColour param_5
    /* texture metrics array (set by initTextureMetrics) */
    void* texture_metrics;  // [0x30] — pointer to a short[]/byte[] indexed by texture_id*2; written as bytes [+0]=metric_a, [+1]=metric_b
    /* total = 0x38 */
};
```

`initTextureMetrics(int textureId, byte metricA, byte metricB)` writes two bytes at `state->texture_metrics + textureId*2`. The backing array allocation isn't in the decompiled methods — likely allocated inside `func_0x00100d70` (the heap ctor called from `init`).

## Per-method semantics

### `init(int w, int h)` *(0x00101260)*

```
if (peerField == NULL):
    peerField = (*env)->GetFieldID(env, getClass(this), "peer", "J")
state = operator new(0x38)
state_ctor(state, w, h)          // zeroes/inits, allocates texture_metrics array
SetLongField(this, peer, state)
```

Replacement: pure-Java struct (or static fields).

### `release()` *(0x00101120)*

`operator delete(state); SetLongField(this, peer, 0)`.

### `setAmbient(float)` *(0x00101050)*

`state->ambient = a;` (single store at 0x20).

### `setSunColour(float r, float g, float b, float extra1, float extra2)` *(0x00101070)*

Stores `r/g/b` at +0x14/+0x18/+0x1c, `extra1/extra2` at +0x24/+0x28. Argument-to-offset mapping is not the obvious order — preserve it.

### `setSunDirection(float dx, float dy, float dz)` *(0x001010e0)*

Stores at +0x08/+0x0c/+0x10. Not normalised in this method — caller is expected to pass a unit vector.

### `initTextureMetrics(int id, byte a, byte b)` *(0x00101000)*

Two-byte write at `texture_metrics + id*2`. **Bounds check is absent** — Java side must size the array correctly via the `init(w, h)` call (or wherever it sizes the metrics array).

### `copyTexCoords(float[] u, float[] v, int dstOffsetBytes, int strideBytes, int count, long dstAddress)` *(0x00101420)*

Trivial:

```c
for (i = 0; i < count; i++) {
    *(int*)(dst + dstOff) = u[i];                    // copies float as int (raw bits)
    *(int*)(dst + dstOff + 4) = v[i];
    dstOff += strideBytes;
}
```

It's literally interleaving `u[i]/v[i]` floats into a vertex buffer at user-supplied stride.

### `copyPositions(int[] x, int[] y, int[] z, short[] index, int dstOffset, int strideBytes, int count, long dstAddress)` *(0x00101940)*

```c
for (i = 0; i < count; i++) {
    int idx = index[i] & 0xFFFF;       // ushort
    *(float*)(dst + 0)  = (float) x[idx];
    *(float*)(dst + 4)  = (float) y[idx];
    *(float*)(dst + 8)  = (float) z[idx];
    dst += strideBytes;
}
```

Note `(float)*(int*)(arr+i*4)` — that's a cast from `int` to `float`, not a bit reinterpretation. The position arrays are integer model coordinates that get converted to float at gather time.

### `copyNormals(float scaleA, float scaleB, short[] nx, short[] ny, short[] nz, byte[] divider, int dstOffset, int strideBytes, int count, long dstAddress)` *(0x00101500)*

```c
for (i = 0; i < count; i++) {
    float s = (divider[i] == 0) ? scaleB : scaleA / divider[i];
    *(float*)(dst + 0) = nx[i] * s;
    *(float*)(dst + 4) = ny[i] * s;
    *(float*)(dst + 8) = nz[i] * s;
    dst += strideBytes;
}
```

The `divider` array carries vertex valence (number of triangles sharing a vertex) for normal averaging. `scaleA / divider[i]` gives 1/valence; `scaleB` is a fallback.

### `copyColours(short[] hue, byte[] alpha, long? saturation, int lightLevel, short[] index, int dstOffset, int strideBytes, int count, long dstAddress)` *(0x00101700)*

```c
for (i = 0; i < count; i++) {
    int idx = index[i] & 0xFFFF;
    rgb = hsv_to_rgb_blend(state, hue[idx], lightLevel, sat ? saturation[idx] : 0xFFFF);
    *(uint*)(dst) = rgb | ((0xFF - alpha[idx]) << 24);
    dst += strideBytes;
}
```

The colour blend `func_0x00100dc0(state, hue, level, sat)` is the HSV→RGB conversion that lives in the C++ helper (linked from libjaclib). **Port this kernel from scratch in Java** by reading the libjaclib source for that function. If the inner conversion is non-trivial, decompile `func_0x00100dc0` in libjaclib and document in `02-jaclib-memory.md` follow-up.

### `copyLighting(short[] hue, byte[] alpha, long? saturation, short[] nx, short[] ny, short[] nz, byte[] divider, int lightLevel, int normalScale, short[] index, int dstOffset, int strideBytes, int count, long dstAddress)` *(0x00101aa0)*

The biggest method. Combines `copyColours` and `copyNormals` plus a Phong-ish lighting equation:

```
n_dot_l = (nx*sun_x + ny*sun_y + nz*sun_z) * (1/127) [or /(divider * 127) when divider != 0]
factor = ambient + n_dot_l * (sun_extra1/normalScale  if n_dot_l >= 0  else  sun_extra2/normalScale)

base_rgb = hsv_blend(hue[idx], lightLevel, sat ? saturation[idx] : 0xFFFF)

r = clamp((base_rgb >> 16 & 0xFF) * sun_r * factor, 0..255)
g = clamp((base_rgb >>  8 & 0xFF) * sun_g * factor, 0..255)
b = clamp((base_rgb       & 0xFF) * sun_b * factor, 0..255)

*(uint*)dst = b | (g << 8) | (r << 16) | ((0xFF - alpha[idx]) << 24)
dst += stride
```

The constants `_UNK_00101fd0`, `_UNK_00101fd4`, `_UNK_00101fd8` are float literals in `.rodata`. Read via `mcp__ghidra-mcp__read_memory` at `0x00101fd0`:

```
bytes : 00 00 40 44 | ab aa 2a 3b | 00 00 80 43 | 01 1b 03 3b
floats:   768.0f    | ~1/384      |   256.0f    | ~1/500
```

Decoded as IEEE 754 little-endian:

| Symbol | Hex | Decimal (decoded as float) |
|---|---|---|
| `_UNK_00101fd0` | `0x44400000` | `768.0f` |
| `_UNK_00101fd4` | `0x3b2aaaab` | `1.0f / 384.0f` (≈ `0.00260416667f`) |
| `_UNK_00101fd8` | `0x43800000` | `256.0f` |
| `_UNK_00101fdc` | `0x3b031b01` | ≈ `0.00200004f` (≈ `1/500`) — present in `.rodata` but no read-site appeared in `copyLighting`; likely consumed by another method (`copyNormals` scaleA path?). Bake as a named constant for completeness. |

The `768.0f = 3 × 256.0f` and `1/384 = 1/(3 × 128)` pairing strongly suggests this is an **integer normal** scale factor: int16 normals (range ±32767) are interpreted as ±127 unit vectors, and the 3× term covers the three-component dot product without an extra divide. Bake the four constants verbatim into the Java port's `NativeInterface`.

The negative-clamp behaviour `if ((int)val < 0) val = 0` (`uVar15` = 0) prevents wrap-around when the lighting multiplier saturates negative.

## Implications for the port

1. **Plain Java math**, no Vector API needed for Phase 1. Expected throughput: 3–5x slower than the scalar C version due to JNI overhead removal cancelling out the JIT inline gains, then equalising or beating after JIT warm-up.
2. **Singleton state**: replace `nativeInterfacePeerField` with a `static final NativeInterfaceState STATE = new NativeInterfaceState();`. Java side will instantiate `NativeInterface` once but the static field is fine.
3. **Output via raw pointer**: every copy* method gets a `long dstAddress` from `NativeHeap.getBufferAddress`. Use `MemoryUtil.memPutFloat(addr, value)` / `memPutInt(addr, value)` for direct writes. Or reconstruct a `ByteBuffer.position()`-based view if MemoryUtil is too low-level — but pointer writes match the original semantics most cleanly and dodge bounds-check overhead.
4. **HSV blend kernel**: factor it into a private helper that mirrors `func_0x00100dc0`. Likely 10–15 lines. Track in `02-jaclib-memory.md` once decompiled.

## Open questions

- ~~The `_UNK_00101fd0` family of float constants~~ → resolved (table above).
- Verify whether `init(w, h)` allocates the texture_metrics array large enough for all texture IDs the client will register, or whether the client calls `init` with a specific cap. Phase 1 implementation should use `Map<Integer, byte[]>` to avoid the question.
- `state[0x00]` and `state[0x04]` are reserved — confirm they hold w/h and aren't accessed by any path we missed.
