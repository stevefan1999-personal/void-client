# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Deobfuscated RuneScape build 634 (2010-12-14) client, packaged as a Gradle/Kotlin DSL project. Originally shipped as obfuscated bytecode plus a JNI binding jar (`libs/clientlibs.jar`) backed by Jagex-built native shared objects. Goal of this branch (`feat/native-to-java-port`) is to **eliminate every JNI dependency** by re-implementing the binding jar in pure Java, swapping the OpenGL backend to LWJGL 3 and the Theora/Vorbis/Ogg backend to a pure-Java codec, while leaving the obfuscated client (`client/src/`) untouched everywhere except where `native` keywords must be replaced with pure-Java implementations.

**Authoritative companion docs** (read these before working on the port):
- `ARCHITECTURE.md` — how the system works today: subsystem map, boot sequence, native calling patterns, renderer-selection logic, audio path, landmines.
- `DESIGN.md` — the phased port plan. **Phase 1 (priority): OpenGL + audio.** Phase 2 (sw3d via Ghidra). Phase 3 (Theora — try `umjammer/jheora`, else stub). Phase 4 (modernization). Open decisions tracked in the table at the bottom of `DESIGN.md`.
- `docs/research/00-INDEX.md` — index of per-binary reverse-engineering writeups. Each `lib*.so` deep-dive lands here as `NN-…md`, driven by Ghidra MCP.

## Build & run

```bash
./gradlew shadowJar           # produces client/build/libs/void-client.jar (minimize() applied)
./gradlew :client:run         # gradle application plugin, mainClass = Loader
./gradlew bundleApp           # zips client.jar with a 32-bit JRE from ~/.jdks/jdk1.8.0_171/
java -jar client/build/libs/void-client.jar -d32        # current path requires 32-bit JRE
java -jar void-client.jar -ip 127.0.0.1 -p 43594 [-d|-t]  # CLI args parsed in Loader.java
```

Source layout is non-default: `java.srcDirs("src")` and `resources.srcDirs("resources")` under `client/`, **not** `src/main/java`. Toolchain is pinned to **Java 8** (`languageVersion 8`, `sourceCompatibility VERSION_1_8`). The 32-bit JRE constraint is documented for the Windows build path; the Linux native libs in this repo are 64-bit (see below). The pure-Java port should relax both constraints once `clientlibs.jar` is no longer a runtime dependency — coordinate with the LWJGL 3 swap because LWJGL 3 dropped 32-bit support entirely.

`shadowJar` runs with `minimize()`, which strips unreferenced classes — replacement code must have a reachable call path from `Loader → client → …` or it gets dead-stripped from the fat jar.

## Native libraries shipped in this repo

The Linux 64-bit native binaries live at the repo root and are **the primary reverse-engineering inputs**:

| File | Size | What it implements | Resolved JNI surface |
|---|---|---|---|
| `libjaggl.so` | 85 KB | `jaggl.OpenGL` (180 native methods) + `jaggl.MapBuffer` | 352 `Java_jaggl_*` symbols. Links to `libGL.so.1` and `libjawt.so` — thin GL bridge over an AWT canvas. |
| `libjaclib.so` | 45 KB | `jaclib.memory.heap.NativeHeap`, `jaclib.memory.Stream`, `jaclib.peer.*` (manual heap arenas, peer/IUnknown lifecycle). Probably also serves `jaclib`-named symbols only. | Pure libc/libm (no GL/JAWT). |
| `libhw3d.so` | 17 KB | `jagex3.graphics2.hw.NativeInterface` (SIMD-style vertex/normal/colour/lighting transform offload) | Links to `libjaclib.so` — uses jaclib heap arenas for input/output buffers. **jaclib must port first.** |
| `libsw3d.so` | 1.4 MB | Software 3D rasterizer. **Native methods declared inside the obfuscated client itself**, not in `clientlibs.jar` — see `oa.java` (loader call site at line 468) and many single-letter `*.java` files containing `final native …` declarations. Links to `libjawt.so` (writes pixels into an AWT image). | The biggest unknown surface. |

The library names registered by the loader (`Class239_Sub11.java:67–80`) are **eight** strings: `jaclib`, `jaggl`, `jagdx`, `jagmisc`, `sw3d`, `hw3d`, `jagtheora`, plus a `jagmisc` registry slot. Three of those have no `.so` in this Linux build:

- **`libjagdx.so`** — Direct3D 9 backend, Windows-only. Stays absent on Linux. The renderer-selection code in `Class14`/`Class142`/`Class310*`/`Class366`/`Class378` falls through to GL when D3D fails to load.
- **`libjagmisc.so`** — `jagex3.jagmisc.jagmisc` natives (`getTotalPhysicalMemory`, `nanoTime`, `ping0`, `init`, `Quit0`). May be folded into `libjaclib.so` or absent entirely on this build.
- **`libjagtheora.so`** — Theora/Vorbis/Ogg decoder. Absent here, but `jagtheora.*` is imported by `Class348_Sub23*` (cutscene player). Calls almost certainly fail-silent on this Linux build today.

## Native-to-pure-Java conversion plan

