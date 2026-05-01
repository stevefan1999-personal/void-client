# 02 — `libjaclib.so` / `jaclib.memory.*`

## Binary

| | |
|---|---|
| Path | `/home/steve/git/github.com/stevefan1999-personal/void-client/libjaclib.so` |
| Size | 45 KB |
| Class | ELF64 x86-64, dynamically linked, not stripped |
| `Java_*` exports | 16 (covers `jaclib.memory.*`, `jaclib.peer.Peer`, `jaclib.hardware_info.HardwareInfo`) |
| `NEEDED` | `libstdc++.so.6`, `libm.so.6`, `libgcc_s.so.1`, `libc.so.6` (no GL/JAWT) |

Pure-libc / libm / libstdc++. The "heap" is just `operator new` for one big struct plus per-buffer `operator new` — no `mmap`, no shared memory.

## JNI export map

| Java method | Address |
|---|---|
| `jaclib.memory.heap.NativeHeap.allocateHeap(int)` | `0x00103bd0` |
| `jaclib.memory.heap.NativeHeap.allocateBuffer(int, boolean)` | `0x00103d10` |
| `jaclib.memory.heap.NativeHeap.deallocateBuffer(int)` | `0x00103e70` |
| `jaclib.memory.heap.NativeHeap.deallocateHeap()` | `0x00103e00` |
| `jaclib.memory.heap.NativeHeap.getBufferAddress(int)` | `0x00103ef0` |
| `jaclib.memory.heap.NativeHeap.get(int, byte[], int, int, int)` | `0x00103f70` |
| `jaclib.memory.heap.NativeHeap.put(int, byte[], int, int, int)` | `0x00103ab0` |
| `jaclib.memory.NativeBuffer.get` / `put` | `0x00104090` / `0x001040b0` (delegates to heap variants) |
| `jaclib.memory.Stream.floatToRawIntBits(float)` | `0x001040e0` (passthrough — `return param_1`) |
| `jaclib.memory.Stream.getLSB(int)` | `0x001040d0` (passthrough — `return param_3`) |
| `jaclib.peer.Peer.init` | `0x001034b0` |
| `jaclib.hardware_info.HardwareInfo.*` | `0x00104ea0` … |

## Heap layout (0x828 bytes / 2088)

`allocateHeap(int initialSize)` does:

```
heap = operator new(0x828);
heap_ctor(heap, initialSize);            // func_0x00103228
SetLongField(this, "peer", heap);
```

Inferred layout based on `getBufferAddress` and `deallocateBuffer`:

```c
struct NativeHeap {
    /* [0x00..0x20] header — initialSize, total bytes used, free-list head, etc. */
    char        header[0x20];

    /* [0x20..0x820] 128 bucket heads, 16 bytes each = doubly-linked list sentinels */
    struct {
        struct BufferEntry* next;    // [+0x00]
        struct BufferEntry* prev;    // [+0x08] points back at sentinel
    } buckets[128];

    /* [0x820..0x828] tail / pad */
};

struct BufferEntry {
    struct BufferEntry* next;     // [+0x00] in primary list (bucket)
    struct BufferEntry* prev;     // [+0x08]
    int                 id;       // [+0x10] full buffer id (matches Java arg)
    int                 size;     // [+0x14]
    struct BufferEntry* alt_next; // [+0x18] in second list (probably free-list / size-class list)
    struct BufferEntry* alt_prev; // [+0x20]
    void*               data;     // [+0x30] (== `[6]` in long-indexed decompile = offset 0x30)
};
```

**Bucket selection**: `bucket_index = id & 0x7f`. Lookup walks the bucket list and matches on `entry.id == requestedId`.

**Why two linked lists per entry**: probably one for fast hash lookup (bucket) and one for ordered free-list management. The exact second list isn't load-bearing for replacement — Java side only needs `getBufferAddress` to return a valid native pointer for a given int ID.

## Per-method semantics

### `allocateHeap(int initialSize)`

Allocates and zeros a 0x828 struct. Stores in Java `peer` field. The `initialSize` arg is forwarded to the heap constructor — likely the size of an internal slab pool. **In replacement we ignore it** because Java direct buffers are allocated lazily.

### `allocateBuffer(int size, boolean zeroed)`

