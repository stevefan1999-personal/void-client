# 01 — `libjaggl.so` / `jaggl.OpenGL`

## Binary

| | |
|---|---|
| Path | `/home/steve/git/github.com/stevefan1999-personal/void-client/libjaggl.so` |
| Size | 85 KB |
| Class | ELF64 x86-64, dynamically linked, **not stripped** |
| BuildID | `894fd0213464d765dbc9804847ee874a18773fa3` |
| Functions seen by Ghidra | 450 (after auto-analysis) |
| `Java_*` exports | 168 (covers `jaggl.OpenGL` + `jaggl.MapBuffer`) |
| `NEEDED` | `libGL.so.1`, `libjawt.so`, `libstdc++.so.6`, `libm.so.6`, `libgcc_s.so.1`, `libc.so.6` |
| Imports of interest | `glX*` (GLX 1.3+), `JAWT_GetAWT`, ~140 raw `gl*` symbols, ARB extensions resolved at runtime via `glXGetProcAddress` |

**Verdict**: this is a **thin GL bridge**, not a renderer. Every Java native method is one of three shapes:

1. **One-liner forwarders** — most `glXxx` methods are tail calls into `libGL.so.1` (some via `glXGetProcAddress` for ARB extensions).
2. **Critical-array wrappers** — methods taking `T[] array, int offset` use `GetPrimitiveArrayCritical`/`ReleasePrimitiveArrayCritical` (JNIEnv vtable offsets `0x6f0` / `0x6f8`) for fast pinning, then offset by `+ idx*sizeof(T)`.
3. **Context-management methods** — `init`, `setSurface`, `attachPeer`, `surfaceResized`, `swapBuffers`, `release`, `prepareSurface`, `releaseSurface`, `setPbuffer`, `releasePbuffer`, `createPbuffer`, `arePbuffersAvailable`, `setSwapInterval`, `detachPeer` — these manipulate the **peer struct** (40 bytes, stored in the `OpenGL.peer` long field).

Replacement strategy: **swap the entire native lib for an LWJGL 3 + lwjgl3-awt facade**. The peer struct disappears because LWJGL holds context state per-thread in `GLCapabilities`. Every `glXxx` becomes a call into `org.lwjgl.opengl.GL{11,12,13,14,15,20,21,30}` or `ARB*`/`EXT*` ext classes.

## Peer struct (40 bytes / 0x28)

Allocated by `init` via `func_0x00107798(0x28)` (`operator new(0x28)`) and stored in the Java `peer` long field. Layout inferred from `setSurface` and `swapBuffers`:

```c
struct GlPeer {
    Display*   display;    // [0x00] X11 Display pointer (from JAWT)
    GLXFBConfig fbconfig;  // [0x08] FB config index / pointer
    GLXDrawable drawable;  // [0x10] GLX drawable backing the AWT surface
    /* [0x18] padding / vptr? */
    GLXContext ctx;        // [0x20] GLX context (created in init via glXCreateNewContext)
};
```

The exact field offsets are off by a stride compared to the decompile (it indexes as `puVar5[0]`, `puVar5[2]`, `puVar5[4]` — all `long*`, so 0x00, 0x10, 0x20). For replacement we only need to know that **callers never touch the peer field directly**; only the JNI shim reads it. The replacement can leave `peer` set to a synthetic non-zero value (or zero) without affecting client logic.

## Critical methods

### `init(Object surface, int w, int h, int bpp, int depthBits, int stencilBits)`  *(0x00109390)*

1. `JAWT_GetAWT(env, &awt)` (`func_0x00107638`).
2. `operator new(0x28)` allocates peer.
3. `func_0x00106fb8(peer, awt, w, h, bpp, depth, stencil, 0)` — runs the GLX setup: `glXChooseFBConfig`, `glXCreateNewContext`, `glXMakeContextCurrent`. Returns success.
4. **First-call only**: walks a long table of extension function names (`glGenBuffersARB`, `glBindBufferARB`, …, `glRenderbufferStorageMultisampleEXT`, `glActiveTextureARB`, `glTexImage3DEXT`, `glCopyTexSubImage3DEXT` — visible as `UNK_0010ba5f`–`UNK_0010beaf` blob), calling `glXGetProcAddress` for each, storing pointers in `PTR_glXxx_*` slots. Sets `extensionsInitialised = 1`.
5. `(*env)->GetObjectClass(env, this)` then `GetFieldID(env, cls, "peer", "J")` then `SetLongField(env, this, fid, peer)`. **Field name is literally `"peer"` and type is `J` (long)**.

