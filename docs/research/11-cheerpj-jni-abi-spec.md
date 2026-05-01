# 11 — CheerpJ 4.3 WASM JNI ABI specification

Reverse-engineered from `cj3.js`, `cj3.wasm`, and Browsercraft's
`gl4es.wasm`. Establishes the contract any custom WASM module must
satisfy to plug into CheerpJ via `cheerpjInit({ libraries: { ... } })`.

> **Status: experimental / inferred.** Leaning Technologies has not
> published an ABI document. Treat this as "what works in 4.3 and is
> stable enough across major versions to build on" rather than a frozen
> spec. Cross-reference against `docs/research/10-cheerpj-runtime-deep-dive.md`
> and the gl4es.wasm structure dumped via `wasm-objdump -x`.

## Module shape

A custom WASM JNI module is a standard `*.wasm` binary (magic `0x00 'a' 's' 'm'` + version `1`). At minimum it must export:

| Export | Kind | Required | Purpose |
|---|---|---|---|
| `memory` | memory | **yes** | The module's linear memory. CheerpJ does not import it; the module owns it. |
| `tbl` | table funcref | **yes** | Function pointer table (used by indirect calls inside the module). |
| `JNI_OnLoad_<libname>` | function | recommended | Returns the JNI version this lib targets (e.g. `0x00010008` for JNI 1.8). Called once on load. |
| `Java_<mangled>` | function | one per native | Implements the JNI method. See **Symbol mangling** below. |
| `JNI_OnUnload_<libname>` | function | optional | Cleanup hook (rarely used). |
| `workerEntry` | function | optional | Called from a freshly spawned Web Worker if the module wants render/IO threading (gl4es uses this). |

CheerpJ does NOT require the typical `__wasm_call_ctors` Emscripten epilogue, but if the module is built with emcc/wasi-sdk it'll be there and CheerpJ will call it.

## Symbol mangling for `Java_<mangled>`

