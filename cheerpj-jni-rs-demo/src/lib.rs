//! Minimum viable CheerpJ JNI native library, written in Rust and
//! compiled to `wasm32-unknown-unknown`. Plugs into CheerpJ via
//!
//!     cheerpjInit({ libraries: { 'libhello.so': { wasmModule: bytes } } })
//!
//! See `docs/research/11-cheerpj-jni-abi-spec.md` for the contract.
//! See `docs/research/12-cheerpj-jni-rust-cookbook.md` for the recipe.
//!
//! The crate is `#![no_std]` and `panic = "abort"` so the resulting
//! wasm has zero allocator / unwinder overhead. Add a global allocator
//! later if you need strings / arrays beyond the trivial path here.

#![no_std]
#![allow(non_snake_case, clippy::missing_safety_doc)]

use core::sync::atomic::{AtomicI64, Ordering};

/// Required panic handler for `#![no_std]` + `panic = "abort"`.
/// Trap on wasm; loop on other targets (x86_64 Linux ELF for the
/// CheerpJ recompiler path) since `core::arch::wasm32` is wasm-only.
#[panic_handler]
fn panic_handler(_info: &core::panic::PanicInfo) -> ! {
    #[cfg(target_arch = "wasm32")] {
        core::arch::wasm32::unreachable()
    }
    #[cfg(not(target_arch = "wasm32"))] {
        loop { core::hint::spin_loop(); }
    }
}

// ---------- CheerpJ runtime imports we use --------------------------------
//
// Every JNI helper lives under the `i.*` namespace inside CheerpJ on the
// pre-built-WASM path. On the ELF→WASM JIT path the same helpers are
// available as ordinary symbols — the recompiler resolves them at load
// time. We declare them with the wasm_import_module attribute on wasm
// targets and as plain extern "C" on x86_64 (linker resolves at runtime
// dlopen).

#[cfg(target_arch = "wasm32")]
#[link(wasm_import_module = "i")]
unsafe extern "C" {
    fn cj3GetClockMs() -> f64;
}

#[cfg(not(target_arch = "wasm32"))]
unsafe extern "C" {
    fn cj3GetClockMs() -> f64;
}

// ---------- JNI_OnLoad ----------------------------------------------------

/// CheerpJ calls this once when `System.loadLibrary("hello")` resolves
/// our wasmModule entry. The return value is the JNI version we target;
/// 0x00010008 == JNI 1.8, which CheerpJ 4.3's JVM 8 accepts.
///
/// liblwjgl.so wasm uses the bare name `JNI_OnLoad` (not
/// `JNI_OnLoad_lwjgl`), suggesting CheerpJ probes the bare form FIRST,
/// then the `_<libname>` suffixed form. We export both so either
/// probe order resolves.
#[unsafe(no_mangle)]
pub extern "C" fn JNI_OnLoad(_vm: i32, _reserved: i32) -> i32 {
    0x0001_0008
}

#[unsafe(no_mangle)]
pub extern "C" fn JNI_OnLoad_hello(_vm: i32, _reserved: i32) -> i32 {
    0x0001_0008
}

#[unsafe(no_mangle)]
pub extern "C" fn JNI_OnUnload(_vm: i32, _reserved: i32) {}

#[unsafe(no_mangle)]
pub extern "C" fn JNI_OnUnload_hello(_vm: i32, _reserved: i32) {}

// ---------- Demo native methods ------------------------------------------
//
// Java side (in `cheerpj-jni-rs-demo/jvm/src/main/java/demo/jni/Hello.java`):
//
//     public final class Hello {
//       static { System.loadLibrary("hello"); }
//       public static native int  add(int a, int b);
//       public static native long mulLong(long a, long b);
//       public static native long nowMillis();
//       public static native int  bumpAndGet();
//     }
//
// Every native takes the standard JNI prelude (env: i32, clazz: i32)
// followed by the declared Java parameters.

#[unsafe(no_mangle)]
pub extern "C" fn Java_demo_jni_Hello_add(
    _env: i32,
    _clazz: i32,
    a: i32,
    b: i32,
) -> i32 {
    a.wrapping_add(b)
}

#[unsafe(no_mangle)]
pub extern "C" fn Java_demo_jni_Hello_mulLong(
    _env: i32,
    _clazz: i32,
    a: i64,
    b: i64,
) -> i64 {
    a.wrapping_mul(b)
}

#[unsafe(no_mangle)]
pub extern "C" fn Java_demo_jni_Hello_nowMillis(
    _env: i32,
    _clazz: i32,
) -> i64 {
    // Demonstrates calling a CheerpJ runtime helper from a JNI native.
    // The cj3GetClockMs() i.* import returns an f64; cast to i64 for
    // Java's long.
    unsafe { cj3GetClockMs() as i64 }
}

/// Stateful counter — proves cross-call state inside the wasm module.
static COUNTER: AtomicI64 = AtomicI64::new(0);

#[unsafe(no_mangle)]
pub extern "C" fn Java_demo_jni_Hello_bumpAndGet(
    _env: i32,
    _clazz: i32,
) -> i32 {
    (COUNTER.fetch_add(1, Ordering::Relaxed) + 1) as i32
}
