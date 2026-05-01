# 05 — LWJGL 2.9.3 vs LWJGL 3.3.5 (CheerpJ port)

## Why downgrade

The original Phase 1 port targeted LWJGL 3.3.5 + lwjgl3-awt because it's the only modern, supported LWJGL line. The user's deployment target is **CheerpJ** — a Java VM that compiles JVM bytecode to WebAssembly and runs in the browser — and CheerpJ does not have a working LWJGL 3 backend. CheerpJ's WebGL bridge emulates the **LWJGL 2** JNI surface specifically. Targeting LWJGL 2.9.3 (the last 2.x release) is therefore mandatory for the browser build.

The desktop build will run on LWJGL 2.9.3 too — it's the same artefact. We accept LWJGL 2's age (2014) because CheerpJ only meets us there.

## Architectural diff

The two libraries share the package `org.lwjgl.opengl` and most class names (`GL11`, `GL12`, …, `ARBVertexBufferObject`, `EXTFramebufferObject`, …), but the call shapes diverge sharply.

| Concern | LWJGL 2.9.3 | LWJGL 3.3.5 |
|---|---|---|
| **Maven group** | `org.lwjgl.lwjgl` | `org.lwjgl` |
| **Native artefact** | `lwjgl-platform:2.9.3:natives-{linux,windows,osx}` (one fat jar per OS, classifiers ship the platform `.so`/`.dll`/`.dylib`) | `lwjgl::natives-{linux,linux-arm64,windows,windows-arm64,macos,macos-arm64}` (per-OS+arch) |
| **GL function pointer table** | `org.lwjgl.opengl.GLContext.useContext(...)` runs once per thread; subsequent calls dispatch via the auto-loader | `org.lwjgl.opengl.GL.createCapabilities()` runs once per (thread,context); per-thread function table is pre-resolved |
| **Buffer-pointer overloads** | `glBufferData(int, ByteBuffer, int)` only; `nXxx(...,long)` does not exist | `nglBufferData(int, long, long, int)` accepts a raw native address |
| **Primitive-array overloads** | NO `T[]` overloads anywhere; callers must wrap arrays in direct buffers via `BufferUtils.createXxxBuffer(int)` | `T[]` overloads on most calls (LWJGL allocates a stack buffer internally) |
| **Memory utilities** | `org.lwjgl.MemoryUtil` (small surface: `getAddress(Buffer)`, `getNewByteBuffer(long, int)`, `memCopy`) | `org.lwjgl.system.MemoryUtil` (large surface: `memAddress`, `memAlloc/Free/Calloc`, `memPutFloat`, `memByteBuffer`, …) |
| **Stack allocator** | none | `org.lwjgl.system.MemoryStack` (per-thread stack pool, RAII close) |
| **Direct buffer creation** | `org.lwjgl.BufferUtils.createByteBuffer(int)` etc. | same `BufferUtils` exists, plus `MemoryUtil.memAlloc(int)` |
| **GL handle width** | ARB shader objects use `int` handles throughout (`ARBShaderObjects.glGetUniformLocationARB(int, ...)`) | LWJGL 3 also uses `int` for ARB handles, but exposes the GL2.0+ unified handle types as `int` (no narrowing required) |
| **Display / window** | `org.lwjgl.opengl.Display` (singleton) or `org.lwjgl.opengl.AWTGLCanvas` (extends `java.awt.Canvas`, abstract `paintGL()`) | GLFW (`org.lwjgl.glfw.GLFW`) for windows; `lwjgl3-awt`'s `PlatformGLCanvas` for AWT embedding |
| **Embed in existing AWT Canvas** | `Display.setParent(canvas); Display.create(pixelFormat)` reparents the GL drawable to any AWT Canvas via JAWT | `PlatformGLCanvas.create(canvas, attribs, effective)` (lwjgl3-awt 0.2.x) |
| **Pixel format** | `org.lwjgl.opengl.PixelFormat(bpp, alpha, depth, stencil, samples)` | `org.lwjgl.opengl.awt.GLData` (public-field bag) |
| **Pbuffer support** | `org.lwjgl.opengl.Pbuffer` (legacy off-screen FBO predecessor) | dropped — use FBOs |
| **GLU** | `org.lwjgl.util.glu.GLU` (in `lwjgl_util.jar`) | dropped (use GLM-style libs) |
| **Threading model** | Each thread that uses GL must call `GLContext.useContext(...)` once; subsequent calls are dispatched via thread-local pointers | `GL.createCapabilities()` per (thread,context); same idea, different API |
| **Module / ModuleLayer** | None — single jar | LWJGL 3 ships JPMS modules; running on a module path requires `--add-modules`/exports |

## Implication for void-client

The Phase 1 port relied on LWJGL 3 features that simply don't exist in 2.9.3:

1. **No `nXxx(...,long ptr)` long-overloads.** The obfuscated client's hot path is `OpenGL.glBufferDataARBa(target, size, long ptr, usage)` where `ptr` came from `NativeHeap.getBufferAddress`. In the LWJGL 3 port we forwarded the long straight through. In LWJGL 2 we have to translate that long back into a `ByteBuffer`. The chosen approach: mint **synthetic long handles** in `NativeHeap.getBufferAddress` (the int ID widened to long), and resolve them at the OpenGL.java boundary via a static `NativeHeap.lookupBuffer(long)` reverse map. The obfuscated client never inspects the long bits — it only passes them through — so the contract change is invisible upstream.

