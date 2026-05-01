# 09 — CheerpJ native-extension strategy for void-client

## Goal
Identify exactly what we have to do to native code (and only native code) so the pure-Java void-client port loads in CheerpJ's WASM JVM without surprises.

## CheerpJ native loading — the three modes

| Mode | How | When to use |
|---|---|---|
| **A. Auto ELF-to-WASM** | Drop `*.so` in `java.library.path`. CheerpJ's loader statically recompiles x86_64 ELF → WASM at first dlopen. | Stock JNI libraries you can't or won't rewrite (e.g. `liblwjgl.so` from LWJGL 2.9.3). Slowest cold start, fastest dev workflow. |
| **B. Pre-built WASM module** | `cheerpjInit({ libraries: { 'libfoo.so.1': '/path/foo.wasm' } })`. Module exports `{ wasmModule: ArrayBuffer }`. | Native code you build yourself (C/C++ → emcc, Rust → wasm-pack). Browsercraft uses this for `libGL.so.1` → `gl4es.wasm`. |
| **C. Pure Java replacement** | No `*.so` shipped. The Java side does the work directly. | Always preferable when feasible — zero deploy artefacts, no toolchain. |

void-client's port plan favours **C ▷ A ▷ B** in that order.

## Mapping every native dep to a mode

| Native lib in stock client | Source | CheerpJ mode | Status |
|---|---|---|---|
| `liblwjgl.so` (Linux x64) / `lwjgl64.dll` | LWJGL 2.9.3 stock | **A** — drop in `java.library.path` | Already shipped in `nativeport`'s jar resources. CheerpJ recompiles automatically. |
| `libGL.so.1` | OS-level GL stack | **B** — `gl4es.wasm` | Use Browsercraft's gl4es.wasm verbatim — it's the LGPL gl4es project compiled to WASM for WebGL 2. Same artefact will serve void-client. |
| `libopenal.so` | LWJGL 2.9.3 stock | **A** **OR C** | Phase 1 plan: replace with `javax.sound.sampled` (pure Java) and drop OpenAL. If we keep OpenAL, mode A works since LWJGL bundles `libopenal{,64}.so`. |
| `libjawt.so` | JDK runtime | n/a | CheerpJ's `enableX11: true` provides JAWT internally — no shipping required. |
| `libjaggl.so` | Jagex original | **C** | Replaced by pure-Java `nativeport/jaggl/OpenGL.java`. Done. |
| `libjaclib.so` | Jagex original | **C** | Replaced by pure-Java `nativeport/jaclib/...`. Done. |
| `libhw3d.so` | Jagex original | **C** | Replaced by pure-Java `jagex3.graphics2.hw.NativeInterface`. Done. |
| `libjagdx.so` | Jagex original | **C** | Stubbed to throw — renderer-picker falls through to GL. Done. |
| `libjagmisc.so` | Jagex original | **C** | Replaced by JDK calls (`OperatingSystemMXBean`, `nanoTime`, `InetAddress.isReachable`). Done. |
| `libsw3d.so` | Jagex original | **C** (via drop) | Decision D1 — drop. Renderer-picker selects GL. |
| `libjagtheora.so` | Jagex original | **C** | jheora candidate (Phase 3). Stub for now. |

Net result for Phase 1 → CheerpJ-deployable artefacts:
```
static/lwjgl/
  ├── lwjgl-2.9.3.jar        (classpath, stock)
  ├── lwjgl_util-2.9.3.jar   (classpath, stock — only if used; client doesn't directly)
  └── libraries/
      ├── liblwjgl.so        (mode A — auto-recompile)
      ├── libopenal.so       (mode A, optional — drop if we adopt javax.sound.sampled)
      └── gl4es.wasm         (mode B — libGL.so.1 substitute, taken from Browsercraft)
static/void-client/
  └── void-client-{ver}.jar  (our shadowJar output)
```

cheerpjInit becomes:
```js
await cheerpjInit({
  version: 8,
  javaProperties: ['java.library.path=/app/lwjgl/libraries/'],
  libraries: { 'libGL.so.1': '/app/lwjgl/libraries/gl4es.wasm' },
  enableX11: true,
});
await cheerpjCreateDisplay(-1, -1, document.getElementById('display'));
await cheerpjRunMain('Loader', '/app/lwjgl/lwjgl-2.9.3.jar:/app/void-client/void-client.jar');
```

(Loader's `main` already takes `-ip / -port` flags — wire those through `cheerpjRunMain`'s second arg if the demo needs different connection params.)

## Threading caveats under CheerpJ

CheerpJ runs the JVM cooperatively on the main JS thread by default. Anything that blocks on the EDT or a long compute loop will starve the browser. Mitigations:
- **`cheerpjInit({ thread: 'worker' })`** moves the JVM into a Web Worker. Required for our render loop (the obfuscated client's `Applet_Sub1.run` is a tight loop).
- AWTGLCanvas's `makeCurrent`/`swapBuffers` go through CheerpJ's GL context bridge to the main-thread canvas via `OffscreenCanvas` + `WebGL` proxy. Needs WebGL 2.
- The "release context after each swap" / "first paint creates peer_info" landmines from desktop testing also apply. The demo project (this branch) verifies them on real CheerpJ.

## Verification ladder

1. **Desktop JVM**, JDK 21+: cube + sphere demo runs against jaggl/jaclib. ✓ proves our pure-Java side has no JNI dependency that CheerpJ would have to handle.
2. **Desktop JVM**, simulated CheerpJ classpath: same demo built with `--release 8` to catch any JDK 8 incompatibility (CheerpJ default is JVM 8).
3. **CheerpJ local SvelteKit**: drop the demo jar into a copy of browsercraft's `static/` layout, point cheerpjRunMain at our demo's main class, hit `npm run dev`. Confirm cube + sphere render.
4. **CheerpJ + void-client real build**: same as 3 but with the full client jar and a void-server WebSocket bridge.

The cube+sphere demo is checkpoint 1+2. Steps 3 and 4 are deferred to Phase 4.

## Avoidable landmines (lessons from desktop testing)

- **Don't `setIgnoreRepaint(true)` on AWTGLCanvas.** Blocks the first paint that creates `peer_info`. Same trap exists under CheerpJ.
- **Don't release the GL context per-swap.** The obfuscated client makes scene-prep GL calls outside the b()/swap window.
- **Force `addNotify` on EDT before `makeCurrent`.** Already implemented in `OpenGL.init` (`ensureDisplayable`). Critical under CheerpJ where the JVM may be on a worker but AWT peers live on the main thread.
- **Drive the first `paint()` synchronously** so the JAWT bridge installs `peer_info` (`forceContextInit` does this).
- **Trigger build-634 RESIZABLE mode** so UI tracks the JFrame/canvas size — works the same under CheerpJ since `Container.getSize()` reflects whatever DOM size the AWT peer reports.

## Open decisions

- **D5: ship `liblwjgl.so` raw (mode A) or pre-build `liblwjgl.wasm` (mode B)?** Default A. Revisit if CheerpJ cold start is unacceptable.
- **D6: replace OpenAL with `javax.sound.sampled` for CheerpJ portability?** Default yes — eliminates one binary, simplifies init.
- **D7: ship gl4es.wasm verbatim from Browsercraft, or compile our own?** Default verbatim. License is LGPL — confirm we can redistribute.