Replacement: LWJGL 3 + `AWTGLCanvas` from `lwjgl3-awt` does the GLX setup itself. We don't need to call `glXGetProcAddress` — `GL.createCapabilities()` after context bind populates LWJGL's per-thread function-pointer dispatch.

### `setSurface(Object surface)`  *(0x00109290)*

Re-targets the GLX context to a new drawable (e.g. after window reparent). Reads `peer` field, queries the drawable from JAWT (or falls back to `peer[1]`'s drawable), updates `peer[2]`, calls `glXMakeContextCurrent(display, drawable, drawable, ctx)`.

`attachPeer` *(0x001091d0)* is the **fast path** of the same operation: only re-binds when `peer[4] != glXGetCurrentContext()`. The Java side calls this on every frame; the JNI side cheaps out.

Replacement: LWJGL's `AWTGLCanvas.beforeRender()` already handles the equivalent.

### `swapBuffers()`  *(0x00109170)*

Direct: `glXSwapBuffers(peer[0]=display, peer[2]=drawable)`. No state checks.

Replacement: `AWTGLCanvas.swapBuffers()` or the equivalent LWJGL3-AWT call.

### `surfaceResized(Object surface)`  *(0x00108910)*

Calls some JAWT helper (`func_0x001076b8`) to query new drawable dims, then calls a Java callback on the `OpenGL` instance with `(width, height)`. The decompile is mangled (Ghidra "switch with 1 destination" warning + spurious exception path) but the semantic is: **notify the renderer of the new framebuffer size so it can call `glViewport`**.

Replacement: forward to LWJGL after the AWT canvas resize event fires.

### `release()`  *(0x00109a50)*

Reads `peer` field; if non-zero, calls cleanup (`func_0x00107308` = `glXMakeContextCurrent(NULL)` + `glXDestroyContext`), then `operator delete`, then sets `peer = 0`.

Replacement: `AWTGLCanvas.disposeCanvas()` or `GL.destroy()`.

## Buffer / pointer methods

These three are the hot path and the only places where a `long` from Java is treated as a **real native pointer**, not an opaque handle:

### `glBufferDataARBa(int target, int size, long ptr, int usage)`  *(0x001079b0)*

```
(*PTR_glBufferDataARB)(target, size, ptr, usage);
```

Pure tail call. **`ptr` is the raw native address** of an arena buffer (returned by `NativeHeap.getBufferAddress`).

### `glBufferSubDataARBa(int target, int offset, long ptr, int size)`  *(0x001079d0)*

Identical pattern.

### `glDrawElements(int mode, int count, int type, long indices)`  *(0x00108030)*

```
(*PTR_glDrawElements)(mode, count, type, indices);
```

When a VBO is bound to `GL_ELEMENT_ARRAY_BUFFER`, `indices` is interpreted as an offset into that VBO. When no VBO is bound, it's a raw client pointer. Both work because the value passes through unchanged.

Replacement: LWJGL has `GL15.nglBufferData(target, size, ptr, usage)`, `GL15.nglBufferSubData(target, offset, size, ptr)`, `GL11.nglDrawElements(mode, count, type, indices)` — accepting the same `long` pointer. **Use the `n*` (native) overloads, not the `ByteBuffer` overloads, so we keep the existing call sites unchanged.**

## Critical-array methods

The `*v(int, int, T[], int)` and `glTexImage*`/`glReadPixels*` methods follow this template:

```c
ptr = (*env)->GetPrimitiveArrayCritical(env, jarray, NULL);   // vtable +0x6f0
glXxx(..., ptr + offset * sizeof(T));
(*env)->ReleasePrimitiveArrayCritical(env, jarray, ptr, 0);   // vtable +0x6f8 — mode 0 = copy back
```

Examples: `glTexImage2Df`, `glReadPixelsi`, `glReadPixelsub`, `glLoadMatrixf`, `glMultMatrixf`, `glLightfv`, `glMaterialfv`, `glProgramRawARB`, `glShaderSourceRawARB`, `glUniformMatrix*ARB`, `glProgramLocalParameter4fvARB`, `glDeleteBuffersARB`, `glDeleteFramebuffersEXT`, `glDeleteRenderbuffersEXT`, `glDeleteTextures`, `glGenBuffersARB`, `glGenFramebuffersEXT`, `glGenRenderbuffersEXT`, `glGenTextures`, `glDrawBuffersARB`, `glGetFloatv`, `glGetIntegerv`, `glGetInfoLogARB`, `glGetObjectParameterivARB`, `glGetProgramivARB`, `glFogfv`, `glLightModelfv`, `glTexEnvfv`, `glTexGenfv`, `glDrawPixelsi`, `glDrawPixelsub`, `glTexImage1Dub`, `glTexImage2Di`, `glTexImage2Dub`, `glTexImage3Dub`, `glTexSubImage2Df`, `glTexSubImage2Di`, `glTexSubImage2Dub`.

Notable: `glTexImage2Df(target, level, ifmt, w, h, border, fmt, type, float[] pixels, int offset)` calls `glTexImage2D(...)` with `pixels + offset*4`. **The `offset` is in array elements, not bytes.** Replacement uses LWJGL's `GL11.glTexImage2D(target, ..., FloatBuffer)` with `position(offset)` set, or `nglTexImage2D` with the native pointer arithmetic done in Java.

## `_ub` / `_i` / `_f` overload dispatch

Several entry points (`glReadPixels`, `glTexImage2D`, `glTexSubImage2D`, `glBufferData`, `glColor*`, `glVertex*`, `glTexCoord*`) have suffixed Java method names (`glTexImage2Df` for `float[]`, `glTexImage2Di` for `int[]`, `glTexImage2Dub` for `byte[]`) so the JNI side knows which array type to pin. **Preserve the suffix exactly** in the Java replacement — the obfuscated client calls these by name.

## `jaggl.MapBuffer`

Not seen as a JNI export here — `MapBuffer` is implemented in pure Java already (it just wraps the result of `glMapBufferARB`, which returns `void*` cast to `long`). The Java side then reads/writes via `Unsafe`-style accesses or `ByteBuffer.allocateDirect(0).address(...)` patterns. The replacement uses LWJGL's `GL15.glMapBuffer(target, access)` which returns a `ByteBuffer` directly — wrap it.

## Threading contract

The native code does **not** synchronise. Every method assumes the caller owns the GL context on the current thread. Java side maintains this by serialising all GL work through the renderer-toolkit thread (held in `Class14`/`ha_Sub2`).

Replacement: same contract. LWJGL is also context-per-thread.

## Implications for the port

| Original behaviour | LWJGL 3 equivalent |
|---|---|
| `init` allocates 40-byte peer, runs GLX setup, resolves ARB extensions | `AWTGLCanvas` + `GL.createCapabilities()`. Set `OpenGL.peer = 1L` (any non-zero value) so existing null checks pass. |
| `setSurface`/`attachPeer` re-bind context | `AWTGLCanvas.beforeRender()` |
| `swapBuffers` → `glXSwapBuffers` | `AWTGLCanvas.swapBuffers()` |
| `release` → `glXDestroyContext` + delete peer | `AWTGLCanvas.disposeCanvas()`. Set `OpenGL.peer = 0`. |
| `glXxx(*, *, T[], int)` via `GetPrimitiveArrayCritical` | `org.lwjgl.opengl.GLxx.glXxx(*, *, T[]/Buffer)` — LWJGL handles array pinning |
| `glXxx(*, *, long ptr, *)` (raw pointer) | `GLxx.nglXxx(*, *, ptr, *)` — pass the long through unchanged. The `MemoryUtil.memAddress(ByteBuffer)` upstream produces a real native pointer. |
| Per-method ARB ext function-pointer table | LWJGL `GLCapabilities` does this transparently |

## Open questions

- Does the obfuscated client read `OpenGL.peer` directly anywhere, or only through native methods? **Answer (verified by grep)**: only native methods read it. So the replacement can use `peer` as an opaque flag.
- What does `setSwapInterval(int)` map to? **Likely `glXSwapIntervalEXT`** (1 = vsync on, 0 = off). Replacement: `AWTGLCanvas.setSwapInterval(n)` if exposed, else no-op.
- `arePbuffersAvailable`/`createPbuffer`/`releasePbuffer`/`setPbuffer` form a pbuffer-rendering subsystem (used for off-screen render-to-texture before FBOs took over). Modern client likely uses FBOs (`glGenFramebuffersEXT` is in the extension list). Phase 1 can stub pbuffer methods to return `false` / no-op — verify the client doesn't take the pbuffer code path on this build.
