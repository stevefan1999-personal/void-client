# 08 — Browsercraft + CheerpJ architecture trace

## Source under analysis
`browsercraft/` submodule (Leaning Technologies' Minecraft 1.2.5 demo). Live at https://browsercraft.cheerpj.com.

The submodule is a SvelteKit static site. The interesting Java/WASM wiring lives in three files:
- `src/lib/GameDisplay.svelte` — CheerpJ init + run-main entry
- `static/lwjgl/lwjgl-2.9.3.jar` — **byte-identical** to Maven Central (`md5 339e28b...`); not forked
- `static/lwjgl/libraries/{liblwjgl.so, gl4es.wasm, lwjgl.js}` — native-side wiring

## CheerpJ init contract

```js
await cheerpjInit({
  version: 8,
  javaProperties: ['java.library.path=/app/lwjgl/libraries/'],
  libraries: { 'libGL.so.1': '/app/lwjgl/libraries/gl4es.wasm' },
  enableX11: true,
  preloadResources: { /* JRE byte-range manifest */ }
});
await cheerpjCreateDisplay(-1, -1, displayDiv);
await cheerpjRunMain('net.minecraft.client.Minecraft', pathJarLibs);
```

Three handles bind the JVM to the browser:

1. **`java.library.path`** — `System.loadLibrary("lwjgl")` resolves under this path. CheerpJ scans `*.so` there.
2. **`libraries`** map — explicit override that swaps a native lib for a pre-built WASM module. Here `libGL.so.1` → `gl4es.wasm`.
3. **`enableX11: true`** — turns on CheerpJ's X11 + JAWT impl so AWT components (Frame, Canvas, AWTGLCanvas) get real peers.

`cheerpjCreateDisplay(-1, -1, div)` — attaches the JVM display root to the given `<div>`. Toolkit, GraphicsEnvironment, JFrame children all paint into that DOM node.

## How LWJGL 2.9.3 ends up working unmodified

- The Java side of `org.lwjgl.opengl.AWTGLCanvas` and friends is shipped from the **stock Maven jar** — no patches.
- `org.lwjgl.Sys.loadLibrary("lwjgl")` triggers `System.loadLibrary("lwjgl")` → CheerpJ resolves `/app/lwjgl/libraries/liblwjgl.so`.
- `liblwjgl.so` is a stock Linux x86_64 ELF (1.36 MB). CheerpJ has a static recompilation pass: x86 ELF → WASM at load time. Every JNI export becomes a WASM function the bytecode-side LWJGL classes call through CheerpJ's JNI shim.
- That liblwjgl.so calls into `libGL.so.1`. CheerpJ rewrites the dynamic linker so libGL.so.1 resolves to **gl4es.wasm** — a hand-built WebAssembly module that translates GL ES (and GL 1.x/2.x via the gl4es project) to **WebGL 2** calls on the canvas the AWT peer is bound to.
- AWTGLCanvas's `addNotify` → JAWT → CheerpJ X11 peer → `<canvas>` element. AWTGLCanvas's `peer_info` ends up as a WebGL context handle.

## The optional `lwjgl.js` shim

```js
var r = await fetch('/lwjgl/libraries/liblwjgl.so');
var buf = await r.arrayBuffer();
export default { wasmModule: buf };
```

CheerpJ supports two native-loading modes:
- **A — automatic ELF-to-WASM** via `java.library.path` (used here for liblwjgl.so).
- **B — pre-built WASM** registered through the `libraries` map by pointing at a `*.js` ES-module that exports `{ wasmModule: ArrayBuffer }` (used here for libGL.so.1 → gl4es.wasm; the `.js` file is the wrapper that CheerpJ imports).

Mode B is faster (skip the dynamic recompiler) and lets you write the native side in C/C++/Rust → emcc/wasm-pack → ship as `.wasm`.

## Static asset layout (mirrored on disk = mounted in-VM)

The map between filesystem paths and the in-VM `/app` mount comes from the SvelteKit static adapter — `static/foo` → fetchable at `/foo` → CheerpJ's overlay maps `/app` to that fetch root.

```
browsercraft/static/lwjgl/                  →  /app/lwjgl/
  ├── lwjgl-2.9.3.jar                       →  /app/lwjgl/lwjgl-2.9.3.jar       (classpath)
  ├── lwjgl_util-2.9.3.jar                  →  /app/lwjgl/lwjgl_util-2.9.3.jar  (classpath)
  └── libraries/
      ├── liblwjgl.so                       →  java.library.path entry
      ├── gl4es.wasm                        →  libGL.so.1 replacement (mode B)
      └── lwjgl.js                          →  (unused in current build)
```

The classpath passed to `cheerpjRunMain` is colon-joined, Linux-style:
```
/app/lwjgl/lwjgl-2.9.3.jar:/app/lwjgl/lwjgl_util-2.9.3.jar:/files/client_1.2.5.jar
```
`/files/` is CheerpJ's writable per-tab persistent overlay — the Minecraft jar is downloaded into it via `cheerpOSOpen`/`Write`/`Close`.

## What this means for void-client

We are **already aligned** with this architecture for the GL surface:
- Our `jaggl.OpenGL` is **pure Java over LWJGL 2.9.3** — no obfuscated JNI symbol on our side. AWTGLCanvas works under CheerpJ identically to under desktop JVM.
- We extract `liblwjgl64.so` / `liblwjgl.so` to a temp dir at startup. Under CheerpJ that temp-dir extraction is a no-op cost — but `java.library.path` is what matters; CheerpJ doesn't care about the extra extraction copy.
- The natives we ship in our `nativeport` jar (`liblwjgl{,64}.so`, OpenAL) are stock LWJGL 2 binaries, so they are eligible for CheerpJ's automatic ELF-to-WASM recompilation pass.
- `jaclib.memory` uses `ByteBuffer.allocateDirect` only — no JNI, fully CheerpJ-friendly.

What still has to be addressed before our final game runs in the browser:
1. **Audio.** The Minecraft demo dodges audio entirely. We use OpenAL via LWJGL — `libopenal{,64}.so` would need ELF-to-WASM treatment, OR we write a thin `javax.sound.sampled` adapter and skip OpenAL.
2. **Theora / video cutscenes.** Need to be pure Java by the time we ship CheerpJ — see Phase 3 (jheora). No shipping-binary dependency.
3. **`jagex3.graphics2.hw.NativeInterface`.** Already pure Java in our port. Stays that way.
4. **`libsw3d.so`.** Decision 1 — drop it. The renderer-picker falls through to GL. CheerpJ's gl4es path covers GL 1.x/2.x.
5. **Networking.** RuneScape uses raw TCP sockets. CheerpJ needs a WebSocket bridge or a `cheerpjAddStringFile` / network shim to tunnel. Out of Phase 1 scope.

## Open questions / followups

- Does CheerpJ's ELF-to-WASM pass cope with LWJGL 2's threading? AWTGLCanvas's `makeCurrent` + JAWT lock dance might hit edge cases under CheerpJ's cooperative scheduler. **Validate via the cube+sphere demo (this branch).**
- Pre-build a **`libjaggl.so` replacement** as `gl4es.wasm` is replaced — i.e. could we write our own thin WASM module that exposes a smaller GL surface and skip liblwjgl.so entirely? Plausible Phase 4 optimisation.
- Performance: the dynamic ELF-to-WASM recompiler has a one-time JIT cost. Pre-building `liblwjgl.wasm` (mode B) would shave startup. Track in DESIGN.md as decision D5.
