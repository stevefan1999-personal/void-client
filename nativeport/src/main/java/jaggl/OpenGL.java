/*
 * Pure-Java reimplementation of jaggl.OpenGL — a thin LWJGL 2 facade backed
 * by an org.lwjgl.opengl.AWTGLCanvas embedded in the obfuscated client's
 * applet hierarchy.
 *
 * Targeting LWJGL 2.9.3 because CheerpJ (JVM-in-WASM) emulates the LWJGL 2
 * JNI surface, not LWJGL 3. Every public/static/final modifier and method
 * signature must match the original native shim bit-exactly — the obfuscated
 * client links by symbol at runtime.
 *
 * Adaptive rendering: AWTGLCanvas IS an AWT Canvas, so the JFrame's
 * BorderLayout drives canvas size as the user resizes the window. Build-634's
 * native RESIZABLE screen mode (Class85.method830(2, ...)) makes the engine
 * pull canvas dimensions from Container.getSize() every frame, so UI elements
 * relayout naturally. See:
 *   docs/research/06-build634-resizable-ui-mode.md
 *   docs/research/07-lwjgl2-awtglcanvas-integration.md
 */
package jaggl;

import java.awt.Canvas;
import java.awt.Component;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.Map;

import org.lwjgl.BufferUtils;
import org.lwjgl.LWJGLException;
import org.lwjgl.opengl.ARBBufferObject;
import org.lwjgl.opengl.ARBDrawBuffers;
import org.lwjgl.opengl.ARBProgram;
import org.lwjgl.opengl.ARBShaderObjects;
import org.lwjgl.opengl.ARBVertexBufferObject;
import org.lwjgl.opengl.AWTGLCanvas;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.EXTFramebufferBlit;
import org.lwjgl.opengl.EXTFramebufferMultisample;
import org.lwjgl.opengl.EXTFramebufferObject;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.PixelFormat;

import jaclib.memory.heap.NativeHeap;

public class OpenGL {
  static { extractNatives(); }

