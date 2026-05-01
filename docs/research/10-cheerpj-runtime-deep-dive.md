# 10 — CheerpJ 4.3 runtime deep-dive

Reverse-engineered from the public 4.3 distribution at
`https://cjrtnc.leaningtech.com/4.3/{loader.js,cj3.js,cj3.wasm,cheerpOS.js}`.
Local cache at `docs/research/cheerpj-rev/`.

## File layout

| File | Size | Role |
|---|---|---|
| `loader.js` | 7.5 KB | Public entry. Defines `cheerpjInit`. Dynamically imports `cj3.js` as an ES module and instantiates `cj3.wasm`. Sets up DOM `MutationObserver` for legacy applet replacement. |
| `cj3.js` | 666 KB (1 line, minified) | The "Cheerp" runtime: a Cheerp-compiled C++ JVM core + JS glue. Exports the public API (`cheerpjInit`, `cheerpjRunMain`, `cheerpjCreateDisplay`, etc.) and the JNI dispatch table. |
| `cj3.wasm` | 372 KB | The WebAssembly half of the Cheerp-compiled JVM. Contains the bytecode interpreter, GC, threading primitives, and (notably) the **dynamic ELF→WASM recompiler** that runs ELF `.so` files supplied via `libraries[name].wasmModule`. |
| `cheerpOS.js` | 90 KB | "CheerpOS": a virtual filesystem layer (in-memory + IndexedDB-backed `/files/` overlay), a small libc/syscalls shim, and the X11 protocol bridge. |

The `cj3` prefix is an internal Cheerp codename retained across version bumps; the runtime version on the wire is **4.3**.

## Boot sequence

1. Page loads `loader.js`. Pure side-effect script: defines `cheerpjInit(options)` on `self`.
2. `await cheerpjInit({...})` triggers `cj3LoadImpl`, which `import()`s `cj3.js` as an ES module.
3. `cj3.js` default export is a function `f({absPath:'.../cj3.wasm'}) → Promise<module>` that:
   - Fetches `cj3.wasm` and runs `WebAssembly.instantiate(bytes, { i: { memory, ...stubs } })`.
   - Wires the resulting WASM exports back into `cj3.js`'s JS-side stub functions (e.g. `cj3LoadWasmLibrary` is `aoR` until the WASM resolves it to `al7`).
4. `cj3Init(options, loaderPath, module)` runs JVM bootstrapping inside `cj3.wasm`: mounts `/lt/` (built-in JRE), parses `options`, registers libraries.
5. Page subsequently calls `cheerpjCreateDisplay(w, h, divEl)` → AWT peer system attaches a `<canvas>` (or `<div>`-of-canvases) inside the supplied `div`.
6. `cheerpjRunMain(mainClass, classpath)` → JVM resolves the class, calls its `main(String[])`.

## Memory model

`cj3.wasm` declares its memory inside the module: `memory = new WebAssembly.Memory({initial:18, maximum:4096})` (118 MB → 256 MB). User natives (e.g. `gl4es.wasm`) **own their own memory** (`memory[0] pages: initial=26 max=128 shared`). Cross-module data is moved via:
- `cj3GetSymbolPtr(name)` — returns a CheerpJ-internal pointer
- explicit copy through helpers like `cj3LoadWasmLibrary`
- shared `SharedArrayBuffer` when both sides agree (Browsercraft turns this on)

There is **no automatic cross-module memory sharing**. Each `*.wasm` is its own sandbox. JNI calls that touch JVM heap go through accessor helpers exposed by `cj3.js` (e.g. `cj3GetIntField`, `cj3SetByteArrayRegion`), not direct pointer reads.

## Threading

`cj3.wasm` uses **shared memory + Atomics + Web Workers**. The main thread runs the EDT and orchestrates; worker threads execute the JVM bytecode (one worker per Java thread, pooled). User-supplied wasm modules export a `workerEntry` function that gets called from a freshly-spawned worker — `gl4es.wasm` does this so WebGL operations can be issued from a dedicated render worker.

Implication: a JNI native that blocks the calling thread (e.g. `Thread.sleep`) does so on a real worker, not the main browser thread; the page stays responsive.

## File system

CheerpJ presents a Linux-shaped FS rooted at `/`:
- `/lt/` — built-in JRE + tools, lazily fetched from the loader CDN per-byte-range (see `preloadResources` config). Read-only.
- `/app/` — overlay mapped to whatever HTTP origin served the page. `cheerpjInit` can rewrite this base; Browsercraft mounts its `static/` dir here.
- `/files/` — writable per-tab overlay backed by IndexedDB. Used by `cheerpOSOpen/Write/Close` for downloaded JARs (Minecraft client) and by user code via `java.io.FileOutputStream` to that path.
- `/sys/`, `/etc/` — sentinel files for libc; minimal stubs.

`new File("/app/foo").exists()` may return `false` even when `cheerpjInit` has the path mapped — CheerpJ's `File` impl checks the lazy-fetch index, not the live HTTP server. To probe the runtime reliably from inside the JVM, look at system properties (see `isCheerpJ` in `nativeport/jaggl/OpenGL.java`) instead of FS layout.