Returns an `int` id. The native code maintains an internal counter; lower 7 bits select the bucket. Java callers use this as the **stable handle** they pass to `getBufferAddress`/`get`/`put`/`deallocateBuffer`. The boolean controls memset-to-zero.

In replacement: keep an `AtomicInteger` ID counter and a `Map<Integer, ByteBuffer>` (or two parallel arrays). On allocate, `MemoryUtil.memCalloc(size)` if `zeroed`, else `MemoryUtil.memAlloc(size)`.

### `getBufferAddress(int id)`

Walks `bucket = peer + 0x20 + (id & 0x7f) * 0x10`; returns `entry[6]` (`entry->data`) or 0 if not found. **This pointer is consumed by `glBufferDataARBa(*, *, long, *)` and `glDrawElements(*, *, *, long)`** — verified by reading `libjaggl.so`. So the replacement must produce a *real* native address: `MemoryUtil.memAddress(directBuffer)`.

### `deallocateBuffer(int id)`

Walks bucket → unlinks from both linked lists → `operator delete`. Replacement: `MemoryUtil.memFree(buffer)` and remove from the map.

### `deallocateHeap()`

Walks every bucket, frees every entry, then frees the heap struct. Sets Java `peer = 0` is **not** done by this method (the call site in `Class348_Sub6` or `ha_Sub2` should handle that — verify).

### `put(int id, byte[] src, int srcOffset, int len, int dstOffset)` / `get`

Looks up `address = getBufferAddress(id) + dstOffset`. Calls `(*env)->SetByteArrayRegion(env, src, srcOffset, len, address)` (vtable +0x640 = `SetByteArrayRegion`) or `GetByteArrayRegion` (+0x680). Throws if address is null.

Replacement: `ByteBuffer.put(int dstOffset, byte[] src, int srcOffset, int len)` (JDK 13+) or manual loop on JDK 8.

### `Stream.floatToRawIntBits(float)` and `Stream.getLSB(int)`

```c
return param_1;  // floatToRawIntBits — IEEE 754 bit pattern is ABI-passed identically
return param_3;  // getLSB — returns the (already-truncated) byte arg
```

Both are **identical to JDK builtins**. `Float.floatToRawIntBits()` and `(byte) i & 0xFF` respectively. Replacement deletes the natives and supplies pure-Java bodies.

## Threading

No locks visible. The class declares `synchronized` on `allocateBuffer`/`deallocateBuffer`/`get`/`put`/`getBufferAddress` (per `javap -p` output from earlier) — Java handles concurrency, the C side relies on it.

## Implications for the port

The replacement is **dramatically simpler** than the native:

```java
public final class NativeHeap {
    long peer = 1L;  // synthetic non-zero so callers' null checks pass
    private final ConcurrentHashMap<Integer, ByteBuffer> buffers = new ConcurrentHashMap<>();
    private final AtomicInteger nextId = new AtomicInteger(1);

    private final native void allocateHeap(int initialSize); // → no-op (or zero-arg ctor of map)

    final synchronized int allocateBuffer(int size, boolean zeroed) {
        ByteBuffer buf = zeroed ? MemoryUtil.memCalloc(size) : MemoryUtil.memAlloc(size);
        int id = nextId.getAndIncrement();
        buffers.put(id, buf);
        return id;
    }

    final synchronized long getBufferAddress(int id) {
        ByteBuffer b = buffers.get(id);
        return b == null ? 0L : MemoryUtil.memAddress(b);
    }

    final synchronized void deallocateBuffer(int id) {
        ByteBuffer b = buffers.remove(id);
        if (b != null) MemoryUtil.memFree(b);
    }

    final synchronized void put(int id, byte[] src, int srcOff, int len, int dstOff) {
        ByteBuffer b = buffers.get(id);
        if (b == null) throw new IllegalStateException("buffer " + id + " not allocated");
        b.position(dstOff).put(src, srcOff, len);
    }
    /* get is the mirror of put */
}
```

**Key detail**: don't drop the `synchronized` modifier in the replacement — `javap -p` reports the original methods as synchronized, and changing that breaks signature parity (the obfuscated client doesn't care about thread safety here, but the JVM verifier compares method modifiers when linking).

## HSL→RGB blend kernel (cross-binary note)

