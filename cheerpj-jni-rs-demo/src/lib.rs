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
/// Trapping immediately is the smallest possible body — the wasm
/// engine raises a RuntimeError which CheerpJ surfaces as JNI failure.
#[panic_handler]
fn panic_handler(_info: &core::panic::PanicInfo) -> ! {
    core::arch::wasm32::unreachable()
}

// ---------- CheerpJ runtime imports we use --------------------------------
//
// Every JNI helper lives under the `i.*` namespace inside CheerpJ. We
// only declare what we actually call — wasm-objdump on the compiled lib
// confirms the import list matches.

#[link(wasm_import_module = "i")]
unsafe extern "C" {
    /// Wall-clock millisecond timer. Same source the JVM uses for
    /// System.currentTimeMillis under CheerpJ.
    fn cj3GetClockMs() -> f64;
}

// ---------- JNI_OnLoad ----------------------------------------------------

/// CheerpJ calls this once when `System.loadLibrary("hello")` resolves
/// our wasmModule entry. The return value is the JNI version we target;
/// 0x00010008 == JNI 1.8, which CheerpJ 4.3's JVM 8 accepts.
#[unsafe(no_mangle)]
pub extern "C" fn JNI_OnLoad_hello() -> i32 {
    0x0001_0008
}

/// CheerpJ probes `JVM_UnloadLibrary` on the wasm module's export table
/// after JNI_OnLoad. It is a JVM-internal hook (analogous to dlclose);
/// we have nothing to clean up so this is a no-op. Without the export
/// CheerpJ logs "Missing import: JVM_UnloadLibrary" repeatedly and
/// fails to register the lib's natives.
#[unsafe(no_mangle)]
pub extern "C" fn JVM_UnloadLibrary(_handle: i32) {}

/// Optional: per-library unload hook the JVM may call before
/// JVM_UnloadLibrary. Mirrors `JNI_OnUnload_<libname>` from the JNI spec.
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