## Native dispatch — three modes

Reverse-engineered from `cj3.js` around offset 132612–135500. The user-supplied object passed via `libraries: { 'libfoo.so': <obj> }` is iterated as follows:

```js
// Pseudocode of the cj3 loop:
for (const H in obj) {
  if (H.startsWith('Java_')) {
    // Mode 1: JS-glue. Each Java_ key is a JS function bound to that JNI symbol.
    registry[H] = obj[H];
  }
}
if (obj.hasOwnProperty('wasmModule')) {
  // Mode 2: pre-built WASM-glue (or x86 ELF — see below). bytes are u0()'d
  // into the cj3.wasm heap, where cj3's loader walks the binary for symbols.
  cj3LoadWasmLibrary(libname, new Uint8Array(obj.wasmModule));
}
```

What the user calls "JS-glue" is the first arm — supplying JS functions whose names match JNI mangling (`Java_pkg_Class_method`). The user's design intent is to skip that arm entirely and stay on the WASM-glue arm for performance: the WASM exports are looked up natively from inside `cj3.wasm` without per-call JS↔WASM boundary cost.

**Hidden third mode**: when a library is **not** in the `libraries` map, CheerpJ falls back to scanning `java.library.path` for a `.so`/`.dll` file (depending on declared OS). The bytes of that file are fed into the **same** ELF→WASM dynamic recompiler as `wasmModule`. So `liblwjgl.so` doesn't need a `libraries` entry — Browsercraft drops it into `/app/lwjgl/libraries/` and `cheerpjInit({javaProperties:['java.library.path=/app/lwjgl/libraries/']})` finds it.

## ELF or WASM under `wasmModule`?

Despite the name, `wasmModule` accepts **either** an x86_64 ELF (a stock `.so`) or a pre-built WASM module. CheerpJ's loader sniffs the magic:
- `0x7f 'E' 'L' 'F'` → run x86_64 → WASM dynamic recompiler (slow startup, slower runtime than native WASM, but works for any unmodified ELF including NEEDED-graph chasing)
- `0x00 'a' 's' 'm'` → import as a sibling WebAssembly module, walk its export table for `Java_*` and `JNI_OnLoad_*` symbols (fast — runs at WebAssembly speed)

Browsercraft's `lwjgl.js` is the trivial form for the latter:
```js
var r = await fetch('/lwjgl/libraries/liblwjgl.so');
var buf = await r.arrayBuffer();
export default { wasmModule: buf };
```
— but the file is an ELF, so it actually goes through the recompiler. To exercise the fast WASM-direct path we have to ship a real `*.wasm` (which Browsercraft does for `gl4es.wasm`).

## What CheerpJ probes when the JVM calls `System.loadLibrary("foo")`

Order observed from console traces (`JVM_FindLibraryEntry`):
1. `<libraries map>['libfoo.so.1']` (or `lib<n>.so` plus version variants)
2. `java.library.path` for `libfoo.so` / `libfoo.so.1` / `<arch>-prefix`
3. Built-in soft mappings (`libEGL.so.1`, `libGLESv2.so.1` → `/lt/libraries/`)
4. Failure → `UnsatisfiedLinkError`

For each found library, after load it calls `JNI_OnLoad_<libname>` and stores the returned JNI version. Then for each `native` method declared in Java, it resolves `Java_<mangled_name>` from the loaded module's export table.

## Open questions / followups

- **Exact WASM ABI for `Java_*` exports under CheerpJ**: are all parameters i32 (CheerpJ-internal handles) or do they match standard JNI int/long/object conventions? See `docs/research/11-cheerpj-jni-abi-spec.md`.
- **Memory sharing**: can a custom WASM module *import* CheerpJ's WASM memory instead of owning its own? Would yield zero-copy JNI for byte arrays. Not yet observed.
- **Asyncify**: is there an async/yield mechanism? `asyncify` keyword absent from runtime files; CheerpJ may instead rely on WebWorker scheduling to avoid blocking.
- **`natives:` cheerpjInit option** vs `libraries:`: parsed independently (offsets ~245100). `natives:` may be a flat object of `{ Java_xxx: fn }` global to all libraries; verify experimentally.

## Citations from the runtime files

- `loader.js:49–76`: `cj3LoadImpl` — module bootstrap.
- `cj3.js@17159`: `OO()` — `WebAssembly.Memory.prototype.grow` overlay.
- `cj3.js@132612`: built-in EGL/GLESv2 soft mapping to `/lt/libraries/`.
- `cj3.js@135469`: the `Java_` prefix iteration over `libraries[name]` properties.
- `cj3.js@135512`: `wasmModule` branch — `u0(f, new Uint8Array(a))`.
- `cj3.js@363430`: per-thread `WebAssembly.Memory` allocation.
- `cj3.js@541586`: `u0(F, B)` — copies user bytes into cj3 heap and registers via `zM`.
- `cj3.js@565583`: top-level `memory = new WebAssembly.Memory({initial:18, maximum:4096})`.
- `cj3.js@594867`: `WebAssembly.instantiate(a, {i:{memory:memory, ...}})` — cj3.wasm's own instantiation, importing 100+ JS-side helper functions.