The colour helper called from `libhw3d.so`'s `copyColours` / `copyLighting` as
`func_0x00100dc0(state, hue16, lightLevel, satOrTexId)` does **not** live in
`libjaclib.so` after all — Ghidra resolves it to `_ZN15NativeInterface7hsl2rgbEtjj`
**inside `libhw3d.so` itself**, at `0x00100ee0`. The "jaclib" association is
because the `*param_1` palette table that the kernel dereferences is supplied
by `jaclib::graphics::ColourUtils::getHSLto{RGB,BGR}Table()` (externals
`_ZN6jaclib8graphics11ColourUtils16getHSLto{RGB,BGR}TableEv` at
`0x00304028` / `0x00304030`) — i.e. the table comes *from* jaclib but the
kernel lives in hw3d.

### Decompile (verbatim shape)

```c
uint hsl2rgb(long *state, ushort hue16, uint lightLevel, uint satOrTexId) {
    uVar2 = (hue16 & 0x7f) * lightLevel >> 7;
    uVar3 = (uVar2 < 2)    ? 2
          : (uVar2 > 0x7e) ? 0x7e
                           : uVar2;
    uVar3 = ((uint*) state[0])[(uVar3 + (hue16 & 0xff80))]; // palette lookup

    if (satOrTexId != 0xffff) {
        byte *tm = (byte*) state[6] + satOrTexId * 2;
        if (tm[0] != 0) {
            // alpha-lerp of (rgb) toward a level-scaled tint
            tint_rb = (lightLevel < 0x80) ? (lightLevel*0x020202 & 0x00ff00ff) : 0x00ff00ff;
            tint_g  = (lightLevel < 0x80) ? (lightLevel*0x020202 & 0x0000ff00) : 0x0000ff00;
            inv = 0x100 - tm[0];
            uVar3 = ((tint_g  * tm[0] + (uVar3 & 0x0000ff00) * inv) & 0x00ff0000)
                  + ((tint_rb * tm[0] + (uVar3 & 0x00ff00ff) * inv) & 0xff00ff00) >> 8;
        }
        if (tm[1] != 0) {
            mul = tm[1] + 0x100;
            // per-channel mul, clamp to 0xffff, repack
            ...
        }
    }
    return uVar3;
}
```

### Algorithm

1. Treat `hue16` as Jagex's packed HSL: bits 15..10 = hue (0..63), bits 9..7 =
   saturation (0..7), bits 6..0 = lightness (0..127).
2. Modulate lightness by `lightLevel` (`>> 7`), clamp to `[2, 0x7e]`.
3. Index a 65536-entry HSL→RGB palette at `state[0]` (provided by
   `jaclib::graphics::ColourUtils`). The synthesised inline equivalent is
   classic HSL→RGB with the hue/sat/light unpacking above.
4. If `satOrTexId != 0xFFFF` it is **a texture id**, not a saturation value.
   Look up two bytes at `state[6][satOrTexId*2]` (the `textureMetrics` blob
   populated by `Java_jagex3_graphics2_hw_NativeInterface_initTextureMetrics`).
5. Byte 0 ("blend") alpha-lerps the colour toward a tint that is white when
   `lightLevel >= 0x80` and `lightLevel*0x020202` (a level-scaled grey/red)
   otherwise. Mask `0xff00ff` / `0xff00` keep the channel arithmetic packed.
6. Byte 1 ("boost") multiplies each channel by `(byte1 + 0x100)`, clamps to
   `0xFFFF`, takes the high byte — i.e. brightness scaling with saturation.

### Java port

`nativeport/src/main/java/jagex3/graphics2/hw/NativeInterface.java :: hsvBlend`
implements the algorithm 1:1 against the decompile, using
`hslPaletteEntry(int)` (inline HSL→RGB synthesis) where the native code would
have read the precomputed palette. The `saturation`/`textureId` rename in
`copyColours` and `copyLighting` documents that the parameter is a texture
index, not a saturation scalar.

## Open questions

- `jaclib.peer.Peer.init` (`0x001034b0`) — likely sets up the global JNIEnv cache or a class-id table. Decompile and document if Phase 1 needs it. **Probably not needed** because `Peer` is non-final and most callers go through subclass overrides.
- `HardwareInfo.getCPUInfo`, `getDXDiagDisplayDevicesProps`, `getDXDiagSystemProps`, `getOpenGLProps` — these read CPU strings, GL strings, DXDIAG properties (Windows-only, **likely empty on Linux**). Verify whether the client gates on these results before logging in. If yes, replacement returns hard-coded JDK-derived strings.
