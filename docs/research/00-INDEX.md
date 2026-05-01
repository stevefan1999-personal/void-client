# Native Implementation Research — Index

Per-binary reverse-engineering writeups. Each file documents one native lib in enough detail that a porter can reimplement it without re-running Ghidra. Workflow is driven by the **Ghidra MCP** bridge — never run ad-hoc Ghidra scripts or manual decompilers.

## Index

| # | File | Native lib | Java surface | Status |
|---|---|---|---|---|
| 01 | `01-jaggl-OpenGL.md` | `libjaggl.so` (85 KB, 168 `Java_jaggl_*` exports, 450 functions) | `jaggl.OpenGL` (180 native methods), `jaggl.MapBuffer` | **DRAFT — port-ready** (Phase 1) |
| 02 | `02-jaclib-memory.md` | `libjaclib.so` (45 KB, 16 `Java_*` exports) | `jaclib.memory.heap.NativeHeap`, `jaclib.memory.NativeBuffer`, `jaclib.memory.Stream`, `jaclib.peer.*` | **DRAFT — port-ready** (Phase 1) |
| 03 | `03-hw3d-NativeInterface.md` | `libhw3d.so` (17 KB, 11 exports, links `libjaclib.so`) | `jagex3.graphics2.hw.NativeInterface` (vertex/normal/colour/lighting transform) | **DRAFT — port-ready** (Phase 1) |
| 04 | `04-libsw3d-rasterizer.md` | `libsw3d.so` (1.4 MB, 187 exports across 15 obfuscated classes) | natives declared inside obfuscated `client/src/` (`oa.java`, `i.java`, `ja.java`, etc.) | **SCOPING SURVEY** — Phase 2, pending Decision 1 |
| 05 | `05-jagtheora-codec.md` | `libjagtheora.so` (**absent** on Linux) | `jagtheora.theora.*`, `jagtheora.vorbis.*`, `jagtheora.ogg.*` | TODO — Phase 3 (jheora candidate) |
| 06 | `06-build634-resizable-ui-mode.md` | n/a (engine-internal) | `Class85.method830`, `Class215.method1580`, `Class286_Sub5.method2158` — native screen-mode dispatcher | **DOCUMENTED** — informs LWJGL 2 integration |
| 07 | `07-lwjgl2-awtglcanvas-integration.md` | `libjawt.so` (JDK-bundled) | `org.lwjgl.opengl.AWTGLCanvas` — LWJGL 2 AWT-embedded surface | **DOCUMENTED** — replaces standalone-Display approach |
| 08 | `08-browsercraft-cheerpj-architecture.md` | `liblwjgl.so` + `gl4es.wasm` | CheerpJ JS init → JAWT-backed `<canvas>` peer; LWJGL 2.9.3 jar shipped unchanged | **DOCUMENTED** — Browsercraft submodule trace |
| 09 | `09-cheerpj-native-extension-strategy.md` | n/a (deploy strategy) | three native-loading modes (ELF→WASM, pre-built `.wasm`, pure-Java) and per-lib mapping for void-client | **DOCUMENTED** — drives Phase 4 CheerpJ deploy |
| 10 | `10-cheerpj-runtime-deep-dive.md` | `loader.js` + `cj3.js` + `cj3.wasm` + `cheerpOS.js` | CheerpJ 4.3 boot, memory model, threading, FS overlays, JNI dispatch trace | **DOCUMENTED** — RE'd from public CDN artefacts |
| 11 | `11-cheerpj-jni-abi-spec.md` | n/a (ABI spec) | exports / imports / mangling / signatures every JNI WASM module must satisfy | **DOCUMENTED** — informs cheerpj-jni-rs-demo |
| 12 | `12-cheerpj-jni-rust-cookbook.md` | Cargo + `wasm32-unknown-unknown` | step-by-step recipe for authoring CheerpJ JNI modules in Rust, no JS-glue | **DOCUMENTED** — foundation for `:cheerpj-jni-rs-demo` |
| 13 | `13-cheerpj-perf-gotchas.md` | full LWJGL 2 + gl4es + WebGL stack | bottleneck inventory, optimisation order, what NOT to optimise | **DOCUMENTED** — pre-RuneScape-port checklist |

## Writeup template

Each file follows this structure so port authors can find the answer to "how does X work?" without re-reading the binary:

```markdown
# NN-<lib>.md

## Binary
- Path, size, BuildID (from `readelf -d`).
- `NEEDED` shared libraries.
- JNI export count (`readelf -Ws lib*.so | grep -c Java_`).

## Java surface
- Each `native` method on the Java side, with its full signature.
- Ownership: which obfuscated classes call it, with file:line refs.

## Per-method semantics
- For each non-obvious method:
  - Ghidra address (e.g. `0x401234`).
  - Decompiled C summary (paraphrased, ≤10 lines).
  - Calling convention quirks (does it block? mutate input arrays? assume specific buffer layout?).
  - Lifetime rules (allocates? frees? holds JNI global ref?).
  - Java replacement strategy.

## Struct/data layouts
- Any C struct the native side reads from a `peer` long handle; field offsets and sizes.

## Open questions
- What was deferred to a follow-up Ghidra session.
```

Trivial methods (e.g. the 180 GL entrypoints in `jaggl.OpenGL`) get one summary table instead of per-method sections.

## Ghidra MCP cheatsheet

```
# Probe the server
curl http://127.0.0.1:8089/check_connection

# Load a binary (call the corresponding mcp__ghidra-mcp__* tool from a Claude session
# after restart — the MCP bridge is wired but tools are picked up at session start)
mcp__ghidra-mcp__import_file path=/home/steve/git/github.com/stevefan1999-personal/void-client/libjaggl.so
mcp__ghidra-mcp__list_programs
mcp__ghidra-mcp__switch_program program=libjaggl.so

# Discovery
mcp__ghidra-mcp__list_methods filter=Java_
mcp__ghidra-mcp__get_function_by_name name=Java_jaggl_OpenGL_glBindTexture

# Decompile + document atomically
mcp__ghidra-mcp__analyze_function_complete address=0x… prototype=… variables=… comments=…

# Quality gate
mcp__ghidra-mcp__analyze_function_completeness address=0x…
```

The bridge auto-loads default groups (`listing,function,program`) on connect, totalling 161 tools out of 225. Pass `--no-lazy` to the bridge command line to load every group on startup if needed.

## Conventions

- `git` doesn't track Ghidra projects — keep them outside the repo. Reference findings by symbol name, not by Ghidra project path.
- Persist every meaningful finding to a research file before ending a session. Conversations expire; files survive.
- When porting a method, link back to the research file from the Java replacement's class-level comment.
