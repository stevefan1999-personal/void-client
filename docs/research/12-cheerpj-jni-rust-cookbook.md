# 12 — Authoring CheerpJ JNI extensions in Rust

Practical recipe for building a custom WASM JNI module from Rust that
plugs into CheerpJ via the `libraries: { 'libfoo.so': { wasmModule: ... } }`
config option. Builds on the ABI spec in
`docs/research/11-cheerpj-jni-abi-spec.md` and the runtime trace in
`docs/research/10-cheerpj-runtime-deep-dive.md`.

## Why Rust → WASM rather than C/emcc

| Approach | Pros | Cons |
|---|---|---|
| **Emscripten / wasi-sdk (C/C++)** | Largest existing ecosystem, full libc | emcc adds JS-side glue we don't want; wasi-sdk works but FFI is verbose; bringing C/C++ build infra into a Java project costs developer time |
| **Rust → `wasm32-unknown-unknown`** | One toolchain (`rustup`), no JS shim, exports map 1:1 to `Java_*`, deterministic, statically linked, `#[no_std]`-able | Have to hand-roll the few `i.cj3*` imports we need; no libc |
| **Rust → `wasm32-wasip1`** | Free libc + WASI imports | Pulls in WASI scaffolding the WASM JIT inside CheerpJ may not appreciate; harder to keep the binary small |

For void-client's needs (small math kernels, byte-array operations, GL helpers if any) **`wasm32-unknown-unknown` is the sweet spot**. We control every imported function, so we know exactly which `i.cj3*` helpers we depend on.

## Project layout

```
cheerpj-jni-rs-demo/
├── Cargo.toml
├── src/lib.rs                 ← Rust JNI bindings, exported as `Java_*`
├── build.gradle.kts           ← Calls cargo, copies .wasm into demo jar
├── jvm/                       ← thin Java sample using the natives
│   └── src/main/java/demo/jni/Hello.java
└── browsercraft-glue.svelte   ← stand-alone CheerpJ test page
```

## `Cargo.toml`

```toml
[package]
name = "cheerpj-jni-demo"
version = "0.1.0"
edition = "2021"

[lib]
crate-type = ["cdylib"]
# Strict naming: every exported function must match Java_<mangled>
# bytes. cdylib is the only crate type that emits a wasm with our
# exports preserved by name.

[profile.release]
opt-level = "z"     # size first
lto = true
codegen-units = 1
panic = "abort"     # smaller, no unwind tables
strip = true

[dependencies]
# Keep dep tree empty if possible — every byte counts in the wasm.
```

Build: `cargo build --release --target wasm32-unknown-unknown`.
Output: `target/wasm32-unknown-unknown/release/cheerpj_jni_demo.wasm` (~1–2 KB for a trivial lib).

## `src/lib.rs` — minimum viable JNI lib

```rust
#![no_std]
#![allow(non_snake_case)]

// CheerpJ exports memory + table for us automatically because cdylib
// emits them. We only need to export Java_* and JNI_OnLoad_*.

#[panic_handler]
fn panic_handler(_info: &core::panic::PanicInfo) -> ! { loop {} }

/// Returns JNI version 1.8.
#[unsafe(no_mangle)]
pub extern "C" fn JNI_OnLoad_hello() -> i32 {
    0x0001_0008
}

/// Java side: `public static native int add(int a, int b);` in
/// `demo.jni.Hello`. (env, clazz, a, b) -> i32.
#[unsafe(no_mangle)]
pub extern "C" fn Java_demo_jni_Hello_add(
    _env: i32,
    _clazz: i32,
    a: i32,
    b: i32,
) -> i32 {
    a.wrapping_add(b)
}

/// Java side: `public static native long mulLong(long a, long b);`.
/// Demonstrates i64 ABI.
#[unsafe(no_mangle)]
pub extern "C" fn Java_demo_jni_Hello_mulLong(
    _env: i32,
    _clazz: i32,
    a: i64,
    b: i64,
) -> i64 {
    a.wrapping_mul(b)
}
```

## Calling back into CheerpJ — declaring `i.*` imports

When the lib needs JNI helpers (string access, byte-array fetch, exception throw, etc.), declare them as `extern "C"` inside an `extern "C"` block with `#[link(wasm_import_module = "i")]`:

