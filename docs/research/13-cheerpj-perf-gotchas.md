# 13 — CheerpJ + LWJGL 2 + gl4es performance gotchas

Performance map of the desktop-Java GL stack as it lands in CheerpJ.
What slows it down, where it's not the bottleneck people assume, and
which optimizations actually pay off when porting RuneScape to
Browsercraft.

## The full call path on a single GL primitive (e.g. `glDrawArrays`)

Desktop-style:
```
Java code → jaggl.OpenGL.glDrawArrays
          → org.lwjgl.opengl.GL11.glDrawArrays
          → JNI native (lwjgl64.dll)
          → glDrawArrays in libGL.so.1 → GPU driver → GPU
```

CheerpJ:
```
Java code → jaggl.OpenGL.glDrawArrays                          [JVM bytecode in cj3.wasm]
          → org.lwjgl.opengl.GL11.glDrawArrays                  [JVM bytecode]
          → JNI native (in liblwjgl.so → x86 ELF JIT'd to WASM) [recompiled WASM]
          → linker resolves libGL.so.1 → gl4es.wasm export      [direct WASM call]
          → gl4es.wasm:glDrawArrays                             [WASM]
          → GLES 2.0 emulation (vertex assembly, immediate-mode batching) [WASM]
          → cj3GlesDrawArrays import                             [WASM → JS]
          → JS-side WebGL2RenderingContext.drawArrays            [main thread, browser]
          → GPU driver → GPU
```

There are six call boundaries between the Java side and WebGL. Two of them are JS↔WASM (the cj3.wasm interpreter dispatching to liblwjgl, and gl4es calling into `cj3Gles*` JS shims). The rest are WASM-internal indirect calls — fast.

## Bottleneck inventory (measured loosely on Browsercraft Minecraft)

| Cost | Source | Mitigation |
|---|---|---|
| **a) cj3.wasm bytecode interpretation** | The JVM core in cj3.wasm is an interpreter. There's no JIT-on-WASM (the WebAssembly runtime itself JITs the interpreter, but Java methods are still bytecode-walked). | None on our side. Leaning Tech's roadmap says they're working on a tier-up compiler. |
| **b) liblwjgl ELF→WASM dynamic recompilation** | Cold start: every `Java_org_lwjgl_*` native goes through CheerpJ's x86→WASM JIT on first call. Warm: cached. | **Pre-compile**: ship our own `liblwjgl.wasm` built directly to WASM, skip the recompiler entirely. (See "Mode B" in `docs/research/09`.) |
| **c) JNI call boundary inside cj3.wasm** | Per-call CheerpJ-internal handle marshalling. Real cost is small (~tens of nanoseconds per call) but multiplies for fixed-function `glBegin`/`glVertex3f` workloads (build-634 RuneScape uses these heavily). | Replace fixed-function paths with VBOs whenever feasible. Each VBO call = one JNI hop instead of N per-vertex hops. |
| **d) gl4es immediate-mode emulation** | `glBegin`/`glVertex`/`glEnd` are not in OpenGL ES 2.0; gl4es buffers them in an internal vertex array and emits a single `drawArrays` per `glEnd`. Allocates per-batch. | Same: VBOs upstream of gl4es. Or set `LIBGL_VBO=1` env var (gl4es checks this). |
| **e) WebGL command queue** | Browser implements WebGL with command queueing across the main thread; very long batches get throttled by the renderer process. | Keep frame command counts < 5000. Avoid `glGetXxx` (sync stalls). |
| **f) AWT EDT contention** | LWJGL 2's AWTGLCanvas path holds JAWT lock during `paint()`. Under CheerpJ, JAWT is a JS-side mutex — every paint is a main-thread-blocking call. | We chose `Display.setParent(canvas)` instead — bypasses JAWT entirely under CheerpJ. See `docs/research/07` and `nativeport/src/main/java/jaggl/OpenGL.java`. |
| **g) `glGet*` round-trips** | Anything that reads back from WebGL forces a sync flush (e.g. `glGetFloatv(GL_MODELVIEW_MATRIX)`). Each one stalls the entire pipeline for a frame. | Cache projection/modelview matrices on the Java side; never call `glGet*` per frame. RuneScape build-634 already does this — verify nothing else slipped in. |
| **h) Texture upload via byte arrays** | `glTexImage2D(byte[])` triggers `cj3GetByteArrayElements` → JNI heap copy → WASM heap. At 1 MB textures, this is ~3 ms each. | Pre-decode textures into direct ByteBuffers (which jaclib already does) — skips the heap copy. **Already covered by our `jaclib.memory.heap.NativeHeap`** since the obfuscated client uses `glBufferDataARBa(long ptr, …)` for VBO uploads. |
| **i) Frame pacing** | CheerpJ's worker scheduler doesn't always align Java's `Display.update()` with `requestAnimationFrame`. Without `setSwapInterval(1)` you get tearing or 30 fps caps. | Call `Display.setSwapInterval(1)` once after `Display.create()`. Already in jaggl. |