Standard JNI mangling per [JNI spec §15.2](https://docs.oracle.com/javase/8/docs/technotes/guides/jni/spec/design.html#wp615):

```
Java_<package>_<class>_<method>[__<arg-types>]
```

Replacement rules:
- `.` and `/` in the class name → `_`
- `_` itself → `_1`
- `;` → `_2`
- `[` → `_3`
- non-ASCII → `_0XXXX` (4-digit hex, lowercase)

For overloaded methods, append `__` plus the argument JNI signature (without parens or return type), with the same escaping. Example:

```
java/lang/String.intern()Ljava/lang/String;        →  Java_java_lang_String_intern
java/util/zip/CRC32.updateBytes0([BII)I            →  Java_java_util_zip_CRC32_updateBytes0
java/util/zip/CRC32.updateBytes0(I[BII)I           →  Java_java_util_zip_CRC32_updateBytes0__I_3BII
```

CheerpJ first probes the **un-overloaded** name; if multiple natives share that mangling (i.e. overloads exist) it requires the long form per matching method. Same as desktop OpenJDK behaviour.

## Function-signature mapping

CheerpJ bridges Java→native arguments using i32/i64/f32/f64 only — there is no JVM heap pointer in the WASM module's address space. Java reference types arrive as **opaque i32 handles** that the module passes back to CheerpJ helpers (e.g. `cj3GetByteArrayElements`) to read the underlying data.

| JNI type | Native param | Notes |
|---|---|---|
| `void` | (no return) | |
| `jboolean` | `i32` (0/1) | |
| `jbyte` | `i32` | sign-extended |
| `jchar` | `i32` | UTF-16 code unit |
| `jshort` | `i32` | sign-extended |
| `jint` | `i32` | |
| `jlong` | `i64` | |
| `jfloat` | `f32` | |
| `jdouble` | `f64` | |
| `jobject` / `jclass` / `jstring` / `jarray` etc. | `i32` | opaque CheerpJ-internal handle |
| `JNIEnv*` | `i32` | first param. NOT a pointer to a function table — under CheerpJ this is a thread-local "JVM context" handle that is consumed only by `cj3*` helpers. |

So the prototype of `Java_demo_Cube_rotate(JNIEnv *env, jclass clazz, jfloat angle)` becomes a WASM function of type `(i32, i32, f32) -> nil`. CheerpJ pushes the handles + values onto the WASM stack in left-to-right order matching the JNI spec.

## CheerpJ helper imports a JNI module can call

A WASM JNI module declares imports under either:
- `i.<helper>` — CheerpJ-internal helpers (file IO, threading, GL ES bridge, JNI accessors)
- `wasi_snapshot_preview1.<fn>` — standard WASI fns (`fd_read`, `fd_write`, `proc_exit`, etc.)

Inventory of the most useful `i.*` helpers (extracted from `gl4es.wasm`'s import table; see `wasm-objdump -j Import -x gl4es.wasm`):

### File / IO
- `cj3Open(path_ptr, flags, mode) → i32` — fd
- `cj3Close(fd) → nil`
- `cj3Read(fd, buf, len) → i32`
- `cj3Write(fd, buf, len) → i32`
- `cj3Seek(fd, offset_lo, offset_hi, whence) → i32`
- `cj3Stat(path_ptr, statbuf) → i32`
- `cj3FStat(fd, statbuf) → i32`
- `cj3Unlink(path_ptr) → i32`
- `cj3FdGetFlags(fd) → i32`, `cj3FdSetFlags(fd, flags) → i32`

### Sockets
- `cj3OpenSocket(domain, type, proto)`, `cj3ConnectSocket`, `cj3BindSocket`, `cj3Poll`, `cj3SendUdp`, `cj3RecvUdp`, `cj3ShutdownSocket` — all take fd-based i32 handles
- `cj3ConnectUnixSocket` — for X11 abstract socket

### Threading
- `cj3ThreadId() → i32`
- `cj3ThreadYield() → nil`
- `cj3TerminateThread(tid) → nil`
- `cj3SetExitFutex(addr) → nil` — yields a futex-style wakeup

### Time
- `cj3GetClockMs() → f64`

### Library / symbol resolution
- `cj3LoadWasmLibrary(name_ptr, byte_len, byte_ptr) → i32` — same path as `cheerpjInit({libraries:...})` from inside a JNI module. Returns a handle.
- `cj3GetSymbolPtr(name_ptr) → i32` — looks up a function by name across loaded libs, returns funcref index in CheerpJ's table.

### JNI accessors (exposed on `i.cj3*` namespace)
gl4es.wasm doesn't import them (it's a libGL replacement, not a JNI lib), but `cj3.js@619806` lists the JS-side stubs it exports back to `cj3.wasm`. They are reachable from a JNI WASM module via `i.cj3*` imports. Examples:
- `cj3GetStringChars(env, jstring) → i32` (UTF-16 ptr)
- `cj3ReleaseStringChars(env, jstring, chars)`
- `cj3GetStringUtf8(env, jstring) → i32`
- `cj3GetByteArrayElements(env, jbyteArray, isCopy_ptr) → i32`
- `cj3ReleaseByteArrayElements(env, jbyteArray, elems, mode)`
- `cj3NewObjectArray(env, length, elementClass, initialElement) → i32`
- `cj3NewLocalRef(env, obj) → i32`
- `cj3DeleteLocalRef(env, ref)`
- `cj3NewGlobalRef(env, obj) → i32`
- `cj3CallVoidMethod`, `cj3CallIntMethod`, ... (one per return type)
- `cj3GetIntField`, `cj3SetIntField`, etc.
- `cj3MonitorEnter`, `cj3MonitorExit`
- `cj3MapArray(env, jarray, isCopy_ptr) → i32` — fast-path access if the array is already in linear memory

These are the equivalent of the `JNIEnv*` jump table in standard JNI but exposed as flat WASM imports rather than a vtable read from a pointer. They consume the `JNIEnv` opaque handle as their first argument.

### WebGL / GLES bridge (for graphics natives)
The full GL ES surface is exposed under `i.cj3Gles*`:
- `cj3GlesActiveTexture`, `cj3GlesBindBuffer`, `cj3GlesBindTexture`, `cj3GlesBlendFunc`, `cj3GlesBufferData`, `cj3GlesBufferSubData`, `cj3GlesClear`, `cj3GlesClearColor`, …

This is the pipe gl4es uses to translate desktop GL calls into WebGL via CheerpJ's main-thread proxy. A custom JNI module that wants to draw can either depend on gl4es.wasm transitively (link to libGL.so.1 → resolves to gl4es.wasm) or call `cj3Gles*` directly.

## Memory layout convention

- All pointers between WASM module and CheerpJ JS-side helpers are **module-internal byte offsets** into the module's `memory[0]`.
- For paths/strings: emit a NUL-terminated UTF-8 byte sequence and pass the byte offset.
- For struct buffers (e.g. `statbuf`): allocate a slab inside the module's heap (e.g. via emscripten's `malloc`) and pass that offset.
- CheerpJ helpers that need to **return** data into the module's heap (e.g. `cj3Read`) take a destination pointer and write directly there (cross-module memory transfer is handled by CheerpJ's runtime, not by import-side wiring).