```rust
#[link(wasm_import_module = "i")]
extern "C" {
    /// Returns a pointer (within OUR linear memory) to the UTF-16
    /// chars of `str`. Caller must release with cj3ReleaseStringChars.
    fn cj3GetStringChars(env: i32, jstr: i32, is_copy: *mut i32) -> i32;
    fn cj3ReleaseStringChars(env: i32, jstr: i32, chars: i32);
    fn cj3GetByteArrayElements(env: i32, jarr: i32, is_copy: *mut i32) -> i32;
    fn cj3ReleaseByteArrayElements(env: i32, jarr: i32, elems: i32, mode: i32);
    fn cj3GetStringUtf8Length(env: i32, jstr: i32) -> i32;
    fn cj3ThrowNew(env: i32, clazz: i32, msg_ptr: i32) -> i32;
    fn cj3FindClass(env: i32, name_ptr: i32) -> i32;
    fn cj3GetClockMs() -> f64;
}

#[unsafe(no_mangle)]
pub extern "C" fn Java_demo_jni_Hello_nowMillis(_env: i32, _clazz: i32) -> i64 {
    unsafe { cj3GetClockMs() as i64 }
}
```

After build, `wasm-objdump -j Import -x lib.wasm` confirms the imports are correctly namespaced as `i.cj3GetClockMs` etc.

## Allocator (when you want strings or arrays)

`#![no_std]` + `wasm32-unknown-unknown` has no allocator by default. Two options:

**Option A — bring your own bump allocator** (smallest, ~80 bytes):

```rust
use core::alloc::{GlobalAlloc, Layout};
use core::sync::atomic::{AtomicUsize, Ordering};

struct Bump;
static BRK: AtomicUsize = AtomicUsize::new(65536); // start at 64 KB

unsafe impl GlobalAlloc for Bump {
    unsafe fn alloc(&self, layout: Layout) -> *mut u8 {
        let align_mask = layout.align() - 1;
        let prev = BRK.fetch_add(layout.size() + align_mask, Ordering::Relaxed);
        ((prev + align_mask) & !align_mask) as *mut u8
    }
    unsafe fn dealloc(&self, _ptr: *mut u8, _layout: Layout) {} // no-op
}

#[global_allocator]
static GLOBAL: Bump = Bump;
```

This is enough for short-lived per-call scratch buffers. Reset via writing a fresh value to `BRK` at the top of each call if you want true scratch semantics.

**Option B — `wee_alloc` or `lol_alloc`** — drop-in tiny `GlobalAlloc` crates if you want free()/realloc(). Cost: a few KB. Don't pull `dlmalloc` from std — that path is huge.

## Linker flags worth knowing

In `.cargo/config.toml`:

```toml
[target.wasm32-unknown-unknown]
rustflags = [
  # Don't inject WASI imports — we're targeting CheerpJ, not WASI.
  "-C", "link-arg=--no-entry",
  # Export everything marked #[no_mangle] / pub extern.
  "-C", "link-arg=--export-dynamic",
  # Strip dead code aggressively (release builds already enable LTO).
  "-C", "link-arg=--gc-sections",
]
```

`--no-entry` is critical: without it `lld` looks for a `_start` and fails the link. CheerpJ doesn't drive a `_start` at all — JNI modules are invoked through their `JNI_OnLoad_*` and `Java_*` exports.

## Wiring into Gradle (Java demo side)

```kotlin
// cheerpj-jni-rs-demo/build.gradle.kts
val rustDir = layout.projectDirectory
val wasmOut = rustDir.file("target/wasm32-unknown-unknown/release/cheerpj_jni_demo.wasm")

val cargoBuild = tasks.register<Exec>("cargoBuild") {
    workingDir = rustDir.asFile
    commandLine("cargo", "build", "--release", "--target", "wasm32-unknown-unknown")
    inputs.files(rustDir.dir("src").asFileTree, rustDir.file("Cargo.toml"))
    outputs.file(wasmOut)
}

val stageWasm = tasks.register<Copy>("stageWasm") {
    dependsOn(cargoBuild)
    from(wasmOut) { rename { "libhello.wasm" } }
    into(layout.buildDirectory.dir("wasm"))
}

tasks.named("processResources") { dependsOn(stageWasm) }
```

The Java sample loads `libhello` via `System.loadLibrary("hello")`. CheerpJ resolves this through the `libraries: { 'libhello.so': { wasmModule: <bytes> } }` map injected from a Svelte page.

## Testing matrix

| Target | Toolchain | Verifier |
|---|---|---|
| Native build sanity | `cargo check` | `cargo build --release --target wasm32-unknown-unknown` |
| ABI sanity | `wasm-objdump -j Export -x cheerpj_jni_demo.wasm` shows `Java_demo_jni_Hello_add`, `JNI_OnLoad_hello`, `memory`, `tbl` | |
| Import sanity | `wasm-objdump -j Import -x cheerpj_jni_demo.wasm` shows only `i.*` and (optionally) `wasi_snapshot_preview1.*` | |
| Java-side parity | `javap -p demo.jni.Hello` matches the native method signatures we exported | |
| End-to-end | Drop the wasm into `browsercraft/static/`, point a CheerpJ page at `'libhello.so': { wasmModule: bytes }`, call `Hello.add(2, 3)` from Java, console prints `5` | |

## Performance notes

