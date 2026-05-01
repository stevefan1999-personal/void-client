# 04 — `libsw3d.so` (Phase 2)

> Phase 1 priority is GL + audio. This doc is a **scoping survey**, not a port plan. Do not act on it until Phase 1 ships and Decision 1 (drop vs. port) is settled.

## Binary

| | |
|---|---|
| Path | `/home/steve/git/github.com/stevefan1999-personal/void-client/libsw3d.so` |
| Size | 1.4 MB |
| Class | ELF64 x86-64, dynamically linked, not stripped |
| Functions seen by Ghidra | 1103 |
| `Java_*` exports | 187 |
| `NEEDED` | `libjawt.so`, libstdc++/libm/libgcc_s/libc |

`libjawt.so` link confirms the rasterizer writes pixels into an AWT-managed image / drawable directly — no GL involvement.

## JNI surface — 187 exports across 15 obfuscated client classes

Unlike `libjaggl.so`, the JNI methods are scattered across a wide cross-section of the obfuscated client. The `oa.java` file is the dominant one (it's the one that loads `sw3d` at line 468), but ~14 other single/two-letter classes also declare native methods that resolve here.

| Class | Export count | Likely role (from method-letter conventions in the deobfuscated client) |
|---|---|---|
| `oa` | ~58 | Software rasterizer toolkit (`ha_Sub1` peer + drawing) |
| `i`  | ~33 | Texture/colour management |
| `ja` | ~18 | Triangle / scanline rasterization |
| `j`  | ~17 | Vertex / matrix ops |
| `t`  | ~10 | Texture sampling helpers |
| `a`  | ~17 | (entry-letter `a`) lighting / state setup |
| `n`  | 4 | minor |
| `h`  | 5 | minor |
| `la` | 5 | minor |
| `ya` | 4 | minor |
| `wa` | 3 | minor |
| `xa` | 2 | minor |
| `ba` | 1 | minor |
| `na` | 2 | minor |
| `p`  | 5 | minor |

Because the obfuscator already collapsed method names to single letters (`Java_oa_E`, `Java_oa_M`, etc.), Ghidra cannot recover semantic names from the symbol table alone. Decompilation + signature analysis is required for each one.

## Where the natives are declared on the Java side

`grep -nE "final native" client/src/` enumerates every site. Notable concentration in `client/src/oa.java`, `i.java`, `ja.java`, `j.java`, `t.java`, `a.java` (the rasterizer-adjacent obfuscated classes). Phase 2 must edit these files surgically: replace `final native ReturnType M(args);` with `final ReturnType M(args) { … body … }`. **Modifier and signature must remain bit-identical** so the obfuscated client's bytecode still resolves the methods at runtime.

## Two strategies (Decision 1)

### Option A — Drop sw3d (recommended)

LWJGL 3 already requires a GL2-capable GPU. Software fallback is redundant on any machine that can run modern Java. Implementation:

1. Modify the renderer-selection probe (`Class9.method58` checks `jaclib` + `hw3d`; the sw3d path is selected through the same `Class348_Sub40_Sub19.method3098` mechanism) so that `sw3d` library load is short-circuited or its failure path is preferred over GL.
2. Stub each `final native …;` method body with `throw new UnsupportedOperationException("sw3d disabled")` **only if** removing the `native` keyword is truly required — but if the client never calls them (because the renderer-picker chose GL), they can stay native and simply never resolve. Verify by booting with `libsw3d.so` removed from the runtime path.
3. Document in `docs/adr/0001-drop-sw3d.md`.

### Option B — Port to pure Java

Roughly:

1. **Survey pass** — for each of the 187 JNI exports, run `mcp__ghidra-mcp__analyze_function_complete` to capture prototype + variable types + comments + plate text. Group by Java owner-class.
2. **Architecture writeup** — derive the rasterizer pipeline (vertex transform → triangle setup → scanline → texture sample → pixel blend → buffer write to `libjawt`-supplied surface). Separate writeups per pipeline stage, not per method.
3. **Port stage by stage**, lowest-level first (texture sample, blend), then triangle setup, then top-level entry points. Each stage gets unit tests against captured native outputs (recorded by emulating one frame against the live native lib first).
4. **Vector API** — `jdk.incubator.vector` for the inner triangle scanline; trivial parallelism on outer triangle dispatch via `ForkJoinPool`.

Effort estimate: **2–4 engineer-weeks**, dominated by triangle setup math and texture-sampling fixed-point quirks. Worth the time only if the user wants software-fallback rendering for headless CI runs or weak-GPU users.

## Recommended next step

Defer until Phase 1 ships. Then: confirm Decision 1 with the user. If Option A, commit a short ADR and remove the binary from runtime. If Option B, schedule a dedicated session that begins with `analyze_function_complete` over all 187 exports and a per-class JSON dump for tracking.

## Open questions

- Are any of the 187 natives reachable from a GL-only code path? **Suspected no, but verify** by booting with `libsw3d.so` deleted and watching for `UnsatisfiedLinkError`. If yes, those few methods need stubs even under Option A.
- Does `Class9.method58` (capability probe) make a hard requirement on `sw3d` loading successfully? Read it before touching the loader.
- The JAWT linkage in `libsw3d.so` suggests an alternative back-buffer present-path. Check whether `Class348_Sub5` or `Class306` (the sw3d toolkit class) bypasses the regular GL frontbuffer path — if so, dropping sw3d may also drop a code path the GL toolkit doesn't replicate.