CheerpJ does not enforce a particular allocator. Modules built with `wasi-sdk`/emscripten get standard `malloc`/`free`. Hand-rolled modules can use a bump allocator.

## Calling convention into the module

When the JVM enters a native method, CheerpJ:
1. Resolves the WASM export by mangled name.
2. Builds the argument tuple in this order: `JNIEnv handle` (i32), `jclass`/`jobject this` (i32), then declared Java parameters in source order.
3. Invokes the WASM function via the function table.
4. On return, the i32/i64/f32/f64 result becomes the JNI return value (handles wrap back to Java references; primitives pass through).
5. Pending exceptions queued via `cj3Throw(env, throwable)` are picked up after return.

## Calling convention out of the module (callbacks)

A JNI module can reach back into Java via:
- `cj3CallObjectMethod(env, this, methodID, ...)` — but methodIDs aren't ABI-stable; CheerpJ instead exposes `cj3GetMethodID(env, clazz, name_ptr, sig_ptr)` first.
- Function pointers stashed via `cj3SetCallbackPtr` (used internally by gl4es for the WebGL frame callback).

## Versioning

`JNI_OnLoad_<libname>` should return:
- `0x00010002` for JNI 1.2
- `0x00010004` for JNI 1.4
- `0x00010006` for JNI 1.6
- `0x00010008` for JNI 1.8

CheerpJ 4.x defaults to JVM 8 → return JNI 1.8. The runtime accepts ≤ its own max; returning a too-new version makes the load fail with `UnsupportedClassVersionError`.

## Worked example: minimal "hello" WASM JNI lib

Java side:
```java
package demo;
public class Hello {
  public static native int add(int a, int b);
  static { System.loadLibrary("hello"); }
}
```

The mangled native name is `Java_demo_Hello_add`.

Required `*.wasm` exports:

```wat
(module
  (memory (export "memory") 1)
  (table (export "tbl") 0 funcref)
  (func (export "JNI_OnLoad_hello") (result i32)
    i32.const 0x00010008)        ;; JNI 1.8
  (func (export "Java_demo_Hello_add") (param i32 i32 i32 i32) (result i32)
    ;; (env, clazz, a, b) -> a + b
    local.get 2
    local.get 3
    i32.add)
)
```

JS bootstrap:
```js
const wasmBytes = await (await fetch('/hello.wasm')).arrayBuffer();
await cheerpjInit({
  version: 8,
  libraries: {
    'libhello.so': { wasmModule: wasmBytes }
  }
});
await cheerpjRunMain('demo.Hello', '/app/hello.jar');
```

That's the entire ABI. Everything more complex (string args, byte-array reads, throwing exceptions, calling Java methods back) goes through `i.cj3*` imports as documented above.

## Verification path

1. Build the lib (see `docs/research/12-cheerpj-jni-rust-cookbook.md`).
2. `wasm-objdump -x dist.wasm | grep -E "Java_|JNI_OnLoad|memory\[|table\["` — confirm exports match the spec.
3. Drop the `*.wasm` into `browsercraft/static/`, register via `libraries`, run, verify the Java side returns the right value (or hit a breakpoint via DevTools — exports are visible by name in the WASM tab).