2. **No `org.lwjgl.system.MemoryUtil`.** Anywhere we used `memAddress(buf)` / `memAlloc` / `memPutFloat` / `memPutInt` / `memCopy`, the replacement is:
   - `MemoryUtil.memAddress` → `org.lwjgl.MemoryUtil.getAddress(buf)` (only when actually needed; usually we can skip it by passing the buffer directly)
   - `memAlloc(int)` → `BufferUtils.createByteBuffer(int)` or `ByteBuffer.allocateDirect(int).order(nativeOrder())`
   - `memFree` → no-op (let the GC reclaim direct buffers; on CheerpJ there's no manual free anyway)
   - `memPutFloat(addr, v)` / `memPutInt` → `buffer.putFloat(offset, v)` / `buffer.putInt(offset, v)` on a `ByteBuffer` resolved via `lookupBuffer`
   - `memByteBuffer(addr, len)` → `lookupBuffer(addr).duplicate().position(off).limit(off+len)`

3. **No `MemoryStack`.** Replace per-call stack pushes with `BufferUtils.createIntBuffer(n)` (heap-allocated direct buffer). Slightly more GC pressure than LWJGL 3's stack but invisible at the API boundary.

4. **No `lwjgl3-awt`'s `PlatformGLCanvas`.** Replace with `Display.setParent(canvas) + Display.create(PixelFormat)` for the embedded path. `Display` is a singleton — exactly one GL context across the whole JVM — which matches the obfuscated client's actual runtime shape (it builds one OpenGL per JFrame).

5. **No primitive-array overloads.** Every method that took `T[]` (e.g. `GL11.glLightfv(int, int, float[])`) needs a `BufferUtils.createFloatBuffer(n).put(arr).rewind()` wrapper. The fast path stays the same, just with a per-call direct-buffer allocation.

6. **No JPMS module conflict with `netscape.javascript`.** LWJGL 2 doesn't trigger the `jdk.jsobject` split-package issue we hit on JDK 21+ (because LWJGL 2 doesn't ship a module-info.java). This is incidental but means we don't need `--add-modules jdk.jsobject` on the build.

## CheerpJ-specific considerations

- **Avoid `sun.misc.Unsafe`.** CheerpJ implements Unsafe via JS, but several methods are stubs. Direct buffer construction via `Class.forName("java.nio.DirectByteBuffer")` reflection (the LWJGL 3 path) does not work. Use only public `ByteBuffer.allocateDirect`.
- **Avoid `--add-opens` / `--add-exports`.** CheerpJ runs the bytecode straight; module flags don't apply, but a build that depends on opens at compile time will fail to load.
- **Direct buffer addresses are meaningless under CheerpJ.** The synthetic-long-handle scheme NativeHeap uses is mandatory — even if Unsafe worked, no real native pointer maps to a WebGL buffer object on the JS side.
- **Bundle natives anyway for desktop.** `natives-linux` / `natives-windows` / `natives-osx` classifiers stay in the shadowJar so the same fat jar runs on a desktop JRE without further configuration; CheerpJ ignores them (it provides its own WebGL JNI emulation at JS-load time).

## Migration recipe (applied in this branch)

1. `nativeport/build.gradle.kts`: drop `org.lwjgl:lwjgl-bom`, `org.lwjgl:lwjgl-opengl`, `org.lwjgl:lwjgl-jawt`, `org.lwjglx:lwjgl3-awt`. Add `org.lwjgl.lwjgl:lwjgl:2.9.3`, `org.lwjgl.lwjgl:lwjgl_util:2.9.3`, plus per-OS `lwjgl-platform:2.9.3:natives-*` runtime classifiers.
2. `jaclib.memory.heap.NativeHeap`: drop `MemoryUtil.memAlloc`/`memFree`/`memAddress`. Allocate via `ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())`. Return `((long) id) & 0xFFFFFFFFL` from `getBufferAddress` (synthetic). Add `public static ByteBuffer lookupBuffer(long)`.
3. `jaclib.memory.NativeBuffer`: replace `MemoryUtil.memByteBuffer(addr, len)` with `NativeHeap.lookupBuffer(addr).duplicate().position(off)`.
4. `jagex3.graphics2.hw.NativeInterface`: replace `MemoryUtil.memPutFloat/memPutInt` writes with `ByteBuffer.putFloat(off, v)` / `putInt(off, v)` on a buffer resolved via `lookupBuffer` once at the top of each kernel.
5. `jaggl.OpenGL`: rewritten end-to-end. Lifecycle uses `Display.setParent` + `PixelFormat`. GL calls use LWJGL 2's Buffer-only overloads; primitive arrays go through `BufferUtils.createXxxBuffer`. Long-pointer methods (`glBufferDataARBa`, `glBufferSubDataARBa`) decode synthetic handles via `NativeHeap.lookupBuffer`. Long-offset methods (`glDrawElements`, `gl{Vertex,TexCoord,Normal,Color}Pointer`) use LWJGL 2's `(int, int, int, long)` offset overloads.

## Open questions

- **CheerpJ launch flags.** CheerpJ documents `--enable-native-access=ALL-UNNAMED` as needed for some libraries; not yet validated for LWJGL 2 specifically. Confirm during browser smoke-test.
- **JOrbis under CheerpJ.** Pure Java, no JNI, should run unchanged. Validate.
- **`Display.setParent` re-entrancy.** Calling it from a non-EDT thread sometimes blocks; if the obfuscated client's `OpenGL.init` runs off-EDT we may need to wrap in `SwingUtilities.invokeAndWait`. Test on the desktop build first.
- **Pbuffers.** LWJGL 2 has `org.lwjgl.opengl.Pbuffer`. If the obfuscated client takes that path, restoring it is straightforward (the LWJGL 3 port stubbed it because pbuffers were dropped in 3.x). For now keep stubs and verify renderer-picker doesn't pick the pbuffer path.
