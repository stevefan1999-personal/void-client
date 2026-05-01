# DESIGN.md

The port plan. System-as-it-is is in `ARCHITECTURE.md`; read that first. This file is the working contract for the conversion of `libs/clientlibs.jar` + the four `lib*.so` files into a pure-Java implementation, sequenced in phases. Refresh it as decisions land.

## Goals

1. Eliminate every `native` symbol the obfuscated client links against, replacing the JNI implementations with pure Java backed by **LWJGL 3** (OpenGL) and **JOrbis** (Vorbis/Ogg). Theora and the software renderer have explicit phase-deferred plans.
2. Preserve the **public API surface** of every class in `clientlibs.jar` exactly — package, class name, modifiers, method signatures, public field names and types. The obfuscated client links by symbol at runtime, not at compile time, so signature drift fails late.
3. Avoid touching obfuscated source in `client/src/` everywhere except where a `final native …;` declaration must be replaced with a body. Any such edit is surgical: signature unchanged, only the modifier and method body added.
4. Drop the 32-bit JRE constraint and the bundled `jdk1.8.0_171` once no JNI dependency remains. Bump the toolchain to a modern LTS (21+).
5. Keep the build trivial: `./gradlew shadowJar` continues to produce a single fat jar that runs against an emulated 634 server (`world.gregs.void`).

## Non-goals

- We are **not** rewriting the obfuscated game logic, network protocol, cache format, RSA exchange, or any of the rendering algorithms above the toolkit boundary.
- We are **not** preserving Direct3D 9 — `jagdx.*` becomes a no-op stub that fails the renderer-picker so GL is selected. Windows users get GL via LWJGL too.
- We are **not** preserving the JODE-generated synthetic accessors or the obfuscator's class numbering. Replacement classes match `clientlibs.jar` shapes only.

## Phases

The phases are ordered by dependency and impact. Phase 1 is the critical path; Phases 2–4 are independent of each other and can interleave.

### Phase 1 — OpenGL + Audio (PRIORITY)

This phase is the user's stated focus and removes three of the four loaded `.so` files (`libjaggl.so`, `libjaclib.so`, `libhw3d.so`).