Everything to be re-implemented preserves its public Java API surface bit-exactly — package name, class name, modifiers, method signatures, public field names and types — because the obfuscated client links by symbol at load time and signature drift fails at runtime, not at compile time. Verify every replacement with `javap -p` against the corresponding class extracted from `libs/clientlibs.jar`.

| Layer | Replacement strategy |
|---|---|
| `jaggl.OpenGL` (180 statics) + `jaggl.MapBuffer` | LWJGL 3 (`org.lwjgl.opengl.GL11/12/13/14/15/20/21` + `ARB*`/`EXT*` ext classes). Names align almost 1:1; route per GL version. Context creation via **`lwjgl3-awt`** (`AWTGLCanvas`) so the existing `Applet`/`JFrame` host in `Loader.java` keeps working without restructuring. |
| `jaclib.memory.*` | `ByteBuffer.allocateDirect` arenas. `getAddress()` returns a synthetic long handle if callers treat it as opaque (verify per call site). On JDK 21+, switch to `MemorySegment` once the Java 8 toolchain is dropped. |
| `jaclib.memory.Stream` | Trivial — `Float.floatToRawIntBits` already exists in JDK; delegate. |
| `jaclib.peer.*` | Mostly already non-native; the few natives become `Cleaner`/`PhantomReference` lifecycle hooks. |
| `jagex3.graphics2.hw.NativeInterface` | Pure Java math kernels operating on the same primitive arrays. CPU-bound transform code, not graphics — straightforward to port. **Profile** before/after; the native version exists because it was hot. |
| `jagex3.jagmisc.jagmisc` | `com.sun.management.OperatingSystemMXBean` for memory; `System.nanoTime()`; `InetAddress.isReachable()` for ping; the rest no-op. |
| `jagdx.*` (43 native methods on `IDirect3DDevice` plus 16 supporting classes) | Stub — `IDirect3D.create()` throws `UnsupportedOperationException` so renderer selection falls through to GL. Verify against the renderer-picker. |
| `jagtheora.ogg.*` (`OggSyncState`, `OggStreamState`, `OggPage`, `OggPacket`) | **JOrbis** (`com.jcraft:jorbis`) — its `SyncState`/`StreamState`/`Page`/`Packet` classes have near-identical semantics. Wrap, don't rewrite. |
| `jagtheora.vorbis.*` | JOrbis (same dep). `VorbisInfo` has public fields read by callers — preserve. |
| `jagtheora.theora.*` | Pure-Java Theora (e.g. **JHeora** / port from libtheora reference). `TheoraInfo` has 14 public `int`/`byte` fields read by the obfuscated client — preserve every name and type. Document the codec choice in `docs/research/`. |
| `libsw3d.so` (rasterizer; natives in obfuscated `oa.java` and others) | **Open question — see Decisions.** |

## Decisions in flight

These are the active decisions tracked in `DESIGN.md` (table at bottom). Do not commit code that depends on them until the user confirms:

1. **`libsw3d.so` — drop or port?** Default: drop (Phase 2 Option A) — LWJGL 3 already requires a GL2-capable GPU, so the software fallback is redundant. Port (Option B) requires Ghidra-driven decompilation and surgical edits to obfuscated source where `final native …;` lives. See `DESIGN.md § Phase 2`.
2. **Theora codec.** Default: stub in Phase 1 so missing `libjagtheora.so` doesn't crash; upgrade to **`umjammer/jheora`** (user-suggested) in Phase 3. If jheora's coverage is too thin, fall back to porting libtheora ourselves. See `DESIGN.md § Phase 3`.
3. **JDK toolchain bump (8 → 21+).** Default: at the end of Phase 1 once no JNI dep remains. Coordinated with dropping the `-d32` flag and the bundled `jdk1.8.0_171` from `bundleApp`.
4. **Vector API for `NativeInterface` kernels.** Default: plain Java first; revisit with benchmarks in Phase 4.

## Reverse-engineering workflow

The four `lib*.so` files at the repo root are the primary input. They are 64-bit ELF, dynamically linked, **not stripped** — Ghidra-friendly.