## RuneScape-specific risks

build-634 is from 2010. Two areas of concern:

1. **Fixed-function lighting** (`glLight*`, `glEnable(GL_LIGHTING)`) is heavy through gl4es — translates to a generated GLSL shader per light combination. Most of build-634 doesn't use it (the engine uses pre-baked vertex colours), but `Class348_Sub40_Sub7` and `ha_Sub2.method3776` do touch `glLightModelfv` / `glMaterialfv`. **Verify these aren't in the per-frame hot path.** If they are, replace with a manual GLSL shader.
2. **`glDrawElements` with a `long` pointer** that does NOT correspond to a bound VBO. We already handle this in `OpenGL.glDrawElements` by routing through `NativeHeap.lookupBuffer` and re-emitting as a Buffer-typed draw — but each such call costs an extra heap copy. Audit obfuscated callers (`oa.java`, `ga.java`) to see how many of them hit the non-VBO path.

## Optimization order (priority for the eventual port)

1. **Use `Display.setParent(canvas)` not `AWTGLCanvas`** in the CheerpJ surface path. Already done in `nativeport/src/main/java/jaggl/OpenGL.java` (dual-mode).
2. **Trigger build-634's RESIZABLE screen mode** so the engine reads the canvas size from `Container.getSize()` per frame and the GL viewport stays consistent with the WebGL framebuffer. Already done — see `docs/research/06`.
3. **Pre-build `liblwjgl.wasm`** instead of shipping the x86 ELF. Cuts cold start by ~1.5 seconds and removes the recompiler from the steady-state. Tracked as **D5** in `DESIGN.md`.
4. **Replace OpenAL with `javax.sound.sampled`** so we drop `libopenal.so` from the deploy entirely. Tracked as **D6**.
5. **Audit immediate-mode usages in build-634**, replace hot paths with VBOs. Mostly already in place — `ha_Sub2` uses ARB_vertex_buffer_object for terrain. The remaining `glBegin`/`glVertex` is HUD/text, low pixel count, low cost.
6. **Custom WASM JNI module for the hot math kernels** (`jagex3.graphics2.hw.NativeInterface` if profiling shows it). See `docs/research/12-cheerpj-jni-rust-cookbook.md`. Avoid in Phase 1 — the Java port may already be fast enough.
7. **gl4es env vars** to flip on its own optimizations (set on the Java side via `cj3GetSymbolPtr` + `setenv` if needed):
   - `LIBGL_VBO=1` — coalesce immediate-mode into VBOs
   - `LIBGL_BATCH=1` — batch small draws
   - `LIBGL_FB=2` — keep default FBO as a texture (saves a blit)
   - `LIBGL_NPOT=1` — non-power-of-two textures (we definitely need this)

## What NOT to optimize

- **Don't try to feed CheerpJ's WASM module bytes through Asyncify.** CheerpJ doesn't use Asyncify (`asyncify` keyword absent from `cj3.wasm` and runtime files). Worker-pool scheduling is the long-task escape hatch.
- **Don't pin a specific WebAssembly memory layout.** Each `*.wasm` (cj3.wasm, gl4es.wasm, liblwjgl.so→wasm, our own JNI lib) gets its own `WebAssembly.Memory`. There's no "shared heap" we can target.
- **Don't try to import `cj3.wasm`'s memory** into a custom JNI lib. The cross-module memory transfer goes through `cj3*` helpers; bypass attempts produce undefined behaviour.

## Profiling under CheerpJ

Browser DevTools shows:
- WASM modules in **Sources** as `wasm://wasm/<hash>` — search for `Java_*` to see your code.
- **Performance** panel resolves WASM frames to function names via the `name` custom section in your wasm. Build with `-C debuginfo=2` (Rust) or strip later only for ship.
- **Memory** panel shows each `WebAssembly.Memory` instance separately, useful to see who's leaking.

`Display.setSwapInterval(1)` aligns the render loop with `rAF`; once that's true, the Performance panel's `Frames` track shows our frame budget (~16 ms). Anything above 16 ms = a stall, anything above 33 ms = a dropped frame.

## Open questions

- Quantitative: what % of frame time on Browsercraft Minecraft is in cj3.wasm interpreter vs gl4es vs WebGL? Need a profile run with the `Performance` panel + flame graph filtering.
- Whether CheerpJ's tier-up compiler (announced for 4.x) is in 4.3 or planned for 4.4. Affects how much of (a) we can recover.
- Whether `LIBGL_VBO=1` is honoured by the gl4es.wasm Browsercraft ships, or whether it was compiled-in. `wasm-objdump -j Data` should show env-var lookups.