  // LWJGL 2's Sys.<clinit> calls System.loadLibrary, which only consults
  // java.library.path. Extract the per-platform natives we ship at jar root
  // and point org.lwjgl.librarypath at the temp dir BEFORE LWJGL is touched.
  private static void extractNatives() {
    boolean cheerpj = isCheerpJ();
    boolean alreadyOnPath = hasLwjglOnLibraryPath();
    System.out.println("[jaggl] extractNatives: cheerpj=" + cheerpj
        + " alreadyOnPath=" + alreadyOnPath
        + " os.name=" + System.getProperty("os.name")
        + " os.arch=" + System.getProperty("os.arch"));
    // Skip if (a) we are running under CheerpJ — every signal we can think
    // of — or (b) java.library.path already contains a viable lwjgl native.
    // Reason: cheerpjInit bootstraps java.library.path=/app/lwjgl/libraries/
    // with a Linux liblwjgl.so ready for ELF→WASM recompilation; if our
    // temp-dir extraction also sets org.lwjgl.librarypath, LWJGL 2's Sys
    // checks our (broken) path first and never falls through to CheerpJ's.
    if (cheerpj || alreadyOnPath) {
      System.out.println("[jaggl] extractNatives: skipping (already provisioned)");
      return;
    }
    try {
      java.io.File tmp = new java.io.File(System.getProperty("java.io.tmpdir"),
          "void-client-lwjgl-" + System.getProperty("user.name", "anon"));
      tmp.mkdirs();
      String os = System.getProperty("os.name", "").toLowerCase();
      boolean is64 = System.getProperty("os.arch", "").toLowerCase().contains("64");
      String[] names = os.contains("win")
          ? new String[]{"lwjgl.dll", "lwjgl64.dll", "OpenAL32.dll", "OpenAL64.dll"}
          : (os.contains("mac") || os.contains("darwin"))
              ? new String[]{"liblwjgl.dylib", "openal.dylib"}
              : is64 ? new String[]{"liblwjgl64.so", "libopenal64.so"}
                     : new String[]{"liblwjgl.so", "libopenal.so"};
      System.out.println("[jaggl] extractNatives: tmp=" + tmp.getAbsolutePath() + " names=" + java.util.Arrays.toString(names));
      ClassLoader cl = OpenGL.class.getClassLoader();
      int extracted = 0;
      for (String name : names) {
        java.io.InputStream in = cl.getResourceAsStream(name);
        if (in == null) {
          System.out.println("[jaggl]   missing resource: " + name);
          continue;
        }
        java.io.File target = new java.io.File(tmp, name);
        try (java.io.OutputStream out = new java.io.FileOutputStream(target)) {
          byte[] buf = new byte[8192];
          int n;
          while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally { in.close(); }
        System.out.println("[jaggl]   extracted: " + target.getAbsolutePath() + " (" + target.length() + " bytes)");
        extracted++;
      }
      System.out.println("[jaggl] extractNatives: " + extracted + "/" + names.length + " files extracted");
      // Append rather than replace. LWJGL 2's Sys.doLoadLibrary scans
      // org.lwjgl.librarypath first, then java.library.path. Replacing
      // would shadow CheerpJ's own /app/lwjgl/libraries/ entries; append
      // means our temp dir is searched as one extra colon-separated path.
      String prior = System.getProperty("org.lwjgl.librarypath", "");
      String merged = prior.isEmpty()
          ? tmp.getAbsolutePath()
          : prior + java.io.File.pathSeparator + tmp.getAbsolutePath();
      System.setProperty("org.lwjgl.librarypath", merged);
      System.out.println("[jaggl] extractNatives: org.lwjgl.librarypath=" + merged);

      // Belt-and-braces: System.load the lwjgl native by absolute path so
      // the JVM tracks it as already-loaded. LWJGL 2's Sys.<clinit> still
      // calls System.loadLibrary("lwjgl"/"lwjgl64") which goes through
      // ClassLoader.loadLibrary; the JVM short-circuits if a library with
      // the same canonical filename is already loaded by this classloader.
      String mainName = is64
          ? (os.contains("win") ? "lwjgl64.dll" : os.contains("mac") || os.contains("darwin") ? "liblwjgl.dylib" : "liblwjgl64.so")
          : (os.contains("win") ? "lwjgl.dll"   : os.contains("mac") || os.contains("darwin") ? "liblwjgl.dylib" : "liblwjgl.so");
      java.io.File loadTarget = new java.io.File(tmp, mainName);
      if (loadTarget.exists()) {
        try {
          System.load(loadTarget.getAbsolutePath());
          System.out.println("[jaggl] extractNatives: System.load OK: " + loadTarget.getAbsolutePath());
        } catch (UnsatisfiedLinkError e) {
          // OK if already loaded — Sys.<clinit> may have run first.
          System.out.println("[jaggl] extractNatives: System.load: " + e.getMessage());
        }
      } else {
        System.err.println("[jaggl] extractNatives: expected " + loadTarget.getAbsolutePath() + " but it's missing");
      }
      maybeDumpDiagnostics();
    } catch (Throwable t) {
      System.err.println("[jaggl] extractNatives failed: " + t);
      t.printStackTrace();
    }
  }

  private static void maybeDumpDiagnostics() {
    if (System.getProperty("jaggl.debug") == null) return;
    System.out.println("[jaggl] os.name=" + System.getProperty("os.name")
        + " os.arch=" + System.getProperty("os.arch")
        + " java.home=" + System.getProperty("java.home")
        + " java.vendor=" + System.getProperty("java.vendor")
        + " java.vm.name=" + System.getProperty("java.vm.name"));
    System.out.println("[jaggl] java.library.path=" + System.getProperty("java.library.path"));
    System.out.println("[jaggl] org.lwjgl.librarypath=" + System.getProperty("org.lwjgl.librarypath"));
    System.out.println("[jaggl] cheerpj=" + isCheerpJ() + " hasLwjglOnLibraryPath=" + hasLwjglOnLibraryPath());
  }

  public static boolean isCheerpJRuntime() { return isCheerpJ(); }

  private static boolean isCheerpJ() {
    if (System.getProperty("cheerpj.version") != null) return true;
    if (System.getProperty("cheerpj.runtime") != null) return true;
    String javaHome   = System.getProperty("java.home",      "");
    String javaVendor = System.getProperty("java.vendor",    "").toLowerCase();
    String javaVmName = System.getProperty("java.vm.name",   "").toLowerCase();
    String javaVmVendor = System.getProperty("java.vm.vendor", "").toLowerCase();
    if (javaHome.startsWith("/lt/")) return true;
    if (javaVendor.contains("leaning") || javaVendor.contains("cheerp")) return true;
    if (javaVmName.contains("cheerp") || javaVmVendor.contains("cheerp")) return true;
    if (javaVmName.contains("leaning") || javaVmVendor.contains("leaning")) return true;
    // CheerpJ's filesystem exposes its JRE root at /lt — sentinel files we
    // know exist (per browsercraft preloadResources keys).
    if (new java.io.File("/lt/etc/users").exists()) return true;
    if (new java.io.File("/lt/8/jre/lib/rt.jar").exists()) return true;
    return false;
  }

  private static boolean hasLwjglOnLibraryPath() {
    String libPath = System.getProperty("java.library.path", "");
    for (String dir : libPath.split(java.io.File.pathSeparator)) {
      if (dir.isEmpty()) continue;
      java.io.File d = new java.io.File(dir);
      if (new java.io.File(d, "liblwjgl.so").exists())   return true;
      if (new java.io.File(d, "liblwjgl64.so").exists()) return true;
      if (new java.io.File(d, "lwjgl.dll").exists())     return true;
      if (new java.io.File(d, "lwjgl64.dll").exists())   return true;
      if (new java.io.File(d, "liblwjgl.dylib").exists())return true;
    }
    return false;
  }

  /**
   * Factory invoked by the patched {@code Applet_Sub1.method87} in place of
   * {@code new Canvas_Sub1(component)}. Returns an AWTGLCanvas that the
   * obfuscated client treats as its rendering surface — substitution is
   * transparent because AWTGLCanvas extends java.awt.Canvas.
   *
   * paintGL() is overridden to a no-op: the obfuscated client renders from
   * its own game-loop thread via explicit makeCurrent/swapBuffers, so EDT
   * auto-paints would otherwise race the game thread for the GL context.
   */
  public static Canvas createSurfaceCanvas(Component component) {
    // CheerpJ-mode: hand back a plain java.awt.Canvas. AWTGLCanvas would
    // hit "Could not find VisualInfo from peer info" because LWJGL 2's
    // LinuxContextImplementation.create reads X11 VisualInfo from JAWT's
    // peer struct and CheerpJ's fake X11 doesn't populate that field.
    // OpenGL.init() then calls Display.setParent(canvas) + Display.create()
    // — same path Browsercraft's Minecraft uses, which routes through
    // LinuxDisplay's own X11 connection (intercepted by gl4es) instead.
    if (isCheerpJ()) return new Canvas();
    try {
      // paintGL is no-op: the obfuscated client renders from its own
      // game-loop thread via explicit makeCurrent/swapBuffers. The first
      // EDT paint is still required because AWTGLCanvas creates its
      // peer_info lazily inside paint() — without that initial paint the
      // game thread's makeCurrent throws "Canvas not yet displayable"
      // forever. Subsequent EDT paints (after the game thread takes the
      // context) throw harmless IllegalStateException stack traces; we
      // accept that noise as the cost of LWJGL 2's threading model.
      return new AWTGLCanvas(new PixelFormat()) {
        private static final long serialVersionUID = 1L;
        @Override protected void paintGL() { /* game thread renders */ }
        @Override protected void exceptionOccurred(LWJGLException e) {
          // AWTGLCanvas swallows JAWT peer-creation failures by routing
          // them through this hook. Default impl logs nothing — surfacing
          // the stack trace is the only way to diagnose CheerpJ pixel
          // format / JAWT bridge mismatches without source-patching LWJGL.
          System.err.println("[jaggl] AWTGLCanvas exceptionOccurred: " + e);
          e.printStackTrace();
        }
      };
    } catch (LWJGLException e) {
      throw new RuntimeException("jaggl.OpenGL.createSurfaceCanvas failed", e);
    }
  }

  // ----- Instance state (names preserved for symbol-link compatibility) -----
  private Thread a;
  private static Hashtable b = new Hashtable();
  private Hashtable c;
  long peer;
  private AWTGLCanvas glCanvas;
  private boolean cheerpJMode;
  private Canvas displayParent;

  private static final Map<Integer, ByteBuffer> mappedBuffers = new HashMap<Integer, ByteBuffer>();

  // ----- Lifecycle: a()/b() = release/acquire current GL context, a(String) = extension probe -----

  public final synchronized boolean a() {
    if (this.a != Thread.currentThread()) return false;
    detachPeer();
    b.remove(this.a);
    this.a = null;
    return true;
  }

  public final synchronized boolean b() {
    Thread t = Thread.currentThread();
    if (!attachPeer()) return false;
    OpenGL prev = (OpenGL) b.put(t, this);
    if (prev != null) prev.a = null;
    this.a = t;
    return true;
  }

  public final boolean a(String ext) {
    if (this.c == null) {
      this.c = new Hashtable();
      for (String tok : OpenGL.glGetString(7939).split(" ")) {
        tok = tok.trim();
        if (!tok.isEmpty()) this.c.put(tok, tok);
      }
    }
    return this.c.containsKey(ext);
  }

  public final long init(Canvas canvas, int v2, int v3, int bpp, int depth, int stencil, int v7) {
    if (canvas == null) throw new IllegalArgumentException("init: canvas is null");
    if (this.peer != 0L)  throw new IllegalStateException("init: already created");

    if (isCheerpJ()) {
      // CheerpJ path: Display.setParent(canvas) + Display.create(). Bypasses
      // JAWT VisualInfo lookup that AWTGLCanvas relies on; CheerpJ's gl4es
      // intercepts LinuxDisplay's glX calls directly. Same pattern Browsercraft
      // uses for Minecraft.
      this.cheerpJMode = true;
      this.displayParent = canvas;
      try {
        ensureCanvasDisplayable(canvas);
        Display.setParent(canvas);
        Display.create(new PixelFormat(bpp >= 24 ? bpp : 0,
            bpp >= 32 ? 8 : 0, depth > 0 ? depth : 0, stencil > 0 ? stencil : 0, 0));
      } catch (LWJGLException e) {
        throw new RuntimeException("init: Display.create under CheerpJ failed", e);
      }
      this.peer = 1L;
      triggerResizableMode();
      return this.peer;
    }

    if (!(canvas instanceof AWTGLCanvas)) {
      throw new IllegalStateException(
          "init: expected AWTGLCanvas (provided by jaggl.OpenGL.createSurfaceCanvas), got "
              + canvas.getClass().getName()
              + ". Did Applet_Sub1.method87 run with the patched canvas factory?");
    }
    this.glCanvas = (AWTGLCanvas) canvas;
    this.peer = 1L;
    // Applet_Sub1.method87 ran on the game thread and added the canvas to
    // its container from there — but AWTGLCanvas's JAWT-backed addNotify
    // only initializes peer_info reliably when invoked on the EDT, so the
    // canvas can be present in the AWT hierarchy yet report
    // isDisplayable()==false to makeCurrent. Force addNotify on the EDT
    // before any GL call.
    ensureDisplayable(this.glCanvas);
    // Force one EDT paint cycle to initialize the GL context — AWTGLCanvas
    // creates its context lazily inside the first paint() call, and the game
    // thread's makeCurrent below would otherwise throw.
    forceContextInit(this.glCanvas);
    // Switch to build-634's native RESIZABLE screen mode so the engine reads
    // canvas dim from Container.getSize() per frame instead of using the
    // hardcoded 765x503. Reflective so this jar stays decoupled from the
    // obfuscated class names at compile time.
    triggerResizableMode();
    return this.peer;
  }

  private static void ensureCanvasDisplayable(final Canvas canvas) {
    Runnable r = new Runnable() {
      public void run() {
        if (canvas.isDisplayable()) return;
        try { canvas.addNotify(); } catch (Throwable ignored) {}
        if (canvas.isDisplayable()) return;
        java.awt.Container parent = canvas.getParent();
        if (parent != null) {
          parent.remove(canvas);
          parent.add(canvas);
        }
      }
    };
    try {
      if (javax.swing.SwingUtilities.isEventDispatchThread()) r.run();
      else javax.swing.SwingUtilities.invokeAndWait(r);
    } catch (Throwable ignored) {}
    long deadline = System.currentTimeMillis() + 1000;
    while (!canvas.isDisplayable() && System.currentTimeMillis() < deadline) {
      try { Thread.sleep(10); } catch (InterruptedException ie) { return; }
    }
  }

  private static void ensureDisplayable(final AWTGLCanvas awt) {
    Runnable r = new Runnable() {
      public void run() {
        if (awt.isDisplayable()) return;
        // addNotify is idempotent and safe to call when the component is
        // already attached to a displayable parent. Re-adding to the parent
        // is a fallback when addNotify alone doesn't realize the peer (e.g.
        // the parent's own addNotify also got skipped because the original
        // add() ran off-EDT).
        try { awt.addNotify(); } catch (Throwable ignored) {}
        if (awt.isDisplayable()) return;
        java.awt.Container parent = awt.getParent();
        if (parent != null) {
          parent.remove(awt);
          parent.add(awt);
        }
      }
    };
    try {
      if (javax.swing.SwingUtilities.isEventDispatchThread()) r.run();
      else javax.swing.SwingUtilities.invokeAndWait(r);
    } catch (Throwable ignored) {}
    // Brief settle so the JAWT bridge installs its peer_info before
    // the game thread races to makeCurrent.
    long deadline = System.currentTimeMillis() + 1000;
    while (!awt.isDisplayable() && System.currentTimeMillis() < deadline) {
      try { Thread.sleep(10); } catch (InterruptedException ie) { return; }
    }
  }

  private static void forceContextInit(final AWTGLCanvas awt) {
    // Synchronously invoke paint() on the EDT so AWTGLCanvas creates peer_info
    // before the game thread's makeCurrent runs. Schedule via repaint() is
    // unreliable — paint may not flush within our timeout — so we drive paint
    // directly with a real Graphics from the live peer.
    Runnable r = new Runnable() {
      public void run() {
        java.awt.Graphics g = awt.getGraphics();
        if (g == null) { awt.repaint(); return; }
        try { awt.paint(g); }
        catch (Throwable ignored) { /* peer_info still gets initialized inside paint */ }
        finally { g.dispose(); }
      }
    };
    try {
      if (javax.swing.SwingUtilities.isEventDispatchThread()) r.run();
      else javax.swing.SwingUtilities.invokeAndWait(r);
    } catch (Throwable ignored) {}
  }

  private static void triggerResizableMode() {
    try {
      // Class85.method830(int mode, int width, byte tag, boolean force, int height)
      // mode 2 = RESIZABLE. See docs/research/06-build634-resizable-ui-mode.md.
      java.lang.reflect.Method m = Class.forName("Class85").getDeclaredMethod(
          "method830", int.class, int.class, byte.class, boolean.class, int.class);
      m.setAccessible(true);
      m.invoke(null, 2, -1, (byte) 102, false, -1);
    } catch (Throwable ignored) { /* obfuscated names absent in test harness */ }
  }

  // ----- Public lifecycle (signature-preserving forwarders) -----

  public final boolean setSurface(long var1) {
    if (cheerpJMode) {
      try { Display.makeCurrent(); return true; }
      catch (Throwable t) { return false; }
    }
    if (glCanvas == null) return false;
    // Catch Throwable, not just LWJGLException: AWTGLCanvas.makeCurrent
    // throws IllegalStateException("Canvas not yet displayable") when the
    // JAWT peer_info hasn't been installed yet (race between game thread
    // and the EDT's first paint). The retry loop in ha_Sub2.method3776
    // (and our cube-sphere demo) calls b() in a tight loop expecting a
    // boolean — letting the exception propagate kills the render thread.
    try { glCanvas.makeCurrent(); return true; }
    catch (Throwable t) { return false; }
  }
  private boolean attachPeer() { return setSurface(this.peer); }
  private void detachPeer() {
    if (cheerpJMode) {
      try { Display.releaseContext(); } catch (Throwable ignored) {}
      return;
    }
    if (glCanvas == null) return;
    try { glCanvas.releaseContext(); } catch (LWJGLException ignored) {}
  }

  public final void swapBuffers() {
    if (cheerpJMode) {
      // Display.update() = swapBuffers + processMessages. processMessages is
      // safe under CheerpJ; X11 events are intercepted into AWT events.
      try { Display.swapBuffers(); } catch (Throwable ignored) {}
      return;
    }
    if (glCanvas == null) return;
    try { glCanvas.swapBuffers(); } catch (LWJGLException ignored) {}
    // Do NOT release the context here. The obfuscated client makes GL calls
    // BEFORE its per-frame b() (e.g., client.method116 → ha_Sub2.KA → glEnable
    // during scene-prep), so dropping the context between swap and the next
    // b() crashes the game thread with "No OpenGL context found in the
    // current thread". EDT auto-paint is already silenced via
    // canvas.setIgnoreRepaint(true) in createSurfaceCanvas.
  }

  // AWT layout drives the canvas size; the obfuscated client picks up new
  // dims via Class215's per-frame Container.getSize() read in RESIZABLE mode.
  public final void surfaceResized(long var1) {}

  public final void release() {
    if (cheerpJMode) {
      try { Display.destroy(); } catch (Throwable ignored) {}
      cheerpJMode = false;
      displayParent = null;
    }
    if (glCanvas != null) {
      try { glCanvas.destroy(); } catch (Throwable ignored) {}
      glCanvas = null;
    }
    peer = 0L;
  }

  public final long prepareSurface(Canvas var1) { return 0L; }
  public final void releaseSurface(Canvas var1, long var2) {}

  public final void setPbuffer(long var1)         { throw new UnsupportedOperationException("pbuffers not supported"); }
  public final void releasePbuffer(long var1)     { throw new UnsupportedOperationException("pbuffers not supported"); }
  public final long createPbuffer(int w, int h)   { throw new UnsupportedOperationException("pbuffers not supported (use FBOs)"); }
  public final boolean arePbuffersAvailable()     { return false; }
  public final void setSwapInterval(int var1)     {
    if (cheerpJMode) { try { Display.setSwapInterval(var1); } catch (Throwable ignored) {} return; }
    if (glCanvas != null) glCanvas.setSwapInterval(var1);
  }

  // ----- Buffer slicing helpers (LWJGL 2 has Buffer-only overloads, no T[]) -----

  private static IntBuffer slice(int[] a, int off) { return slice(a, off, a.length - off); }
  private static IntBuffer slice(int[] a, int off, int len) {
    IntBuffer b = BufferUtils.createIntBuffer(len);
    b.put(a, off, len); b.flip(); return b;
  }
  private static FloatBuffer slice(float[] a, int off) {
    int len = a.length - off;
    FloatBuffer b = BufferUtils.createFloatBuffer(len);
    b.put(a, off, len); b.flip(); return b;
  }
  private static ByteBuffer slice(byte[] a, int off) { return slice(a, off, a.length - off); }
  private static ByteBuffer slice(byte[] a, int off, int len) {
    ByteBuffer b = BufferUtils.createByteBuffer(len);
    b.put(a, off, len); b.flip(); return b;
  }

  // ----- Generic gen-id dispatcher (dedupes glGenTextures/Buffers/Framebuffers/Renderbuffers) -----

  private interface IntFn { void apply(IntBuffer b); }

  private static void genIds(int n, int[] arr, int off, IntFn fn) {
    if (n <= 0) return;
    IntBuffer buf = BufferUtils.createIntBuffer(n);
    fn.apply(buf);
    for (int i = 0; i < n; i++) arr[off + i] = buf.get(i);
  }

  // ----- Buffer mapping (target-keyed cache so unmap can recover the ByteBuffer) -----

  static final long glMapBufferARB(int target, int access) {
    ByteBuffer buf = ARBVertexBufferObject.glMapBufferARB(target, access, null);
    if (buf == null) return 0L;
    synchronized (mappedBuffers) { mappedBuffers.put(target, buf); }
    return ((long) target) & 0xFFFFFFFFL;
  }

  static final boolean glUnmapBufferARB(int target) {
    synchronized (mappedBuffers) { mappedBuffers.remove(target); }
    return ARBVertexBufferObject.glUnmapBufferARB(target);
  }

  // ----- Long-as-pointer methods: NativeHeap.lookupBuffer translates synthetic IDs -----

  public static final void glBufferDataARBa(int target, int size, long ptr, int usage) {
    ByteBuffer src = NativeHeap.lookupBuffer(ptr);
    if (src == null) { ARBVertexBufferObject.glBufferDataARB(target, size, usage); return; }
    ByteBuffer view = src.duplicate().order(ByteOrder.nativeOrder());
    view.position(0); view.limit(Math.min(size, view.capacity()));
    ARBVertexBufferObject.glBufferDataARB(target, view, usage);
  }

  public static final void glBufferSubDataARBa(int target, int off, int size, long ptr) {
    ByteBuffer src = NativeHeap.lookupBuffer(ptr);
    if (src == null) return;
    ByteBuffer view = src.duplicate().order(ByteOrder.nativeOrder());
    view.position(0); view.limit(Math.min(size, view.capacity()));
    ARBVertexBufferObject.glBufferSubDataARB(target, off, view);
  }

  // glDrawElements with a long is overloaded between (a) VBO byte-offset when
  // an EBO is bound and (b) synthetic NativeHeap handle to a client-side
  // index array. LWJGL 2's (int,int,int,long) hard-fails with "Cannot use
  // offsets when EBO disabled" if no EBO is bound, so resolve the synthetic
  // handle first.
  public static final void glDrawElements(int mode, int count, int type, long ptr) {
    ByteBuffer src = NativeHeap.lookupBuffer(ptr);
    if (src == null) { GL11.glDrawElements(mode, count, type, ptr); return; }
    ByteBuffer dup = src.duplicate().order(ByteOrder.nativeOrder());
    dup.position(0);
    switch (type) {
      case GL11.GL_UNSIGNED_BYTE:  dup.limit(count);     GL11.glDrawElements(mode, dup); break;
      case GL11.GL_UNSIGNED_SHORT: dup.limit(count * 2); GL11.glDrawElements(mode, dup.asShortBuffer()); break;
      case GL11.GL_UNSIGNED_INT:   dup.limit(count * 4); GL11.glDrawElements(mode, dup.asIntBuffer()); break;
      default: GL11.glDrawElements(mode, count, type, ptr);
    }
  }

  public static final void glTexCoordPointer(int s, int t, int st, long p) { GL11.glTexCoordPointer(s, t, st, p); }
  public static final void glVertexPointer  (int s, int t, int st, long p) { GL11.glVertexPointer(s, t, st, p); }
  public static final void glNormalPointer  (int t, int st, long p)        { GL11.glNormalPointer(t, st, p); }
  public static final void glColorPointer   (int s, int t, int st, long p) { GL11.glColorPointer(s, t, st, p); }

  // ----- Fixed-function transforms -----

  public static final void glTranslatef(float x, float y, float z)         { GL11.glTranslatef(x, y, z); }
  public static final void glScalef    (float x, float y, float z)         { GL11.glScalef(x, y, z); }
  public static final void glRotatef   (float a, float x, float y, float z){ GL11.glRotatef(a, x, y, z); }
  public static final void glPushMatrix()                                   { GL11.glPushMatrix(); }
  public static final void glPopMatrix ()                                   { GL11.glPopMatrix(); }
  public static final void glLoadIdentity()                                 { GL11.glLoadIdentity(); }
  public static final void glMatrixMode(int m)                              { GL11.glMatrixMode(m); }
  public static final void glOrtho     (double l, double r, double b, double t, double n, double f) { GL11.glOrtho(l,r,b,t,n,f); }
  public static final void glFrustum   (double l, double r, double b, double t, double n, double f) { GL11.glFrustum(l,r,b,t,n,f); }
  public static final void glViewport  (int x, int y, int w, int h)        { GL11.glViewport(x, y, w, h); }
  public static final void glScissor   (int x, int y, int w, int h)        { GL11.glScissor(x, y, w, h); }

  public static final void glLoadMatrixf(float[] m, int off) { GL11.glLoadMatrix(slice(m, off)); }
  public static final void glMultMatrixf(float[] m, int off) { GL11.glMultMatrix(slice(m, off)); }

  // ----- Drawing primitives -----

  public static final void glBegin(int m)                                     { GL11.glBegin(m); }
  public static final void glEnd  ()                                          { GL11.glEnd(); }
  public static final void glDrawArrays(int m, int f, int c)                  { GL11.glDrawArrays(m, f, c); }
  public static final void glVertex2i(int x, int y)                           { GL11.glVertex2i(x, y); }
  public static final void glVertex2f(float x, float y)                       { GL11.glVertex2f(x, y); }
  public static final void glVertex3f(float x, float y, float z)              { GL11.glVertex3f(x, y, z); }
  public static final void glNormal3f(float x, float y, float z)              { GL11.glNormal3f(x, y, z); }
  // LWJGL 2 omits int texcoord overloads — dispatch through float.
  public static final void glTexCoord2i(int s, int t)                         { GL11.glTexCoord2f(s, t); }
  public static final void glTexCoord2f(float s, float t)                     { GL11.glTexCoord2f(s, t); }
  public static final void glTexCoord3i(int s, int t, int r)                  { GL11.glTexCoord3f(s, t, r); }
  public static final void glTexCoord3f(float s, float t, float r)            { GL11.glTexCoord3f(s, t, r); }
  public static final void glColor3f (float r, float g, float b)              { GL11.glColor3f(r, g, b); }
  public static final void glColor4f (float r, float g, float b, float a)     { GL11.glColor4f(r, g, b, a); }
  public static final void glColor3ub(byte r, byte g, byte b)                 { GL11.glColor3ub(r, g, b); }
  public static final void glColor4ub(byte r, byte g, byte b, byte a)         { GL11.glColor4ub(r, g, b, a); }
  public static final void glRasterPos2i(int x, int y)                        { GL11.glRasterPos2i(x, y); }
  public static final void glPointSize  (float s)                             { GL11.glPointSize(s); }
  public static final void glLineWidth  (float w)                             { GL11.glLineWidth(w); }
  public static final void glPolygonMode(int f, int m)                        { GL11.glPolygonMode(f, m); }
  public static final void glShadeModel (int m)                               { GL11.glShadeModel(m); }
  public static final void glCullFace   (int m)                               { GL11.glCullFace(m); }
  public static final void glHint       (int t, int m)                        { GL11.glHint(t, m); }
  public static final void glFlush      ()                                    { GL11.glFlush(); }
  public static final void glFinish     ()                                    { GL11.glFinish(); }
  public static final int  glGetError   ()                                    { return GL11.glGetError(); }
  public static final void glPushAttrib (int m)                               { GL11.glPushAttrib(m); }
  public static final void glPopAttrib  ()                                    { GL11.glPopAttrib(); }
  public static final void glClear      (int m)                               { GL11.glClear(m); }
  public static final void glClearColor (float r, float g, float b, float a)  { GL11.glClearColor(r, g, b, a); }
  public static final void glClearDepth (float d)                             { GL11.glClearDepth(d); }
  public static final void glDepthFunc  (int f)                               { GL11.glDepthFunc(f); }
  public static final void glDepthMask  (boolean m)                           { GL11.glDepthMask(m); }
  public static final void glColorMask  (boolean r, boolean g, boolean b, boolean a) { GL11.glColorMask(r, g, b, a); }
  public static final void glStencilFunc(int f, int r, int m)                 { GL11.glStencilFunc(f, r, m); }
  public static final void glStencilOp  (int s, int d, int p)                 { GL11.glStencilOp(s, d, p); }
  public static final void glAlphaFunc  (int f, float r)                      { GL11.glAlphaFunc(f, r); }
  public static final void glBlendFunc  (int s, int d)                        { GL11.glBlendFunc(s, d); }
  public static final void glEnable     (int c)                               { GL11.glEnable(c); }
  public static final void glDisable    (int c)                               { GL11.glDisable(c); }
  public static final void glEnableClientState (int c)                        { GL11.glEnableClientState(c); }
  public static final void glDisableClientState(int c)                        { GL11.glDisableClientState(c); }
  public static final void glReadBuffer (int b)                               { GL11.glReadBuffer(b); }
  public static final void glDrawBuffer (int b)                               { GL11.glDrawBuffer(b); }
  public static final void glPixelStorei(int n, int p)                        { GL11.glPixelStorei(n, p); }
  public static final void glPixelTransferf(int n, float p)                   { GL11.glPixelTransferf(n, p); }
  public static final void glPixelZoom  (float x, float y)                    { GL11.glPixelZoom(x, y); }
  public static final void glCopyPixels (int x, int y, int w, int h, int t)   { GL11.glCopyPixels(x, y, w, h, t); }

  public static final String glGetString(int n) { return GL11.glGetString(n); }

  // LWJGL 2's glGetFloat/glGetInteger require remaining()>=16 regardless of
  // how many values the pname produces. Pad to 16.
  public static final void glGetFloatv(int n, float[] arr, int off) {
    int req = arr.length - off;
    FloatBuffer buf = BufferUtils.createFloatBuffer(Math.max(req, 16));
    GL11.glGetFloat(n, buf);
    buf.get(arr, off, req);
  }
  public static final void glGetIntegerv(int n, int[] arr, int off) {
    int req = arr.length - off;
    IntBuffer buf = BufferUtils.createIntBuffer(Math.max(req, 16));
    GL11.glGetInteger(n, buf);
    buf.get(arr, off, req);
  }

  // ----- Display lists -----

  public static final int  glGenLists  (int n)             { return GL11.glGenLists(n); }
  public static final void glNewList   (int l, int m)      { GL11.glNewList(l, m); }
  public static final void glEndList   ()                  { GL11.glEndList(); }
  public static final void glCallList  (int l)             { GL11.glCallList(l); }
  public static final void glDeleteLists(int l, int r)     { GL11.glDeleteLists(l, r); }

  // ----- Lighting / material / fog -----

  public static final void glLightf      (int l, int p, float v)            { GL11.glLightf(l, p, v); }
  public static final void glLightfv     (int l, int p, float[] v, int o)   { GL11.glLight(l, p, slice(v, o)); }
  public static final void glLightModelfv(int p, float[] v, int o)          { GL11.glLightModel(p, slice(v, o)); }
  public static final void glMaterialfv  (int f, int p, float[] v, int o)   { GL11.glMaterial(f, p, slice(v, o)); }
  public static final void glColorMaterial(int f, int m)                    { GL11.glColorMaterial(f, m); }
  public static final void glFogi  (int p, int v)                           { GL11.glFogi(p, v); }
  public static final void glFogf  (int p, float v)                         { GL11.glFogf(p, v); }
  public static final void glFogfv (int p, float[] v, int o)                { GL11.glFog(p, slice(v, o)); }

  // ----- Textures -----

  public static final void glBindTexture(int t, int x) { GL11.glBindTexture(t, x); }
  public static final void glGenTextures(int n, int[] arr, int off) { genIds(n, arr, off, GL11::glGenTextures); }
  public static final void glDeleteTextures(int n, int[] arr, int off) {
    if (n > 0) GL11.glDeleteTextures(slice(arr, off, n));
  }
  public static final void glTexParameteri(int t, int p, int v)               { GL11.glTexParameteri(t, p, v); }
  public static final void glTexParameterf(int t, int p, float v)             { GL11.glTexParameterf(t, p, v); }
  public static final void glTexEnvi (int t, int p, int v)                    { GL11.glTexEnvi(t, p, v); }
  public static final void glTexEnvf (int t, int p, float v)                  { GL11.glTexEnvf(t, p, v); }
  public static final void glTexEnvfv(int t, int p, float[] v, int o)         { GL11.glTexEnv(t, p, slice(v, o)); }
  public static final void glTexGeni (int c, int p, int v)                    { GL11.glTexGeni(c, p, v); }
  public static final void glTexGenfv(int c, int p, float[] v, int o)         { GL11.glTexGen(c, p, slice(v, o)); }

  // glTexImageNd: null pixels = allocate-only — substitute an empty direct
  // buffer because LWJGL 2's long-overload throws "Cannot use offsets when
  // PBO disabled" when no PBO is bound.
  public static final void glTexImage1Dub(int t, int l, int i, int w, int b, int f, int y, byte[] px, int o) {
    if (px == null) GL11.glTexImage1D(t, l, i, w, b, f, y, BufferUtils.createByteBuffer(Math.max(w * 4, 4)));
    else            GL11.glTexImage1D(t, l, i, w, b, f, y, slice(px, o));
  }
  public static final void glTexImage2Df (int t, int l, int i, int w, int h, int b, int f, int y, float[] px, int o) {
    if (px == null) GL11.glTexImage2D(t, l, i, w, h, b, f, y, BufferUtils.createFloatBuffer(Math.max(w * h * 4, 4)));
    else            GL11.glTexImage2D(t, l, i, w, h, b, f, y, slice(px, o));
  }
  public static final void glTexImage2Di (int t, int l, int i, int w, int h, int b, int f, int y, int[] px, int o) {
    if (px == null) GL11.glTexImage2D(t, l, i, w, h, b, f, y, BufferUtils.createIntBuffer(Math.max(w * h, 4)));
    else            GL11.glTexImage2D(t, l, i, w, h, b, f, y, slice(px, o));
  }
  public static final void glTexImage2Dub(int t, int l, int i, int w, int h, int b, int f, int y, byte[] px, int o) {
    if (px == null) GL11.glTexImage2D(t, l, i, w, h, b, f, y, BufferUtils.createByteBuffer(Math.max(w * h * 4, 4)));
    else            GL11.glTexImage2D(t, l, i, w, h, b, f, y, slice(px, o));
  }
  public static final void glTexImage3Dub(int t, int l, int i, int w, int h, int d, int b, int f, int y, byte[] px, int o) {
    if (px == null) GL12.glTexImage3D(t, l, i, w, h, d, b, f, y, BufferUtils.createByteBuffer(Math.max(w * h * d * 4, 4)));
    else            GL12.glTexImage3D(t, l, i, w, h, d, b, f, y, slice(px, o));
  }

  public static final void glTexSubImage2Df (int t, int l, int xo, int yo, int w, int h, int f, int y, float[] px, int o) {
    if (px != null) GL11.glTexSubImage2D(t, l, xo, yo, w, h, f, y, slice(px, o));
  }
  public static final void glTexSubImage2Di (int t, int l, int xo, int yo, int w, int h, int f, int y, int[] px, int o) {
    if (px != null) GL11.glTexSubImage2D(t, l, xo, yo, w, h, f, y, slice(px, o));
  }
  public static final void glTexSubImage2Dub(int t, int l, int xo, int yo, int w, int h, int f, int y, byte[] px, int o) {
    if (px != null) GL11.glTexSubImage2D(t, l, xo, yo, w, h, f, y, slice(px, o));
  }

  public static final void glCopyTexImage2D   (int t, int l, int i, int x, int y, int w, int h, int b)                  { GL11.glCopyTexImage2D(t, l, i, x, y, w, h, b); }
  public static final void glCopyTexSubImage2D(int t, int l, int xo, int yo, int x, int y, int w, int h)                { GL11.glCopyTexSubImage2D(t, l, xo, yo, x, y, w, h); }
  public static final void glCopyTexSubImage3D(int t, int l, int xo, int yo, int zo, int x, int y, int w, int h)        { GL12.glCopyTexSubImage3D(t, l, xo, yo, zo, x, y, w, h); }

  public static final void glGetTexImageub(int t, int l, int f, int y, byte[] arr, int off) {
    int len = arr.length - off; if (len <= 0) return;
    ByteBuffer buf = BufferUtils.createByteBuffer(len);
    GL11.glGetTexImage(t, l, f, y, buf);
    buf.get(arr, off, len);
  }
  public static final void glGetTexImagei(int t, int l, int f, int y, int[] arr, int off) {
    int len = arr.length - off;
    IntBuffer buf = BufferUtils.createIntBuffer(len);
    GL11.glGetTexImage(t, l, f, y, buf);
    buf.get(arr, off, len);
  }

  public static final void glReadPixelsi(int x, int y, int w, int h, int f, int t, int[] arr, int off) {
    int len = arr.length - off;
    IntBuffer buf = BufferUtils.createIntBuffer(len);
    GL11.glReadPixels(x, y, w, h, f, t, buf);
    buf.get(arr, off, len);
  }
  public static final void glReadPixelsub(int x, int y, int w, int h, int f, int t, byte[] arr, int off) {
    int len = arr.length - off; if (len <= 0) return;
    ByteBuffer buf = BufferUtils.createByteBuffer(len);
    GL11.glReadPixels(x, y, w, h, f, t, buf);
    buf.get(arr, off, len);
  }
  public static final void glDrawPixelsi (int w, int h, int f, int t, int[] arr, int off)  { GL11.glDrawPixels(w, h, f, t, slice(arr, off)); }
  public static final void glDrawPixelsub(int w, int h, int f, int t, byte[] arr, int off) { GL11.glDrawPixels(w, h, f, t, slice(arr, off)); }

  // ----- Multitexture (GL13 has only f/d variants — dispatch i through f) -----

  public static final void glActiveTexture       (int t)                            { GL13.glActiveTexture(t); }
  public static final void glClientActiveTexture (int t)                            { GL13.glClientActiveTexture(t); }
  public static final void glMultiTexCoord2f     (int t, float s, float r)          { GL13.glMultiTexCoord2f(t, s, r); }
  public static final void glMultiTexCoord2i     (int t, int s, int r)              { GL13.glMultiTexCoord2f(t, s, r); }
  public static final void glMultiTexCoord3i     (int t, int s, int r, int q)       { GL13.glMultiTexCoord3f(t, s, r, q); }

  // ----- ARB Vertex Buffer Object (array variants alongside the long-pointer ones above) -----

  public static final void glBindBufferARB(int t, int b) { ARBBufferObject.glBindBufferARB(t, b); }
  public static final void glGenBuffersARB(int n, int[] arr, int off) { genIds(n, arr, off, ARBBufferObject::glGenBuffersARB); }
  public static final void glDeleteBuffersARB(int n, int[] arr, int off) {
    if (n > 0) ARBBufferObject.glDeleteBuffersARB(slice(arr, off, n));
  }
  public static final void glBufferDataARBub(int t, int s, byte[] data, int off, int u) {
    if (data == null) ARBBufferObject.glBufferDataARB(t, s, u);
    else              ARBBufferObject.glBufferDataARB(t, slice(data, off, s), u);
  }
  // Upload exactly `s` bytes — the original shim respects the explicit size argument.
  public static final void glBufferSubDataARBub(int t, int o, int s, byte[] data, int off) {
    if (data != null && s > 0) ARBBufferObject.glBufferSubDataARB(t, o, slice(data, off, s));
  }

  // ----- ARB shader objects: native API uses long for handles; LWJGL 2 uses int — narrow at the boundary -----

  public static final long glCreateProgramObjectARB()              { return ARBShaderObjects.glCreateProgramObjectARB(); }
  public static final long glCreateShaderObjectARB(int t)          { return ARBShaderObjects.glCreateShaderObjectARB(t); }
  public static final void glDeleteObjectARB     (long h)          { ARBShaderObjects.glDeleteObjectARB((int) h); }
  public static final void glAttachObjectARB     (long p, long s)  { ARBShaderObjects.glAttachObjectARB((int) p, (int) s); }
  public static final void glDetachObjectARB     (long p, long s)  { ARBShaderObjects.glDetachObjectARB((int) p, (int) s); }
  public static final void glCompileShaderARB    (long s)          { ARBShaderObjects.glCompileShaderARB((int) s); }
  public static final void glLinkProgramARB      (long p)          { ARBShaderObjects.glLinkProgramARB((int) p); }
  public static final void glUseProgramObjectARB (long p)          { ARBShaderObjects.glUseProgramObjectARB((int) p); }
  public static final void glShaderSourceARB     (long s, String src) { ARBShaderObjects.glShaderSourceARB((int) s, src); }
  public static final void glShaderSourceRawARB  (long s, byte[] src) { ARBShaderObjects.glShaderSourceARB((int) s, slice(src, 0)); }
  public static final int  glGetUniformLocationARB(long p, String n)  { return ARBShaderObjects.glGetUniformLocationARB((int) p, n); }

  public static final void glUniform1iARB(int l, int v)                                    { ARBShaderObjects.glUniform1iARB(l, v); }
  public static final void glUniform1fARB(int l, float v)                                  { ARBShaderObjects.glUniform1fARB(l, v); }
  public static final void glUniform2fARB(int l, float a, float b)                         { ARBShaderObjects.glUniform2fARB(l, a, b); }
  public static final void glUniform3fARB(int l, float a, float b, float c)                { ARBShaderObjects.glUniform3fARB(l, a, b, c); }
  public static final void glUniform4fARB(int l, float a, float b, float c, float d)       { ARBShaderObjects.glUniform4fARB(l, a, b, c, d); }

  public static final void glUniformMatrix2fvARB(int l, int c, boolean tr, float[] v, int o) { ARBShaderObjects.glUniformMatrix2ARB(l, tr, slice(v, o)); }
  public static final void glUniformMatrix3fvARB(int l, int c, boolean tr, float[] v, int o) { ARBShaderObjects.glUniformMatrix3ARB(l, tr, slice(v, o)); }
  public static final void glUniformMatrix4fvARB(int l, int c, boolean tr, float[] v, int o) { ARBShaderObjects.glUniformMatrix4ARB(l, tr, slice(v, o)); }

  public static final void glGetObjectParameterivARB(long h, int p, int[] arr, int off) {
    int len = arr.length - off;
    IntBuffer buf = BufferUtils.createIntBuffer(len);
    ARBShaderObjects.glGetObjectParameterARB((int) h, p, buf);
    buf.get(arr, off, len);
  }
  public static final void glGetInfoLogARB(long h, int max, int[] lenArr, int lenOff, byte[] log, int logOff) {
    int logLen = log.length - logOff, lenLen = lenArr.length - lenOff;
    IntBuffer  lenBuf = BufferUtils.createIntBuffer(lenLen);
    ByteBuffer logBuf = BufferUtils.createByteBuffer(logLen);
    ARBShaderObjects.glGetInfoLogARB((int) h, lenBuf, logBuf);
    for (int i = 0; i < lenLen; i++) lenArr[lenOff + i] = lenBuf.get(i);
    logBuf.get(log, logOff, logLen);
  }

  // ----- ARB programs (assembly programs live on ARBProgram superclass) -----

  public static final int  glGenProgramARB()                           { return ARBProgram.glGenProgramsARB(); }
  public static final void glDeleteProgramARB(int p)                   { ARBProgram.glDeleteProgramsARB(p); }
  public static final void glBindProgramARB  (int t, int p)            { ARBProgram.glBindProgramARB(t, p); }
  public static final void glProgramStringARB(int t, int f, String src){ ARBProgram.glProgramStringARB(t, f, src); }
  public static final void glProgramRawARB   (int t, int f, byte[] src){ ARBProgram.glProgramStringARB(t, f, slice(src, 0)); }
  public static final void glProgramLocalParameter4fARB (int t, int i, float a, float b, float c, float d) {
    ARBProgram.glProgramLocalParameter4fARB(t, i, a, b, c, d);
  }
  public static final void glProgramLocalParameter4fvARB(int t, int i, float[] v, int o) {
    ARBProgram.glProgramLocalParameter4ARB(t, i, slice(v, o));
  }
  public static final void glGetProgramivARB(int t, int p, int[] arr, int off) {
    int len = arr.length - off;
    IntBuffer buf = BufferUtils.createIntBuffer(len);
    ARBProgram.glGetProgramARB(t, p, buf);
    buf.get(arr, off, len);
  }

  // ----- ARB draw buffers (multiple render targets) -----

  public static final void glDrawBuffersARB(int n, int[] arr, int off) {
    if (n > 0) ARBDrawBuffers.glDrawBuffersARB(slice(arr, off, n));
  }

  // ----- EXT framebuffer object / multisample / blit -----

  public static final void glBindFramebufferEXT (int t, int f)              { EXTFramebufferObject.glBindFramebufferEXT(t, f); }
  public static final void glBindRenderbufferEXT(int t, int r)              { EXTFramebufferObject.glBindRenderbufferEXT(t, r); }
  public static final void glGenFramebuffersEXT (int n, int[] arr, int off) { genIds(n, arr, off, EXTFramebufferObject::glGenFramebuffersEXT); }
  public static final void glDeleteFramebuffersEXT(int n, int[] arr, int off) {
    if (n > 0) EXTFramebufferObject.glDeleteFramebuffersEXT(slice(arr, off, n));
  }
  public static final void glGenRenderbuffersEXT(int n, int[] arr, int off) { genIds(n, arr, off, EXTFramebufferObject::glGenRenderbuffersEXT); }
  public static final void glDeleteRenderbuffersEXT(int n, int[] arr, int off) {
    if (n > 0) EXTFramebufferObject.glDeleteRenderbuffersEXT(slice(arr, off, n));
  }
  public static final void glRenderbufferStorageEXT           (int t, int f, int w, int h)                 { EXTFramebufferObject.glRenderbufferStorageEXT(t, f, w, h); }
  public static final void glRenderbufferStorageMultisampleEXT(int t, int s, int f, int w, int h)          { EXTFramebufferMultisample.glRenderbufferStorageMultisampleEXT(t, s, f, w, h); }
  public static final void glFramebufferTexture2DEXT          (int t, int a, int x, int tx, int l)         { EXTFramebufferObject.glFramebufferTexture2DEXT(t, a, x, tx, l); }
  public static final void glFramebufferTexture3DEXT          (int t, int a, int x, int tx, int l, int z)  { EXTFramebufferObject.glFramebufferTexture3DEXT(t, a, x, tx, l, z); }
  public static final void glFramebufferRenderbufferEXT       (int t, int a, int rt, int r)                { EXTFramebufferObject.glFramebufferRenderbufferEXT(t, a, rt, r); }
  public static final int  glCheckFramebufferStatusEXT        (int t)                                       { return EXTFramebufferObject.glCheckFramebufferStatusEXT(t); }
  public static final void glGenerateMipmapEXT                (int t)                                       { EXTFramebufferObject.glGenerateMipmapEXT(t); }
  public static final void glBlitFramebufferEXT(int sx0, int sy0, int sx1, int sy1, int dx0, int dy0, int dx1, int dy1, int m, int f) {
    EXTFramebufferBlit.glBlitFramebufferEXT(sx0, sy0, sx1, sy1, dx0, dy0, dx1, dy1, m, f);
  }
}