- **Ghidra MCP is wired up.** Headless server runs on `http://127.0.0.1:8089` (`curl /check_connection` smoke-tests it). The Claude-side bridge lives at `~/git/github.com/bethington/ghidra-mcp/` and is registered as MCP server `ghidra-mcp`. Tools are exposed as `mcp__ghidra-mcp__*` and visible at session start. Workflow recipe at `~/.claude/skills/ghidra-mcp/SKILL.md`; tool cheatsheet in `docs/research/00-INDEX.md`.
- **If `claude mcp list` shows `ghidra-mcp ✗ Failed to connect`**, the cause is almost certainly a missing/broken `.venv` at `~/git/github.com/bethington/ghidra-mcp/.venv/`. Recreate with `cd ~/git/github.com/bethington/ghidra-mcp && uv venv .venv --python 3.12 && ./.venv/bin/python -m ensurepip && ./.venv/bin/python -m pip install -r requirements.txt`. Verify with `claude mcp list | grep ghidra` → `✓ Connected`.
- Drive analysis through the MCP tools. **Do not** run ad-hoc Ghidra scripts or manual decompilers — the MCP layer enforces atomic transactions, naming conventions, and a documentation completeness score.
- For obvious entrypoints (OpenGL/JOrbis names), the method name plus argument types is enough — go straight to LWJGL 3 / JOrbis docs without burning Ghidra cycles. Phase 1 should rarely need it.
- For non-obvious semantics (e.g. `jagex3.graphics2.hw.NativeInterface.copyLighting(short[], byte[], short[], short[], short[], short[], byte[], int, int, short[], int, int, int, long)`) and for the entirety of `libsw3d.so` in Phase 2, Ghidra MCP earns its keep.
- All findings (per-method semantics, calling conventions, struct layouts, lifetime rules) must be persisted to **`docs/research/NN-….md`** (see `docs/research/00-INDEX.md` for the index and writeup template). Never leave research only in conversation context — it must survive session boundaries.
- `readelf -Ws lib*.so | grep ' Java_'` enumerates the JNI entrypoints for each lib (352 in `libjaggl.so` alone).
- `readelf -d lib*.so | grep NEEDED` shows `libjaggl.so → libGL.so.1 + libjawt.so`, `libhw3d.so → libjaclib.so` — port order is forced: `jaclib` before `hw3d`.

## Hard rules

1. **`client/src/` is the obfuscated game.** Single-letter and `Class###[_Sub#]` filenames are the deobfuscated game; only the small set of human-named files (`Loader.java`, `Applet_Sub1.java`, etc.) plus existing patches are intended for editing. New replacement code lives in **new sources**, not by rewriting obfuscated logic. Edits to obfuscated files are limited to: removing `native` keyword and supplying a body where the user explicitly approves the surgical approach (see Decision 1).
2. **Preserve every public symbol** of every class in `clientlibs.jar` — package, class name, modifiers, method signatures, public field names and types. The obfuscated client links by symbol at load time. Removing `final` or `static`, or changing parameter types, breaks linkage at runtime, not compile time.
3. **Stage the dependency swap.** Keep `libs/clientlibs.jar` on the classpath while building replacements alongside it (compile-time conflicts surface missing pieces). Final swap is `dependencies { implementation(files("../libs/clientlibs.jar")) }` → `implementation(project(":nativeport"))` (or wherever the new module lands).
4. **No `Co-Authored-By` lines on commits** (per global instructions). Use Conventional Commits (`feat:`, `fix:`, `refactor:`).
5. **Code style applies.** 2-space indent, descriptive names, functional-where-it-fits, no magic constants, comment the *why* not the *what*, deduplicate ruthlessly. The native port is a perfect target for shared dispatchers (one `glXxxv(int, int, float[], int)` helper rather than 30 copy-pasted bridges).

## Conversion playbook (suggested order)

1. Bring up an **LWJGL 3 GL context via `AWTGLCanvas`** so the `Applet`/`JFrame` host in `Loader.java` keeps working unmodified.
2. Implement **`jaggl.OpenGL`** as a thin static-method facade over LWJGL 3. Group by GL version once, then mechanically expand. The `peer` field can hold the LWJGL context handle (or be unused).
3. Stub **`jagdx.*`** so `IDirect3D.create()` throws `UnsupportedOperationException`; the renderer-picker falls through to GL.
4. Replace **`jaclib.memory.*`** with direct `ByteBuffer` arenas.
5. Drop in **JOrbis** for `jagtheora.ogg.*` and `jagtheora.vorbis.*`. Map field-by-field; preserve `TheoraInfo`'s 14 public fields.
6. Resolve Decision 2 (Theora codec) and either implement or stub `jagtheora.theora.*`.
7. Port **`jagex3.graphics2.hw.NativeInterface`** as plain Java math; micro-benchmark before declaring complete.
8. Replace **`jagex3.jagmisc.jagmisc`** with JDK calls.
9. Resolve Decision 1 (sw3d). If dropping, ensure the renderer-picker can survive `sw3d` failing to load. If porting, treat as a separate work stream after everything else is stable.
10. Remove the 32-bit JRE constraint from `client/build.gradle.kts` and the README; bump toolchain to a modern LTS (21+) and consider `MemorySegment` for the memory layer.

## Verification

- After each layer ports, build with `./gradlew shadowJar` and **run the client end-to-end** against a local server at `127.0.0.1:43594` (see `Loader.address`/`Loader.port`). Compile success ≠ correctness — the obfuscated client only fails at runtime when a JNI symbol is missing or has the wrong signature.
- `javap -p`-diff every replacement class against the corresponding entry in `libs/clientlibs.jar` in CI to catch signature drift early.
- Capture before/after frame timings when porting `NativeInterface` (it's there for performance, not API shape).

## Repo conventions

- `AGENTS.md` is a symlink to this file (`ln -sf CLAUDE.md AGENTS.md`); both must always read identically.
- Commits are atomic — one logical change each (per global workflow rules).
- Persistent research → `docs/research/`. Architecture decisions where more than one option was seriously considered → `docs/adr/`.
- `.omc/` is local OMC orchestrator state; not committed and not part of the project.
