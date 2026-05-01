/*
 * Java side of the CheerpJ Rust→WASM JNI proof of concept.
 *
 * Native impl in ../../../../../src/lib.rs (Rust, compiled to
 * cheerpj_jni_demo.wasm). Loaded by CheerpJ via:
 *
 *   cheerpjInit({ libraries: { 'libhello.so': { wasmModule: bytes } } });
 *   cheerpjRunMain('demo.jni.Hello', '/app/jni/Hello.jar');
 *
 * Each native demonstrates a different JNI ABI shape: i32, i64, an
 * i.cj3* helper round-trip, and stateful module memory.
 */
package demo.jni;

public final class Hello {
  static { System.loadLibrary("hello"); }

  public static native int  add(int a, int b);
  public static native long mulLong(long a, long b);
  public static native long nowMillis();
  public static native int  bumpAndGet();

  public static void main(String[] args) {
    System.out.println("[hello] add(2, 3) = " + add(2, 3));
    System.out.println("[hello] mulLong(1_000_000_000L, 7L) = " + mulLong(1_000_000_000L, 7L));
    System.out.println("[hello] nowMillis() = " + nowMillis());
    for (int i = 0; i < 3; i++) {
      System.out.println("[hello] bumpAndGet() = " + bumpAndGet());
    }
    System.out.println("[hello] OK — Rust→WASM JNI works under CheerpJ.");
  }
}