| Step | What | Why now | Output |
|---|---|---|---|
| 1.1 | LWJGL **2.9.3** GL2 context via **`org.lwjgl.opengl.AWTGLCanvas`** | Targeting CheerpJ for the browser build (which only emulates LWJGL 2's JNI surface). On desktop, AWTGLCanvas keeps the obfuscated client's `Canvas` contract intact: substitute it for the engine's `Canvas_Sub1` and the JFrame's BorderLayout drives canvas size for free. See `docs/research/07-lwjgl2-awtglcanvas-integration.md`. | Substitution lives inside `OpenGL.init(canvas, ...)`: create AWTGLCanvas with the requested PixelFormat, swap into `canvas.getParent()`, copy listeners over, reflect `Class305.aCanvas3869 = awtGlCanvas`. Force one EDT paint to initialize the GL context, then delegate `b()`/`a()`/`swapBuffers` to the canvas. |
| 1.1a | Trigger build-634's native **RESIZABLE screen mode** at boot | The engine has built-in support for window-driven UI relayout (mode 2 / `wm2`). Switching to it eliminates the 765×503 hardcoded layout and replaces all viewport-stretch / `Class92.anInt1524` reflection hacks. See `docs/research/06-build634-resizable-ui-mode.md`. | Reflection: `Class85.method830(2, -1, (byte) 102, false, -1)` after `OpenGL.init` substitutes the canvas. |
| 1.2 | Implement `jaggl.OpenGL` (180 statics) + `jaggl.MapBuffer` over LWJGL 2 | Largest native surface; symbol names align 1:1 with `org.lwjgl.opengl.GL{11,12,13}` + `ARB*`/`EXT*` modules. LWJGL 2 has no `T[]` overloads — every array entry stages through `BufferUtils.createXxxBuffer`. Long-pointer methods decode `NativeHeap`'s synthetic IDs via `NativeHeap.lookupBuffer`. See `docs/research/05-lwjgl2-vs-lwjgl3.md`. | `jaggl/OpenGL.java`, `jaggl/MapBuffer.java`. Shared `slice(...)` helpers + lambda-driven `genIds`/`getInts` dispatchers dedupe gen/delete/get pairs. |
| 1.3 | Implement `jaclib.memory.*` over `MemoryUtil`/`ByteBuffer` | Hot allocator path used by the GL renderer (vertex/index buffers) and by `libhw3d.so` (which links `libjaclib.so` at the native level) | `jaclib/memory/Stream.java`, `jaclib/memory/heap/NativeHeap.java`, `jaclib/memory/heap/NativeHeapBuffer.java`, `jaclib/memory/NativeBuffer.java`. `getAddress()` returns `MemoryUtil.memAddress(ByteBuffer)` — a *real* native pointer, because `jaggl.OpenGL.glBufferSubDataARBa` consumes it as one. |
| 1.4 | Implement `jaclib.peer.*` lifecycle | Peer model is shared by jagtheora later; doing it now means Phase 3 inherits a working `SimplePeer` | `Cleaner`-based deallocation; explicit `close()` exposed; finalize() falls back. |
| 1.5 | Port `jagex3.graphics2.hw.NativeInterface` | The hw3d transform feeds the GL renderer; cannot be deferred unless we accept a perf regression | Pure-Java vector math over `float[]`/`short[]`/`int[]`. Profile each kernel before declaring complete. JDK Vector API (incubator) is fair game once the toolchain is bumped. |
| 1.6 | Implement `jagex3.jagmisc.jagmisc` | Trivial; eliminates the dangling `"jagmisc"` registry entry | `OperatingSystemMXBean` for memory; `System.nanoTime()`; `InetAddress.isReachable()` for ping; `init`/`Quit0` no-op. |
| 1.7 | **Audio**: implement `jagtheora.ogg.*` + `jagtheora.vorbis.*` over JOrbis | Cutscenes are deferred (Phase 3) but the audio mixer feeds OggVorbis through these classes for music and SFX too. Replacing the codec backend is what unblocks audio on Linux. | `com.jcraft:jorbis` mapped class-by-class. Preserve `VorbisInfo`'s public int/byte fields. |
| 1.8 | Audio output sink | The original `libjagtheora.so` likely opened a native PCM device; replacement uses `javax.sound.sampled.SourceDataLine` from `Class348_Sub16_Sub2`'s mixer. Wire only if the mixer doesn't already do it. | small adapter in `nativeport`. |
| 1.9 | Stub `jagdx.*` | Drops the unused D3D9 path so the renderer-picker falls through to GL on every platform | `jagdx/IDirect3D.create()` throws `UnsupportedOperationException`. Reflection in `Class96.method870` must catch this — verify by tracing. |
| 1.10 | Drop `clientlibs.jar` from the classpath; remove `lib*.so` from the runtime path | Final swap; before this point the build keeps the jar to surface compile-time symbol mismatches against the obfuscated client | edit `client/build.gradle.kts`. Keep the jar in `libs/` for reference. |
| 1.11 | Bump toolchain to JDK 21+, remove `-d32`, drop `bundleApp`'s 32-bit JRE | The whole reason the 32-bit constraint existed was Jagex's x86 native libs | edit `client/build.gradle.kts`, `README.md`, `Loader.aProperties1` `java_arguments`. |

**Verification per step**: `javap -p` diff every replacement class against `libs/clientlibs.jar`. Run `./gradlew shadowJar && java -jar …` against a local 634 server. Capture before/after frame timings on the `NativeInterface` port.

### Phase 2 — Software renderer (`libsw3d.so`)

`libsw3d.so` is the 1.4 MB software rasterizer. Its native methods are declared **inside the obfuscated client** (`oa.java` and many single-letter classes), so any port forces a surgical edit pattern in obfuscated files: `final native T m(…);` → `final T m(…) { … }`.

Two viable strategies, decision pending user:

**Option A — Drop `sw3d` entirely.** LWJGL 3 already requires a GL2-capable GPU, which is the same floor `libsw3d.so` was a fallback for on weak GPUs. Modify `Class9` (capability probe) to never select the software path, or stub the load so it fails cleanly and the renderer-picker chooses GL. **Effort: tiny.** **Risk: users without GL2 lose the client.**

**Option B — Port `libsw3d.so` to Java with the Vector API.** Use Ghidra MCP to enumerate the JNI exports of `libsw3d.so`, decompile the rasterizer kernels, port them into the same obfuscated classes (signature-preserving body replacements). The Vector API (`jdk.incubator.vector`) gives us SIMD comparable to the original SSE path. **Effort: weeks.** **Risk: invasive changes to obfuscated source; Vector API still incubator.**

Both are feasible; recommend Option A unless the user wants a software fallback for testing on GPU-less CI runners.

Ghidra workflow for Option B:

1. Connect to the headless Ghidra MCP server (`http://127.0.0.1:8089`); load `libsw3d.so` via `mcp__ghidra-mcp__import_file` (or `--file` at server launch).
2. Run `analyze_function_complete` on every `Java_*` exported symbol to extract prototype + locals + plate comments in one batch.
3. Walk the call graph (`analyze_call_graph`) from each JNI entry to discover the inner rasterizer kernels.
4. Persist findings to `docs/research/04-libsw3d-rasterizer.md` (see template at `docs/research/00-INDEX.md`).
5. Port kernel-by-kernel into the existing obfuscated method bodies.

### Phase 3 — Theora video (`jagtheora.theora.*`)

No `libjagtheora.so` ships in this Linux build, so cutscenes are already broken on disk-reality today. The port has three landing zones:

**Option A — Stub.** `jagtheora.theora.DecoderContext.decodeFrame(...)` throws or returns failure; `Class348_Sub23` (cutscene player) skips the cutscene. Quickest to ship.

**Option B — JHeora (`umjammer/jheora`).** User-suggested. Pure-Java port of libtheora maintained at <https://github.com/umjammer/jheora>. Vendor or depend (no Maven Central artifact at last check; likely needs jitpack or local fork). Validate against a known-good Theora stream from the cache before declaring complete.

**Option C — Port libtheora ourselves.** Last resort. Document in `docs/research/05-theora-port.md` and only attempt if jheora's coverage is insufficient.

Recommended: **A first, B second**. Ship the stub in Phase 1's audio work so the absence of `libjagtheora.so` doesn't crash boot, then upgrade to jheora in Phase 3 once Phase 1 is stable.

### Phase 4 — Modernization & polish

Independent of the above. Order by appetite:

- Replace `jaclib.memory.*` `ByteBuffer` arenas with **`java.lang.foreign.MemorySegment`** (JDK 22+, `Arena.ofConfined()` for per-frame buffers, `Arena.ofShared()` for long-lived).
- Replace `Cleaner` finalization with explicit `try-with-resources` on the GL renderer's per-frame buffer batch.
- Move `NativeInterface` kernels onto the Vector API (`Float128Vector`, `IntVector.SPECIES_PREFERRED`) once the rest of the port is stable — gated on perf measurements proving regression vs. the old `libhw3d.so`.
- Strip dead `com.ms.*` (Microsoft J++ COM) and `netscape.*` (LiveConnect) code paths that the standalone client never reaches.

## Module layout

The port lives in a new Gradle subproject so the obfuscated `client/src/` stays clean:

```
nativeport/
  build.gradle.kts                         ← LWJGL 3, JOrbis, jheora deps
  src/main/java/
    jaggl/OpenGL.java
    jaggl/MapBuffer.java
    jaclib/memory/Stream.java
    jaclib/memory/heap/NativeHeap.java
    jaclib/memory/heap/NativeHeapBuffer.java
    jaclib/memory/NativeBuffer.java
    jaclib/peer/Peer.java
    jaclib/peer/PeerReference.java
    jaclib/peer/IUnknown.java
    jaclib/peer/IUnknownReference.java
    jagex3/graphics2/hw/NativeInterface.java
    jagex3/jagmisc/jagmisc.java
    jagdx/IDirect3D.java                  ← stub, throws UnsupportedOperationException
    jagdx/IDirect3DDevice.java            ← stub
    jagtheora/ogg/OggSyncState.java        ← JOrbis wrapper
    jagtheora/ogg/OggStreamState.java
    jagtheora/ogg/OggPage.java
    jagtheora/ogg/OggPacket.java
    jagtheora/vorbis/DSPState.java
    jagtheora/vorbis/VorbisBlock.java
    jagtheora/vorbis/VorbisInfo.java
    jagtheora/vorbis/VorbisComment.java
    jagtheora/theora/DecoderContext.java   ← Phase 3 stub → jheora later
    jagtheora/theora/TheoraInfo.java       ← preserve 14 public fields exactly
    jagtheora/theora/Frame.java
    jagtheora/theora/SetupInfo.java
    jagtheora/theora/GranulePos.java
    jagtheora/theora/TheoraComment.java
    jagtheora/misc/SimplePeer.java
```

`settings.gradle.kts` adds `include("nativeport")`. `client/build.gradle.kts` swaps `implementation(files("../libs/clientlibs.jar"))` → `implementation(project(":nativeport"))` at the very end of Phase 1.

## Dependencies

| Dep | Source | Used for |
|---|---|---|
| `org.lwjgl.lwjgl:lwjgl` `2.9.3` (+ `lwjgl_util`, `lwjgl-platform:natives-{linux,windows,osx}`) | Maven Central | OpenGL bindings, AWTGLCanvas, native libs (CheerpJ-compatible) |
| `com.jcraft:jorbis` | Maven Central | `jagtheora.ogg.*` + `jagtheora.vorbis.*` |
| `umjammer/jheora` | GitHub (jitpack or vendor) | Phase 3 Theora port |

## Testing

Following the global test pyramid (unit → integration → e2e | security → fuzzing):

- **Unit** — for each replacement class, `javap -p` parity test ensures no public symbol drift. Pure-Java math kernels (`NativeInterface`, `Stream`) get table-driven tests against captured native outputs.
- **Integration** — boot the client end-to-end against a local 634 emulator (`world.gregs.void`); assert login completes, world renders one frame, audio mixer pulls one buffer.
- **End-to-end** — manual smoke (camera move, zoom, character render) per Phase 1 checkpoint. Capture one full minute of gameplay frames and diff against a reference recording.
- **Security** — the only attack surface introduced is the LWJGL native blob; pin LWJGL versions, verify checksums, run dependency scanning in CI.
- **Fuzzing** — JOrbis' Vorbis decoder gets a corpus of malformed Ogg packets fed via `OggSyncState.write` to confirm no crash on garbage cache reads.

## Reverse-engineering tooling

Ghidra MCP is available headless on `http://127.0.0.1:8089`. The bridge (`bridge_mcp_ghidra.py` at `~/git/github.com/bethington/ghidra-mcp/`) registers ~161 tools with default groups; `--no-lazy` lifts that to the full 225. Workflow recipe is at `~/.claude/skills/ghidra-mcp/SKILL.md`.

Per-binary deep-dives go into `docs/research/NN-…md` (numbered). Phase 1 mostly does not need Ghidra — `libjaggl.so` exports follow the standard JNI naming convention and call into well-known `libGL.so.1` symbols. Phase 2 (`libsw3d.so`) is where Ghidra earns its keep.

## Open decisions to track

| # | Decision | Default | Owner |
|---|---|---|---|
| D1 | Drop `sw3d` (Option A) or port to Java (Option B)? | A — drop it | user |
| D2 | jheora vs stub vs port libtheora for Theora | Stub now, jheora in Phase 3 | user |
| D3 | When to bump JDK from 8 → 21+? | End of Phase 1 (after JNI deps gone) | port author |
| D4 | Use Vector API for `NativeInterface` kernels? | Plain Java first, Vector API in Phase 4 if perf-regressed | port author after benchmarks |
| D5 | Ship `liblwjgl.so` raw (mode A — auto ELF→WASM) or pre-build `liblwjgl.wasm` (mode B)? | A — verbatim from Browsercraft. cube-sphere-demo confirms it boots in CheerpJ. | port author |
| D6 | Replace OpenAL with `javax.sound.sampled` for CheerpJ portability? | Yes once Phase 1.7/1.8 audio lands. Removes one binary, simplifies init. | port author |
| D7 | Ship `gl4es.wasm` verbatim from Browsercraft, or compile our own? | Verbatim. Confirm LGPL redistribution rights. | user |
| D8 | Surface API: `AWTGLCanvas` (desktop) vs `Display.setParent(canvas)` (CheerpJ) — keep dual-mode forever or unify? | Dual-mode now (cube-sphere-demo runs both). Revisit if maintenance cost grows. AWTGLCanvas is fragile under JDK 25; Display.setParent is fragile under JDK 17+ desktop — neither is universally better. | port author |

Update this table as decisions land. Decisions promoted to "accepted" go to `docs/adr/` with rationale.