- **No JS↔WASM boundary per call.** This is the whole point of going WASM-direct rather than JS-glue. CheerpJ jumps from cj3.wasm directly to our wasm module's exported function via WebAssembly.Table indirect call.
- **Memory is module-local.** Every JNI byte-array fetch costs a copy through `cj3GetByteArrayElements`. For hot paths, cache results across calls if the array is logically immutable (e.g. shader source).
- **`f32` and `f64` are first-class WASM types** — no penalty for using them in the JNI signature.
- **i64 is fine** but pre-2023 browsers had a JS↔WASM cost when surfacing i64 to JS. Inside the WASM-direct call path that doesn't apply.

## Troubleshooting

- `UnsatisfiedLinkError: <method>` — export name mismatch. Verify mangling with `javah` (or look at the JVM trace `JVM_FindLibraryEntry: Java_<...>` in CheerpJ console).
- `RuntimeError: indirect call type mismatch` — your function signature on the Rust side doesn't match what CheerpJ expects (e.g. forgot the leading `JNIEnv` and `jclass` params, or used `usize` instead of `i32`).
- The wasm grows past a few hundred KB unexpectedly — `panic_handler` is pulling in `core::fmt`. Use `core::hint::unreachable_unchecked()` in the panic body or keep panics out entirely with `#![cfg_attr(not(test), no_std)]`.
- Browser dev tools shows `Java_*` exports as `??` — the wasm was stripped of the names section. Build without `strip = true` for development; strip only for ship.

## Known limitation: `Missing import: JVM_UnloadLibrary`

In CheerpJ 4.3, registering a custom Rust→WASM module via
`libraries: { 'libhello.so': '/jni/libhello.wasm' }` AND probing it
through the `<libname>.js` ES-module stub (which Browsercraft uses
for `gl4es.wasm`) gets the runtime to fetch our wasm and start the
JNI registration handshake, but the load fails with

```
Missing import: JVM_UnloadLibrary  (repeated ~20 times)
java.lang.UnsatisfiedLinkError: no hello in java.library.path
```

The runtime's `$.a25` JS registry does not contain `JVM_UnloadLibrary`
when our pure-WASM module asks for it (cj3.js:527928 `if(j===undefined)
{console.log("Missing import:",a);V();;}`). This is reachable code in
the cj3.wasm boot path that resolves a JVM-internal symbol against a
JS-side dispatch table populated when libraries register through the
**ELF→WASM JIT path**, not the pre-built-WASM path. Browsercraft's
own `gl4es.wasm` does not hit this because libGL.so.1 is loaded by
liblwjgl.so via dlopen (a path covered by the recompiler) rather than
by the JVM via `System.loadLibrary`.

**Workarounds while this remains the case:**
1. **Ship as x86 ELF.** Compile the Rust crate to `x86_64-unknown-linux-gnu`,
   call it `libhello.so`, drop on `java.library.path`. CheerpJ's
   recompiler handles it. Slower cold start; works today.
2. **JS-glue.** Pass `libraries: { 'libhello.so': { Java_demo_jni_Hello_add: fn, ... } }`.
   No WASM at all — but the user has explicitly excluded this path
   for performance reasons.
3. **Wait for ABI publication.** Leaning Tech may document the
   missing handshake when CheerpJ 5 lands.

Track in DESIGN.md as Decision **D9 — Rust→WASM JNI carrier format**.

## Reference: list of useful `i.*` imports

For a complete inventory, see Section "Imports inventory" in
`docs/research/11-cheerpj-jni-abi-spec.md`. Most-used in practice:

- `cj3FindClass`, `cj3GetMethodID`, `cj3GetFieldID`
- `cj3CallVoidMethod`, `cj3CallObjectMethod`, `cj3CallIntMethod`
- `cj3GetStringChars`, `cj3GetStringUtf8`, `cj3NewStringUtf`
- `cj3GetByteArrayElements`, `cj3SetByteArrayRegion`
- `cj3NewObjectArray`, `cj3GetObjectArrayElement`, `cj3SetObjectArrayElement`
- `cj3GetIntField`, `cj3SetIntField` (and per-type variants)
- `cj3MonitorEnter`, `cj3MonitorExit`
- `cj3Throw`, `cj3ThrowNew`, `cj3ExceptionCheck`, `cj3ExceptionClear`
- `cj3NewLocalRef`, `cj3DeleteLocalRef`, `cj3NewGlobalRef`, `cj3DeleteGlobalRef`
- `cj3GetClockMs`
- `cj3OpenSocket`, `cj3ConnectSocket`, `cj3Read`, `cj3Write`, `cj3Close` (network)
- `cj3LoadWasmLibrary`, `cj3GetSymbolPtr` (dynamic loading)

Each takes the same opaque `JNIEnv` i32 handle as its first argument (where applicable). Return values are i32/i64/f32/f64 per the ABI table in doc 11.
