/*
 * Pure-Java reimplementation of jaggl.OpenGL — a thin LWJGL 2 facade.
 *
 * Targeted at LWJGL 2.9.3 because CheerpJ (JVM-in-WASM) has a WebGL emulation
 * layer for LWJGL 2's JNI surface but not for LWJGL 3. The obfuscated client
 * links by symbol at runtime, so every public/static/final/synchronized
 * modifier and method signature here must match the original native shim
 * bit-exactly.
 *
 * Lifecycle: org.lwjgl.opengl.Display.setParent(Canvas) reparents the GL
 * context to the AWT canvas the obfuscated client passes in via init().
 * Display owns the GL context for the JVM, so a single OpenGL instance is
 * effectively the GL context handle. The synthetic "peer" long stays
 * non-zero while the context is live so the obfuscated client's null checks
 * pass.
 */
package jaggl;

import java.awt.Canvas;
import java.lang.reflect.InvocationTargetException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.Map;

import javax.swing.SwingUtilities;

import org.lwjgl.BufferUtils;
import org.lwjgl.LWJGLException;
import org.lwjgl.opengl.ARBBufferObject;
import org.lwjgl.opengl.ARBDrawBuffers;
import org.lwjgl.opengl.ARBProgram;
import org.lwjgl.opengl.ARBShaderObjects;
import org.lwjgl.opengl.ARBVertexBufferObject;
import org.lwjgl.opengl.ARBVertexProgram;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.DisplayMode;
import org.lwjgl.opengl.EXTFramebufferBlit;
import org.lwjgl.opengl.EXTFramebufferMultisample;
import org.lwjgl.opengl.EXTFramebufferObject;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.PixelFormat;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import jaclib.memory.heap.NativeHeap;

public class OpenGL {
  static {
    // LWJGL 2's org.lwjgl.Sys.<clinit> calls System.loadLibrary("lwjgl"|"lwjgl64"),
    // which only checks java.library.path — fat-jar bundled natives are invisible
    // to it. Extract the per-platform natives we ship at jar root into a temp dir
    // and point org.lwjgl.librarypath at it BEFORE any LWJGL class is touched.
    extractLwjglNatives();
  }

  private static void extractLwjglNatives() {
    try {
      java.io.File tmp = new java.io.File(System.getProperty("java.io.tmpdir"),
          "void-client-lwjgl-" + System.getProperty("user.name", "anon"));
      tmp.mkdirs();
      String os = System.getProperty("os.name", "").toLowerCase();
      String arch = System.getProperty("os.arch", "").toLowerCase();
      boolean is64 = arch.contains("64");
      String[] names;
      if (os.contains("win")) {
        names = new String[]{"lwjgl.dll", "lwjgl64.dll", "OpenAL32.dll", "OpenAL64.dll"};
      } else if (os.contains("mac") || os.contains("darwin")) {
        names = new String[]{"liblwjgl.dylib", "openal.dylib"};
      } else {
        names = is64
            ? new String[]{"liblwjgl64.so", "libopenal64.so"}
            : new String[]{"liblwjgl.so", "libopenal.so"};
      }
      ClassLoader cl = OpenGL.class.getClassLoader();
      for (String name : names) {
        java.io.InputStream in = cl.getResourceAsStream(name);
        if (in == null) continue;
        java.io.File out = new java.io.File(tmp, name);
        java.io.OutputStream os_ = new java.io.FileOutputStream(out);
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) os_.write(buf, 0, n);
        os_.close();
        in.close();
      }
      System.setProperty("org.lwjgl.librarypath", tmp.getAbsolutePath());
    } catch (Throwable t) {
      // Fall through: if extraction fails, LWJGL's loader will still try
      // java.library.path and surface its own UnsatisfiedLinkError.
    }
  }

  private Thread a;
  private static Hashtable b = new Hashtable();
  private Hashtable c;
  long peer;

  // Per-instance GL surface bookkeeping. LWJGL 2's Display owns the GL context
  // for the entire JVM; we keep the canvas reference to detect re-init and to
  // unwind setParent on release.
  private Canvas surface;
  private boolean displayCreated;
  // Background thread that polls LWJGL Mouse / Keyboard and re-fires events
  // back to the AWT Canvas as java.awt.event.{Mouse,Key}Event so the obfuscated
  // client's KeyListener / MouseListener / MouseMotionListener attachments on
  // the original canvas keep firing. Display.setParent reparents the heavy-
  // weight peer and silently steals AWT events from the parent — without this
  // pump the input loop in Applet_Sub1 sees no input and the game freezes.
  private Thread inputPump;
  private volatile boolean inputPumpRunning;

  // Cache of buffers returned by glMapBufferARB so glUnmapBufferARB can locate
  // them. The native shim relied on the GL driver tracking the mapping per-target;
  // we do it here.
  private static final Map<Integer, ByteBuffer> mappedBuffers = new HashMap<Integer, ByteBuffer>();

  public final synchronized boolean a() {
    if (this.a != Thread.currentThread()) {
      return false;
    }
    this.detachPeer();
    b.remove(this.a);
    this.a = null;
    return true;
  }

  public final synchronized boolean b() {
    Thread thread = Thread.currentThread();
    if (this.attachPeer()) {
      OpenGL openGL = (OpenGL) b.put(thread, this);
      if (openGL != null) {
        openGL.a = null;
      }
      this.a = thread;
      return true;
    }
    return false;
  }

  public final boolean a(String string) {
    if (this.c == null) {
      int n;
      this.c = new Hashtable();
      String string2 = OpenGL.glGetString(7939);
      int n2 = 0;
      while ((n = string2.indexOf(32, n2)) != -1) {
        String string3 = string2.substring(n2, n).trim();
        if (~string3.length() != -1) {
          this.c.put(string3, string3);
        }
        n2 = n + 1;
      }
      String string4 = string2.substring(n2).trim();
      if (string4.length() != 0) {
        this.c.put(string4, string4);
      }
    }
    return this.c.containsKey(string);
  }

  // --- Lifecycle: bridge to LWJGL 2's Display.setParent(Canvas) (GLX/WGL/NSGL underneath). ---

  // Display.setParent must run on the EDT because it touches AWT internals;
  // the obfuscated client's first init() call comes from a non-EDT thread.
  private static void runOnEDT(Runnable r) throws Exception {
    if (SwingUtilities.isEventDispatchThread()) {
      r.run();
    } else {
      SwingUtilities.invokeAndWait(r);
    }
  }

  public final long init(Canvas var1, int var2, int var3, int var4, int var5, int var6, int var7) {
    if (var1 == null) throw new IllegalArgumentException("init: surface canvas is null");
    if (this.displayCreated) throw new IllegalStateException("init: GL context already created on this OpenGL instance");
    final Canvas canvas = var1;
    final PixelFormat fmt = new PixelFormat(
      var4 >= 24 ? var4 : 0,
      var4 >= 32 ? 8 : 0,
      var5 > 0 ? var5 : 0,
      var6 > 0 ? var6 : 0,
      0
    );
    // Earlier revisions called Display.setParent(canvas) to embed the GL context
    // into the obfuscated client's AWT canvas. On JDK 21+ this is broken:
    // Component.getPeer() and the AWT peer-reparenting model setParent depends on
    // were removed in JDK 9, so the embedded HWND ends up blocking the parent
    // JFrame's OS message pump entirely — the title bar stops repainting, alt-tab
    // stops working, and the EDT freezes waiting for messages the LWJGL child
    // HWND has already swallowed. Drop the embed model: LWJGL gets its own
    // top-level window; the input pump bridges Mouse/Keyboard polls back to the
    // supplied AWT canvas so the obfuscated client's listeners still fire; the
    // Loader's JFrame hides itself when it detects Display is created (see
    // Loader.java). CheerpJ ignores all of this — it intercepts at the JNI
    // boundary and renders inline regardless.
    try {
      // canvas.getWidth/getHeight return 0 if the canvas hasn't been laid out
      // yet (Loader hasn't packed the JFrame by the time the obfuscated client
      // calls OpenGL.init).  Fall back to the canvas's preferred size, which
      // Loader.openFrame sets via setPreferredSize(Dimension(765, 503)) — that
      // matches the obfuscated client's expected drawable area.  Without this
      // the LWJGL window opens at LWJGL's default size and the game renders
      // a 765x503 patch in the bottom-left of a much larger window (OpenGL
      // origin = bottom-left).
      int width = canvas.getWidth();
      int height = canvas.getHeight();
      if (width <= 0 || height <= 0) {
        java.awt.Dimension pref = canvas.getPreferredSize();
        if (pref != null && pref.width > 0 && pref.height > 0) {
          width = pref.width;
          height = pref.height;
        } else {
          width = 765;
          height = 503;
        }
      }
      Display.setDisplayMode(new DisplayMode(width, height));
      Display.setTitle("Void Client");
      // Resizable so the user can drag / fullscreen the LWJGL window. The
      // obfuscated client's render area stays at its fixed 765x503 viewport
      // (driven by static int fields Class321.anInt4017 /
      // Class348_Sub42_Sub8_Sub2.anInt10432 that we don't have a clean way
      // to update), so empty area outside that viewport gets a solid black
      // fill from attachPeer's per-frame clear instead of flickering
      // back-buffer garbage.
      Display.setResizable(true);
      Display.create(fmt);
      Display.releaseContext();
    } catch (LWJGLException e) {
      throw new RuntimeException("init: Display.create failed", e);
    } catch (Exception e) {
      throw new RuntimeException("init: failed to create GL context", e);
    }
    this.surface = canvas;
    this.displayCreated = true;
    // Synthetic non-zero peer satisfies the obfuscated client's null checks.
    this.peer = 1L;
    startInputPump(canvas);
    return this.peer;
  }

  // --- Input bridge: LWJGL Mouse/Keyboard polling -> AWT events on the canvas ---

  private void startInputPump(final Canvas canvas) {
    try {
      Mouse.create();
      Keyboard.create();
    } catch (LWJGLException e) {
      return; // input bridge unavailable; let the renderer continue without it
    }
    this.inputPumpRunning = true;
    this.inputPump = new Thread(new Runnable() {
      private int lastMouseX = -1, lastMouseY = -1;
      private int buttonsDown;
      public void run() {
        int lastW = -1, lastH = -1;
        while (inputPumpRunning) {
          try {
            if (Display.isCloseRequested()) {
              System.exit(0);
            }
            // Forward Display resize to the AWT canvas: setSize + dispatch a
            // COMPONENT_RESIZED event so any obfuscated-client listener
            // (Applet_Sub1, Class348_Sub*) and the per-frame viewport reader
            // (Class321/Class348_Sub42_Sub8_Sub2) pick up the new dimensions.
            int dw = Display.getWidth(), dh = Display.getHeight();
            if (dw > 0 && dh > 0 && (dw != lastW || dh != lastH)) {
              lastW = dw;
              lastH = dh;
              final int fw = dw, fh = dh;
              // Drive the obfuscated client's static viewport ints directly:
              //   Class92.anInt1524    holds the canvas width  (default 765)
              //   ha_Sub2.anInt7666    holds the canvas height (default 503)
              // Class215 / Class286_Sub5 / Class367_Sub11 read these every
              // frame and propagate them into Class321.anInt4017 /
              // Class348_Sub42_Sub8_Sub2.anInt10432 plus glViewport. Reflect
              // because nativeport doesn't reference obfuscated classes by
              // name (their compile order is client -> nativeport, not the
              // reverse), so direct access would create a circular dep.
              setObfuscatedSize(fw, fh);
              javax.swing.SwingUtilities.invokeLater(new Runnable() {
                public void run() {
                  canvas.setSize(fw, fh);
                  canvas.setPreferredSize(new java.awt.Dimension(fw, fh));
                  java.awt.event.ComponentEvent ev = new java.awt.event.ComponentEvent(
                      canvas, java.awt.event.ComponentEvent.COMPONENT_RESIZED);
                  for (java.awt.event.ComponentListener l : canvas.getComponentListeners()) {
                    l.componentResized(ev);
                  }
                }
              });
            }
            while (Mouse.next()) dispatchMouse(canvas);
            while (Keyboard.next()) dispatchKey(canvas);
            Thread.sleep(5);
          } catch (InterruptedException ie) {
            return;
          } catch (Throwable t) {
            /* never let the pump die from a transient AWT exception */
          }
        }
      }
      // Direct-invoke listener bypass: AWT's EventQueue.postEvent silently drops
      // KeyEvents whose target component isn't focus-owner / isn't showing — and
      // Canvas_Sub1 is hidden because the JFrame is hidden. Fetch the registered
      // listener arrays at dispatch time and call them directly so the obfuscated
      // client's handlers (Class346_Sub1 KeyListener, Class373_Sub1/2 Mouse
      // listeners) fire regardless of focus / visibility state.
      private void dispatchMouse(Canvas c) {
        int x = Mouse.getEventX();
        int y = c.getHeight() - Mouse.getEventY() - 1;
        int btn = Mouse.getEventButton();
        boolean state = Mouse.getEventButtonState();
        long when = System.currentTimeMillis();
        int awtBtn = btn == 0 ? java.awt.event.MouseEvent.BUTTON1
                   : btn == 1 ? java.awt.event.MouseEvent.BUTTON3
                   : btn == 2 ? java.awt.event.MouseEvent.BUTTON2
                   : 0;
        int mods = 0;
        if ((buttonsDown & 1) != 0) mods |= java.awt.event.InputEvent.BUTTON1_DOWN_MASK;
        if ((buttonsDown & 2) != 0) mods |= java.awt.event.InputEvent.BUTTON3_DOWN_MASK;
        if ((buttonsDown & 4) != 0) mods |= java.awt.event.InputEvent.BUTTON2_DOWN_MASK;
        int dwheel = Mouse.getEventDWheel();
        if (btn >= 0) {
          int id = state ? java.awt.event.MouseEvent.MOUSE_PRESSED : java.awt.event.MouseEvent.MOUSE_RELEASED;
          if (state) buttonsDown |= (1 << btn);
          else       buttonsDown &= ~(1 << btn);
          java.awt.event.MouseEvent ev = new java.awt.event.MouseEvent(c, id, when, mods, x, y, 1, false, awtBtn);
          fireMouse(c, ev);
          if (!state) {
            fireMouse(c, new java.awt.event.MouseEvent(c, java.awt.event.MouseEvent.MOUSE_CLICKED, when, mods, x, y, 1, false, awtBtn));
          }
        } else if (x != lastMouseX || y != lastMouseY) {
          int id = buttonsDown != 0 ? java.awt.event.MouseEvent.MOUSE_DRAGGED : java.awt.event.MouseEvent.MOUSE_MOVED;
          fireMouseMotion(c, new java.awt.event.MouseEvent(c, id, when, mods, x, y, 0, false));
          lastMouseX = x;
          lastMouseY = y;
        }
        if (dwheel != 0) {
          java.awt.event.MouseWheelEvent we = new java.awt.event.MouseWheelEvent(c, java.awt.event.MouseWheelEvent.MOUSE_WHEEL, when, mods, x, y, 0, false,
              java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL, Math.abs(dwheel / 120), dwheel < 0 ? 1 : -1);
          for (java.awt.event.MouseWheelListener l : c.getMouseWheelListeners()) {
            l.mouseWheelMoved(we);
          }
        }
      }
      private void fireMouse(Canvas c, java.awt.event.MouseEvent ev) {
        for (java.awt.event.MouseListener l : c.getMouseListeners()) {
          switch (ev.getID()) {
            case java.awt.event.MouseEvent.MOUSE_PRESSED: l.mousePressed(ev); break;
            case java.awt.event.MouseEvent.MOUSE_RELEASED: l.mouseReleased(ev); break;
            case java.awt.event.MouseEvent.MOUSE_CLICKED: l.mouseClicked(ev); break;
            case java.awt.event.MouseEvent.MOUSE_ENTERED: l.mouseEntered(ev); break;
            case java.awt.event.MouseEvent.MOUSE_EXITED: l.mouseExited(ev); break;
            default: break;
          }
        }
      }
      private void fireMouseMotion(Canvas c, java.awt.event.MouseEvent ev) {
        for (java.awt.event.MouseMotionListener l : c.getMouseMotionListeners()) {
          if (ev.getID() == java.awt.event.MouseEvent.MOUSE_DRAGGED) l.mouseDragged(ev);
          else l.mouseMoved(ev);
        }
      }
      private void dispatchKey(Canvas c) {
        int lwjglKey = Keyboard.getEventKey();
        boolean state = Keyboard.getEventKeyState();
        char ch = Keyboard.getEventCharacter();
        long when = System.currentTimeMillis();
        int awtKey = lwjglKeyToAwt(lwjglKey);
        java.awt.event.KeyEvent ev = new java.awt.event.KeyEvent(c,
            state ? java.awt.event.KeyEvent.KEY_PRESSED : java.awt.event.KeyEvent.KEY_RELEASED,
            when, 0, awtKey,
            ch == 0 ? java.awt.event.KeyEvent.CHAR_UNDEFINED : ch);
        for (java.awt.event.KeyListener l : c.getKeyListeners()) {
          if (state) l.keyPressed(ev); else l.keyReleased(ev);
        }
        if (state && ch != 0) {
          java.awt.event.KeyEvent typed = new java.awt.event.KeyEvent(c, java.awt.event.KeyEvent.KEY_TYPED, when, 0,
              java.awt.event.KeyEvent.VK_UNDEFINED, ch);
          for (java.awt.event.KeyListener l : c.getKeyListeners()) {
            l.keyTyped(typed);
          }
        }
      }
    }, "void-client-input-pump");
    this.inputPump.setDaemon(true);
    this.inputPump.start();
  }

  // Reflect into the obfuscated client's static width/height fields. Cached on
  // first lookup so the resize tick is one volatile read + two field sets.
  private static java.lang.reflect.Field obfWidthField;
  private static java.lang.reflect.Field obfHeightField;
  private static boolean obfFieldsResolved;
  private static void setObfuscatedSize(int w, int h) {
    if (!obfFieldsResolved) {
      try {
        obfWidthField = Class.forName("Class92").getDeclaredField("anInt1524");
        obfHeightField = Class.forName("ha_Sub2").getDeclaredField("anInt7666");
        obfWidthField.setAccessible(true);
        obfHeightField.setAccessible(true);
      } catch (Throwable t) {
        // Unobfuscated names aren't present (CheerpJ test harness?) — silently skip.
      }
      obfFieldsResolved = true;
    }
    try {
      if (obfWidthField != null) obfWidthField.setInt(null, w);
      if (obfHeightField != null) obfHeightField.setInt(null, h);
    } catch (Throwable t) {
      /* swallow — resize sync is best-effort */
    }
  }

  private void stopInputPump() {
    this.inputPumpRunning = false;
    if (this.inputPump != null) {
      this.inputPump.interrupt();
      this.inputPump = null;
    }
    try { if (Mouse.isCreated()) Mouse.destroy(); } catch (Throwable ignored) {}
    try { if (Keyboard.isCreated()) Keyboard.destroy(); } catch (Throwable ignored) {}
  }

  // Best-effort mapping from a small subset of LWJGL key codes to AWT VK_* values.
  // The obfuscated client only checks the common keys (movement, function keys,
  // chat input); covering everything LWJGL exposes is unnecessary.
  private static int lwjglKeyToAwt(int k) {
    switch (k) {
      case Keyboard.KEY_RETURN: return java.awt.event.KeyEvent.VK_ENTER;
      case Keyboard.KEY_ESCAPE: return java.awt.event.KeyEvent.VK_ESCAPE;
      case Keyboard.KEY_BACK: return java.awt.event.KeyEvent.VK_BACK_SPACE;
      case Keyboard.KEY_TAB: return java.awt.event.KeyEvent.VK_TAB;
      case Keyboard.KEY_SPACE: return java.awt.event.KeyEvent.VK_SPACE;
      case Keyboard.KEY_LSHIFT: case Keyboard.KEY_RSHIFT: return java.awt.event.KeyEvent.VK_SHIFT;
      case Keyboard.KEY_LCONTROL: case Keyboard.KEY_RCONTROL: return java.awt.event.KeyEvent.VK_CONTROL;
      case Keyboard.KEY_LMENU: case Keyboard.KEY_RMENU: return java.awt.event.KeyEvent.VK_ALT;
      case Keyboard.KEY_UP: return java.awt.event.KeyEvent.VK_UP;
      case Keyboard.KEY_DOWN: return java.awt.event.KeyEvent.VK_DOWN;
      case Keyboard.KEY_LEFT: return java.awt.event.KeyEvent.VK_LEFT;
      case Keyboard.KEY_RIGHT: return java.awt.event.KeyEvent.VK_RIGHT;
      case Keyboard.KEY_HOME: return java.awt.event.KeyEvent.VK_HOME;
      case Keyboard.KEY_END: return java.awt.event.KeyEvent.VK_END;
      case Keyboard.KEY_PRIOR: return java.awt.event.KeyEvent.VK_PAGE_UP;
      case Keyboard.KEY_NEXT: return java.awt.event.KeyEvent.VK_PAGE_DOWN;
      case Keyboard.KEY_DELETE: return java.awt.event.KeyEvent.VK_DELETE;
      case Keyboard.KEY_INSERT: return java.awt.event.KeyEvent.VK_INSERT;
      case Keyboard.KEY_F1: return java.awt.event.KeyEvent.VK_F1;
      case Keyboard.KEY_F2: return java.awt.event.KeyEvent.VK_F2;
      case Keyboard.KEY_F3: return java.awt.event.KeyEvent.VK_F3;
      case Keyboard.KEY_F4: return java.awt.event.KeyEvent.VK_F4;
      case Keyboard.KEY_F5: return java.awt.event.KeyEvent.VK_F5;
      case Keyboard.KEY_F6: return java.awt.event.KeyEvent.VK_F6;
      case Keyboard.KEY_F7: return java.awt.event.KeyEvent.VK_F7;
      case Keyboard.KEY_F8: return java.awt.event.KeyEvent.VK_F8;
      case Keyboard.KEY_F9: return java.awt.event.KeyEvent.VK_F9;
      case Keyboard.KEY_F10: return java.awt.event.KeyEvent.VK_F10;
      case Keyboard.KEY_F11: return java.awt.event.KeyEvent.VK_F11;
      case Keyboard.KEY_F12: return java.awt.event.KeyEvent.VK_F12;
      default:
        // LWJGL letter / digit codes are USB-HID-derived; the AWT VK_* codes
        // for ASCII letters/digits coincide with the uppercase character.
        char ch = Keyboard.getKeyName(k).length() == 1 ? Keyboard.getKeyName(k).charAt(0) : 0;
        if (ch >= 'A' && ch <= 'Z') return ch;
        if (ch >= '0' && ch <= '9') return ch;
        return java.awt.event.KeyEvent.VK_UNDEFINED;
    }
  }

  public final boolean setSurface(long var1) {
    // Re-bind context to current thread. LWJGL 2's Display tracks the active
    // thread internally; makeCurrent re-targets if needed.
    if (!this.displayCreated) return false;
    try {
      Display.makeCurrent();
      return true;
    } catch (LWJGLException e) {
      return false;
    }
  }

  private final boolean attachPeer() {
    boolean ok = setSurface(this.peer);
    if (ok) {
      // Clear the entire framebuffer at frame-start so the area outside the
      // obfuscated client's fixed-size game viewport (typically 765x503) stays
      // a solid colour instead of flickering with stale back-buffer data left
      // over from prior frames. The game will overwrite its own viewport
      // immediately afterwards via its own glClear/glViewport pair, so this is
      // strictly additive — no fight between us and the renderer.
      int dw = Display.getWidth(), dh = Display.getHeight();
      if (dw > 0 && dh > 0) {
        // No need to save / restore old viewport: the obfuscated client
        // re-issues glViewport unconditionally inside ha_Sub2's per-frame
        // setup right after this hook returns, so our viewport change is
        // overwritten before any draw call sees it.
        GL11.glViewport(0, 0, dw, dh);
        GL11.glClearColor(0f, 0f, 0f, 1f);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
      }
    }
    return ok;
  }

  private final void detachPeer() {
    if (!this.displayCreated) return;
    try { Display.releaseContext(); } catch (LWJGLException ignored) {}
  }

  public final void swapBuffers() {
    if (!this.displayCreated) return;
    // LWJGL 2's Display.update() = processMessages() + swapBuffers() + pollDevices().
    // We need processMessages() on every frame: without it the OS marks the window
    // 'Not Responding' (Windows queues WM_PAINT/WM_SETFOCUS etc. that nothing
    // reads) AND Mouse.next() / Keyboard.next() return false because their event
    // queues are populated from inside processMessages.  Display.update is the
    // canonical LWJGL 2 frame-end call; per-frame swap happens implicitly.
    Display.update();
  }

  public final void surfaceResized(long var1) {
    // LWJGL 2's Display picks up canvas resizes via its component listener;
    // the obfuscated client re-issues glViewport on its own afterwards.
  }

  public final void release() {
    stopInputPump();
    if (this.displayCreated) {
      try {
        runOnEDT(new Runnable() {
          public void run() {
            Display.destroy();
          }
        });
      } catch (Exception ignored) {}
    }
    this.displayCreated = false;
    this.surface = null;
    this.peer = 0L;
  }

  public final long prepareSurface(Canvas var1) {
    // No-op: LWJGL 2 handles AWT lock/unlock inside Display itself.
    return 0L;
  }

  public final void releaseSurface(Canvas var1, long var2) {
    // Symmetric counterpart of prepareSurface.
  }

  public final void setPbuffer(long var1) {
    throw new UnsupportedOperationException("jaggl.OpenGL.setPbuffer: pbuffers not supported");
  }

  public final void releasePbuffer(long var1) {
    throw new UnsupportedOperationException("jaggl.OpenGL.releasePbuffer: pbuffers not supported");
  }

  public final long createPbuffer(int var1, int var2) {
    throw new UnsupportedOperationException("jaggl.OpenGL.createPbuffer: pbuffers not supported (use FBOs)");
  }

  public final boolean arePbuffersAvailable() {
    return false;
  }

  public final void setSwapInterval(int var1) {
    if (this.displayCreated) Display.setSwapInterval(var1);
  }

  // --- Shared dispatcher helpers: array→direct-buffer marshalling ---
  // LWJGL 2 only accepts direct Buffers, so every T[] + offset entry has to
  // be staged through a fresh direct buffer with the offset applied.

  private static IntBuffer slice(int[] arr, int offset) {
    int len = arr.length - offset;
    IntBuffer buf = BufferUtils.createIntBuffer(len);
    buf.put(arr, offset, len);
    buf.flip();
    return buf;
  }

  private static IntBuffer slice(int[] arr, int offset, int len) {
    IntBuffer buf = BufferUtils.createIntBuffer(len);
    buf.put(arr, offset, len);
    buf.flip();
    return buf;
  }

  private static FloatBuffer slice(float[] arr, int offset) {
    int len = arr.length - offset;
    FloatBuffer buf = BufferUtils.createFloatBuffer(len);
    buf.put(arr, offset, len);
    buf.flip();
    return buf;
  }

  private static ByteBuffer slice(byte[] arr, int offset) {
    int len = arr.length - offset;
    ByteBuffer buf = BufferUtils.createByteBuffer(len);
    buf.put(arr, offset, len);
    buf.flip();
    return buf;
  }

  private static ByteBuffer slice(byte[] arr, int offset, int len) {
    ByteBuffer buf = BufferUtils.createByteBuffer(len);
    buf.put(arr, offset, len);
    buf.flip();
    return buf;
  }

  // --- Buffer mapping (cache by target so unmap can recover the ByteBuffer) ---

  static final long glMapBufferARB(int var0, int var1) {
    ByteBuffer buf = ARBVertexBufferObject.glMapBufferARB(var0, var1, null);
    if (buf == null) {
      return 0L;
    }
    synchronized (mappedBuffers) {
      mappedBuffers.put(Integer.valueOf(var0), buf);
    }
    // Synthetic handle: target enum id, since LWJGL 2's address surface is
    // unreliable inside CheerpJ. The companion MapBuffer.java in this package
    // resolves it back if the obfuscated client ever reads through it.
    return ((long) var0) & 0xFFFFFFFFL;
  }

  static final boolean glUnmapBufferARB(int var0) {
    synchronized (mappedBuffers) {
      mappedBuffers.remove(Integer.valueOf(var0));
    }
    return ARBVertexBufferObject.glUnmapBufferARB(var0);
  }

  // --- Long-as-pointer methods: synthetic IDs decoded via NativeHeap.lookupBuffer ---
  // The obfuscated client passes a `long` from NativeHeap.getBufferAddress, which
  // is a synthetic ID (not a real native pointer) so CheerpJ + LWJGL 2 can both
  // honour the call. lookupBuffer translates back to the backing ByteBuffer.

  public static final void glBufferDataARBa(int var0, int var1, long var2, int var4) {
    ByteBuffer src = NativeHeap.lookupBuffer(var2);
    if (src == null) {
      // Allocate-without-data form: legal in GL when ptr is null/0.
      ARBVertexBufferObject.glBufferDataARB(var0, var1, var4);
      return;
    }
    ByteBuffer view = src.duplicate().order(ByteOrder.nativeOrder());
    view.position(0);
    view.limit(Math.min(var1, view.capacity()));
    ARBVertexBufferObject.glBufferDataARB(var0, view, var4);
  }

  public static final void glBufferSubDataARBa(int var0, int var1, int var2, long var3) {
    ByteBuffer src = NativeHeap.lookupBuffer(var3);
    if (src == null) return;
    ByteBuffer view = src.duplicate().order(ByteOrder.nativeOrder());
    view.position(0);
    view.limit(Math.min(var2, view.capacity()));
    ARBVertexBufferObject.glBufferSubDataARB(var0, var1, view);
  }

  // VBO-relative offset path: LWJGL 2 has the long-overload directly.
  // glDrawElements with a long argument is overloaded:
  //  * VBO-relative byte offset (when GL_ELEMENT_ARRAY_BUFFER is bound)
  //  * synthetic NativeHeap handle pointing at a client-side index array
  // LWJGL 2's GL11.glDrawElements(int,int,int,long) hard-fails with
  // "Cannot use offsets when Element Array Buffer Object is disabled" if the
  // long is interpreted as a VBO offset but no EBO is bound. Resolve the
  // synthetic handle first; if it lookups to a real ByteBuffer, route through
  // the typed Buffer overload (client-side path). Otherwise fall through to
  // the long-offset overload (VBO path).
  public static final void glDrawElements(int var0, int var1, int var2, long var3) {
    ByteBuffer src = NativeHeap.lookupBuffer(var3);
    if (src == null) {
      GL11.glDrawElements(var0, var1, var2, var3);
      return;
    }
    ByteBuffer dup = src.duplicate();
    dup.order(java.nio.ByteOrder.nativeOrder());
    dup.position(0);
    switch (var2) {
      case GL11.GL_UNSIGNED_BYTE:
        dup.limit(var1);
        GL11.glDrawElements(var0, dup);
        break;
      case GL11.GL_UNSIGNED_SHORT:
        dup.limit(var1 * 2);
        GL11.glDrawElements(var0, dup.asShortBuffer());
        break;
      case GL11.GL_UNSIGNED_INT:
        dup.limit(var1 * 4);
        GL11.glDrawElements(var0, dup.asIntBuffer());
        break;
      default:
        // Unknown index type — let LWJGL produce its native error message.
        GL11.glDrawElements(var0, var1, var2, var3);
    }
  }

  public static final void glTexCoordPointer(int var0, int var1, int var2, long var3) {
    GL11.glTexCoordPointer(var0, var1, var2, var3);
  }

  public static final void glVertexPointer(int var0, int var1, int var2, long var3) {
    GL11.glVertexPointer(var0, var1, var2, var3);
  }

  public static final void glNormalPointer(int var0, int var1, long var2) {
    GL11.glNormalPointer(var0, var1, var2);
  }

  public static final void glColorPointer(int var0, int var1, int var2, long var3) {
    GL11.glColorPointer(var0, var1, var2, var3);
  }

  // --- Core fixed-function transforms ---

  public static final void glTranslatef(float var0, float var1, float var2) { GL11.glTranslatef(var0, var1, var2); }
  public static final void glScalef(float var0, float var1, float var2) { GL11.glScalef(var0, var1, var2); }
  public static final void glRotatef(float var0, float var1, float var2, float var3) { GL11.glRotatef(var0, var1, var2, var3); }
  public static final void glPushMatrix() { GL11.glPushMatrix(); }
  public static final void glPopMatrix() { GL11.glPopMatrix(); }
  public static final void glLoadIdentity() { GL11.glLoadIdentity(); }
  public static final void glMatrixMode(int var0) { GL11.glMatrixMode(var0); }
  public static final void glOrtho(double var0, double var2, double var4, double var6, double var8, double var10) {
    GL11.glOrtho(var0, var2, var4, var6, var8, var10);
  }
  public static final void glFrustum(double var0, double var2, double var4, double var6, double var8, double var10) {
    GL11.glFrustum(var0, var2, var4, var6, var8, var10);
  }
  // Track the last viewport + scissor enable so glClear can be auto-scissored
  // to the viewport rect when the obfuscated client hasn't enabled scissor
  // itself. Without this, glClear wipes the entire framebuffer, including
  // the per-frame full-window black border the attachPeer hook drew, so the
  // area outside the game's 765x503 viewport flickers with whatever colour
  // the game happens to be clearing to.
  private static int vpX, vpY, vpW, vpH;
  private static boolean scissorEnabled;

  public static final void glViewport(int var0, int var1, int var2, int var3) {
    vpX = var0; vpY = var1; vpW = var2; vpH = var3;
    GL11.glViewport(var0, var1, var2, var3);
  }
  public static final void glScissor(int var0, int var1, int var2, int var3) {
    GL11.glScissor(var0, var1, var2, var3);
  }

  public static final void glLoadMatrixf(float[] var0, int var1) {
    GL11.glLoadMatrix(slice(var0, var1));
  }

  public static final void glMultMatrixf(float[] var0, int var1) {
    GL11.glMultMatrix(slice(var0, var1));
  }

  // --- Drawing primitives ---

  public static final void glBegin(int var0) { GL11.glBegin(var0); }
  public static final void glEnd() { GL11.glEnd(); }
  public static final void glDrawArrays(int var0, int var1, int var2) { GL11.glDrawArrays(var0, var1, var2); }
  public static final void glVertex2i(int var0, int var1) { GL11.glVertex2i(var0, var1); }
  public static final void glVertex2f(float var0, float var1) { GL11.glVertex2f(var0, var1); }
  public static final void glVertex3f(float var0, float var1, float var2) { GL11.glVertex3f(var0, var1, var2); }
  public static final void glNormal3f(float var0, float var1, float var2) { GL11.glNormal3f(var0, var1, var2); }
  // LWJGL 2 omits the integer texcoord overloads; dispatch through the float variants.
  public static final void glTexCoord2i(int var0, int var1) { GL11.glTexCoord2f((float) var0, (float) var1); }
  public static final void glTexCoord2f(float var0, float var1) { GL11.glTexCoord2f(var0, var1); }
  public static final void glTexCoord3i(int var0, int var1, int var2) { GL11.glTexCoord3f((float) var0, (float) var1, (float) var2); }
  public static final void glTexCoord3f(float var0, float var1, float var2) { GL11.glTexCoord3f(var0, var1, var2); }
  public static final void glColor3f(float var0, float var1, float var2) { GL11.glColor3f(var0, var1, var2); }
  public static final void glColor4f(float var0, float var1, float var2, float var3) { GL11.glColor4f(var0, var1, var2, var3); }
  public static final void glColor3ub(byte var0, byte var1, byte var2) { GL11.glColor3ub(var0, var1, var2); }
  public static final void glColor4ub(byte var0, byte var1, byte var2, byte var3) { GL11.glColor4ub(var0, var1, var2, var3); }
  public static final void glRasterPos2i(int var0, int var1) { GL11.glRasterPos2i(var0, var1); }
  public static final void glPointSize(float var0) { GL11.glPointSize(var0); }
  public static final void glLineWidth(float var0) { GL11.glLineWidth(var0); }
  public static final void glPolygonMode(int var0, int var1) { GL11.glPolygonMode(var0, var1); }
  public static final void glShadeModel(int var0) { GL11.glShadeModel(var0); }
  public static final void glCullFace(int var0) { GL11.glCullFace(var0); }
  public static final void glHint(int var0, int var1) { GL11.glHint(var0, var1); }
  public static final void glFlush() { GL11.glFlush(); }
  public static final void glFinish() { GL11.glFinish(); }
  public static final int glGetError() { return GL11.glGetError(); }
  public static final void glPushAttrib(int var0) { GL11.glPushAttrib(var0); }
  public static final void glPopAttrib() { GL11.glPopAttrib(); }
  // Auto-scissor every glClear that the obfuscated client issues without an
  // active scissor box, so clears stay scoped to the current viewport rect
  // (the game's 765x503 area). The framebuffer region outside the viewport
  // therefore retains whatever attachPeer drew at frame start (solid black),
  // instead of being wiped by an unscoped clear and showing flicker.
  public static final void glClear(int var0) {
    if (!scissorEnabled && vpW > 0 && vpH > 0) {
      GL11.glScissor(vpX, vpY, vpW, vpH);
      GL11.glEnable(GL11.GL_SCISSOR_TEST);
      GL11.glClear(var0);
      GL11.glDisable(GL11.GL_SCISSOR_TEST);
    } else {
      GL11.glClear(var0);
    }
  }
  public static final void glClearColor(float var0, float var1, float var2, float var3) { GL11.glClearColor(var0, var1, var2, var3); }
  public static final void glClearDepth(float var0) { GL11.glClearDepth(var0); }
  public static final void glDepthFunc(int var0) { GL11.glDepthFunc(var0); }
  public static final void glDepthMask(boolean var0) { GL11.glDepthMask(var0); }
  public static final void glColorMask(boolean var0, boolean var1, boolean var2, boolean var3) { GL11.glColorMask(var0, var1, var2, var3); }
  public static final void glStencilFunc(int var0, int var1, int var2) { GL11.glStencilFunc(var0, var1, var2); }
  public static final void glStencilOp(int var0, int var1, int var2) { GL11.glStencilOp(var0, var1, var2); }
  public static final void glAlphaFunc(int var0, float var1) { GL11.glAlphaFunc(var0, var1); }
  public static final void glBlendFunc(int var0, int var1) { GL11.glBlendFunc(var0, var1); }
  public static final void glEnable(int var0) {
    if (var0 == GL11.GL_SCISSOR_TEST) scissorEnabled = true;
    GL11.glEnable(var0);
  }
  public static final void glDisable(int var0) {
    if (var0 == GL11.GL_SCISSOR_TEST) scissorEnabled = false;
    GL11.glDisable(var0);
  }
  public static final void glEnableClientState(int var0) { GL11.glEnableClientState(var0); }
  public static final void glDisableClientState(int var0) { GL11.glDisableClientState(var0); }
  public static final void glReadBuffer(int var0) { GL11.glReadBuffer(var0); }
  public static final void glDrawBuffer(int var0) { GL11.glDrawBuffer(var0); }
  public static final void glPixelStorei(int var0, int var1) { GL11.glPixelStorei(var0, var1); }
  public static final void glPixelTransferf(int var0, float var1) { GL11.glPixelTransferf(var0, var1); }
  public static final void glPixelZoom(float var0, float var1) { GL11.glPixelZoom(var0, var1); }
  public static final void glCopyPixels(int var0, int var1, int var2, int var3, int var4) { GL11.glCopyPixels(var0, var1, var2, var3, var4); }

  public static final String glGetString(int var0) { return GL11.glGetString(var0); }

  // LWJGL 2's glGetFloat / glGetInteger validates remaining() >= 16 regardless of
  // how many values the pname actually returns (some pnames produce up to a 4x4
  // matrix or a 16-int viewport array). Always pad to 16 elements; copy back only
  // the slice the caller asked for.
  public static final void glGetFloatv(int var0, float[] var1, int var2) {
    int requested = var1.length - var2;
    int padded = Math.max(requested, 16);
    FloatBuffer buf = BufferUtils.createFloatBuffer(padded);
    GL11.glGetFloat(var0, buf);
    buf.position(0);
    buf.get(var1, var2, requested);
  }

  public static final void glGetIntegerv(int var0, int[] var1, int var2) {
    int requested = var1.length - var2;
    int padded = Math.max(requested, 16);
    IntBuffer buf = BufferUtils.createIntBuffer(padded);
    GL11.glGetInteger(var0, buf);
    buf.position(0);
    buf.get(var1, var2, requested);
  }

  // --- Display lists ---

  public static final int glGenLists(int var0) { return GL11.glGenLists(var0); }
  public static final void glNewList(int var0, int var1) { GL11.glNewList(var0, var1); }
  public static final void glEndList() { GL11.glEndList(); }
  public static final void glCallList(int var0) { GL11.glCallList(var0); }
  public static final void glDeleteLists(int var0, int var1) { GL11.glDeleteLists(var0, var1); }

  // --- Lighting / material / fog ---

  public static final void glLightf(int var0, int var1, float var2) { GL11.glLightf(var0, var1, var2); }
  public static final void glLightfv(int var0, int var1, float[] var2, int var3) {
    GL11.glLight(var0, var1, slice(var2, var3));
  }
  public static final void glLightModelfv(int var0, float[] var1, int var2) {
    GL11.glLightModel(var0, slice(var1, var2));
  }
  public static final void glMaterialfv(int var0, int var1, float[] var2, int var3) {
    GL11.glMaterial(var0, var1, slice(var2, var3));
  }
  public static final void glColorMaterial(int var0, int var1) { GL11.glColorMaterial(var0, var1); }
  public static final void glFogi(int var0, int var1) { GL11.glFogi(var0, var1); }
  public static final void glFogf(int var0, float var1) { GL11.glFogf(var0, var1); }
  public static final void glFogfv(int var0, float[] var1, int var2) {
    GL11.glFog(var0, slice(var1, var2));
  }

  // --- Textures (1.1 core + 1.2 3D) ---

  public static final void glBindTexture(int var0, int var1) { GL11.glBindTexture(var0, var1); }
  public static final void glGenTextures(int var0, int[] var1, int var2) {
    if (var0 <= 0) return;
    IntBuffer buf = BufferUtils.createIntBuffer(var0);
    GL11.glGenTextures(buf);
    for (int i = 0; i < var0; i++) var1[var2 + i] = buf.get(i);
  }
  public static final void glDeleteTextures(int var0, int[] var1, int var2) {
    if (var0 <= 0) return;
    GL11.glDeleteTextures(slice(var1, var2, var0));
  }
  public static final void glTexParameteri(int var0, int var1, int var2) { GL11.glTexParameteri(var0, var1, var2); }
  public static final void glTexParameterf(int var0, int var1, float var2) { GL11.glTexParameterf(var0, var1, var2); }
  public static final void glTexEnvi(int var0, int var1, int var2) { GL11.glTexEnvi(var0, var1, var2); }
  public static final void glTexEnvf(int var0, int var1, float var2) { GL11.glTexEnvf(var0, var1, var2); }
  public static final void glTexEnvfv(int var0, int var1, float[] var2, int var3) {
    GL11.glTexEnv(var0, var1, slice(var2, var3));
  }
  public static final void glTexGeni(int var0, int var1, int var2) { GL11.glTexGeni(var0, var1, var2); }
  public static final void glTexGenfv(int var0, int var1, float[] var2, int var3) {
    GL11.glTexGen(var0, var1, slice(var2, var3));
  }

  // glTexImage* with null pixels: legal in GL, allocates storage with no data.
  // LWJGL 2's long-overload throws OpenGLException("Cannot use offsets when
  // Pixel Unpack Buffer Object is disabled") when no PBO is bound, so we can't
  // pass 0L for the "allocate-only" case. Instead, allocate an empty direct
  // ByteBuffer sized for the worst-case texel count (width*height*depth*4 bytes
  // for 2D/3D, width*4 for 1D) and let LWJGL upload it as zeroed data.
  public static final void glTexImage1Dub(int var0, int var1, int var2, int var3, int var4, int var5, int var6, byte[] var7, int var8) {
    if (var7 == null) {
      ByteBuffer empty = BufferUtils.createByteBuffer(Math.max(var3 * 4, 4));
      GL11.glTexImage1D(var0, var1, var2, var3, var4, var5, var6, empty);
    } else {
      GL11.glTexImage1D(var0, var1, var2, var3, var4, var5, var6, slice(var7, var8));
    }
  }

  public static final void glTexImage2Df(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7, float[] var8, int var9) {
    if (var8 == null) {
      FloatBuffer empty = BufferUtils.createFloatBuffer(Math.max(var3 * var4 * 4, 4));
      GL11.glTexImage2D(var0, var1, var2, var3, var4, var5, var6, var7, empty);
    } else {
      GL11.glTexImage2D(var0, var1, var2, var3, var4, var5, var6, var7, slice(var8, var9));
    }
  }
  public static final void glTexImage2Di(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7, int[] var8, int var9) {
    if (var8 == null) {
      IntBuffer empty = BufferUtils.createIntBuffer(Math.max(var3 * var4, 4));
      GL11.glTexImage2D(var0, var1, var2, var3, var4, var5, var6, var7, empty);
    } else {
      GL11.glTexImage2D(var0, var1, var2, var3, var4, var5, var6, var7, slice(var8, var9));
    }
  }
  public static final void glTexImage2Dub(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7, byte[] var8, int var9) {
    if (var8 == null) {
      ByteBuffer empty = BufferUtils.createByteBuffer(Math.max(var3 * var4 * 4, 4));
      GL11.glTexImage2D(var0, var1, var2, var3, var4, var5, var6, var7, empty);
    } else {
      GL11.glTexImage2D(var0, var1, var2, var3, var4, var5, var6, var7, slice(var8, var9));
    }
  }

  public static final void glTexImage3Dub(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7, int var8, byte[] var9, int var10) {
    if (var9 == null) {
      ByteBuffer empty = BufferUtils.createByteBuffer(Math.max(var3 * var4 * var5 * 4, 4));
      GL12.glTexImage3D(var0, var1, var2, var3, var4, var5, var6, var7, var8, empty);
    } else {
      GL12.glTexImage3D(var0, var1, var2, var3, var4, var5, var6, var7, var8, slice(var9, var10));
    }
  }

  public static final void glTexSubImage2Df(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7, float[] var8, int var9) {
    if (var8 == null) return;
    GL11.glTexSubImage2D(var0, var1, var2, var3, var4, var5, var6, var7, slice(var8, var9));
  }
  public static final void glTexSubImage2Di(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7, int[] var8, int var9) {
    if (var8 == null) return;
    GL11.glTexSubImage2D(var0, var1, var2, var3, var4, var5, var6, var7, slice(var8, var9));
  }
  public static final void glTexSubImage2Dub(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7, byte[] var8, int var9) {
    if (var8 == null) return;
    GL11.glTexSubImage2D(var0, var1, var2, var3, var4, var5, var6, var7, slice(var8, var9));
  }

  public static final void glCopyTexImage2D(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7) {
    GL11.glCopyTexImage2D(var0, var1, var2, var3, var4, var5, var6, var7);
  }
  public static final void glCopyTexSubImage2D(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7) {
    GL11.glCopyTexSubImage2D(var0, var1, var2, var3, var4, var5, var6, var7);
  }
  public static final void glCopyTexSubImage3D(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7, int var8) {
    GL12.glCopyTexSubImage3D(var0, var1, var2, var3, var4, var5, var6, var7, var8);
  }

  public static final void glGetTexImageub(int var0, int var1, int var2, int var3, byte[] var4, int var5) {
    int len = var4.length - var5;
    if (len <= 0) return;
    ByteBuffer buf = BufferUtils.createByteBuffer(len);
    GL11.glGetTexImage(var0, var1, var2, var3, buf);
    buf.get(var4, var5, len);
  }
  public static final void glGetTexImagei(int var0, int var1, int var2, int var3, int[] var4, int var5) {
    int len = var4.length - var5;
    IntBuffer buf = BufferUtils.createIntBuffer(len);
    GL11.glGetTexImage(var0, var1, var2, var3, buf);
    buf.get(var4, var5, len);
  }

  public static final void glReadPixelsi(int var0, int var1, int var2, int var3, int var4, int var5, int[] var6, int var7) {
    int len = var6.length - var7;
    IntBuffer buf = BufferUtils.createIntBuffer(len);
    GL11.glReadPixels(var0, var1, var2, var3, var4, var5, buf);
    buf.get(var6, var7, len);
  }
  public static final void glReadPixelsub(int var0, int var1, int var2, int var3, int var4, int var5, byte[] var6, int var7) {
    int len = var6.length - var7;
    if (len <= 0) return;
    ByteBuffer buf = BufferUtils.createByteBuffer(len);
    GL11.glReadPixels(var0, var1, var2, var3, var4, var5, buf);
    buf.get(var6, var7, len);
  }
  public static final void glDrawPixelsi(int var0, int var1, int var2, int var3, int[] var4, int var5) {
    GL11.glDrawPixels(var0, var1, var2, var3, slice(var4, var5));
  }
  public static final void glDrawPixelsub(int var0, int var1, int var2, int var3, byte[] var4, int var5) {
    GL11.glDrawPixels(var0, var1, var2, var3, slice(var4, var5));
  }

  // --- Multitexture (GL13 has only f/d variants; LWJGL 2 puts the i variants on ARBMultitexture) ---

  public static final void glActiveTexture(int var0) { GL13.glActiveTexture(var0); }
  public static final void glClientActiveTexture(int var0) { GL13.glClientActiveTexture(var0); }
  public static final void glMultiTexCoord2f(int var0, float var1, float var2) { GL13.glMultiTexCoord2f(var0, var1, var2); }
  // Integer multitex coords: GL13 lacks i overloads, so dispatch through f.
  public static final void glMultiTexCoord2i(int var0, int var1, int var2) { GL13.glMultiTexCoord2f(var0, (float) var1, (float) var2); }
  public static final void glMultiTexCoord3i(int var0, int var1, int var2, int var3) { GL13.glMultiTexCoord3f(var0, (float) var1, (float) var2, (float) var3); }

  // --- ARB Vertex Buffer Object (array-and-offset variants alongside the long-pointer ones above) ---

  public static final void glBindBufferARB(int var0, int var1) { ARBBufferObject.glBindBufferARB(var0, var1); }
  public static final void glGenBuffersARB(int var0, int[] var1, int var2) {
    if (var0 <= 0) return;
    IntBuffer buf = BufferUtils.createIntBuffer(var0);
    ARBBufferObject.glGenBuffersARB(buf);
    for (int i = 0; i < var0; i++) var1[var2 + i] = buf.get(i);
  }
  public static final void glDeleteBuffersARB(int var0, int[] var1, int var2) {
    if (var0 <= 0) return;
    ARBBufferObject.glDeleteBuffersARB(slice(var1, var2, var0));
  }
  public static final void glBufferDataARBub(int var0, int var1, byte[] var2, int var3, int var4) {
    if (var2 == null) {
      ARBBufferObject.glBufferDataARB(var0, var1, var4);
      return;
    }
    ARBBufferObject.glBufferDataARB(var0, slice(var2, var3, var1), var4);
  }
  // glBufferSubDataARBub(target, offset, size, byte[] data, int dataOffset).
  // Upload exactly `size` bytes (var2), NOT the rest of the array — the original
  // shim respects the explicit size argument.
  public static final void glBufferSubDataARBub(int var0, int var1, int var2, byte[] var3, int var4) {
    if (var3 == null || var2 <= 0) return;
    ARBBufferObject.glBufferSubDataARB(var0, var1, slice(var3, var4, var2));
  }

  // --- ARB shader objects: native API uses long for handles; LWJGL 2 uses int — narrow at the boundary ---

  public static final long glCreateProgramObjectARB() { return ARBShaderObjects.glCreateProgramObjectARB(); }
  public static final long glCreateShaderObjectARB(int var0) { return ARBShaderObjects.glCreateShaderObjectARB(var0); }
  public static final void glDeleteObjectARB(long var0) { ARBShaderObjects.glDeleteObjectARB((int) var0); }
  public static final void glAttachObjectARB(long var0, long var2) { ARBShaderObjects.glAttachObjectARB((int) var0, (int) var2); }
  public static final void glDetachObjectARB(long var0, long var2) { ARBShaderObjects.glDetachObjectARB((int) var0, (int) var2); }
  public static final void glCompileShaderARB(long var0) { ARBShaderObjects.glCompileShaderARB((int) var0); }
  public static final void glLinkProgramARB(long var0) { ARBShaderObjects.glLinkProgramARB((int) var0); }
  public static final void glUseProgramObjectARB(long var0) { ARBShaderObjects.glUseProgramObjectARB((int) var0); }

  public static final void glShaderSourceARB(long var0, String var2) {
    ARBShaderObjects.glShaderSourceARB((int) var0, var2);
  }
  public static final void glShaderSourceRawARB(long var0, byte[] var2) {
    // LWJGL 2 accepts a ByteBuffer — wrap directly.
    ARBShaderObjects.glShaderSourceARB((int) var0, slice(var2, 0));
  }

  public static final int glGetUniformLocationARB(long var0, String var2) {
    return ARBShaderObjects.glGetUniformLocationARB((int) var0, var2);
  }

  public static final void glUniform1iARB(int var0, int var1) { ARBShaderObjects.glUniform1iARB(var0, var1); }
  public static final void glUniform1fARB(int var0, float var1) { ARBShaderObjects.glUniform1fARB(var0, var1); }
  public static final void glUniform2fARB(int var0, float var1, float var2) { ARBShaderObjects.glUniform2fARB(var0, var1, var2); }
  public static final void glUniform3fARB(int var0, float var1, float var2, float var3) { ARBShaderObjects.glUniform3fARB(var0, var1, var2, var3); }
  public static final void glUniform4fARB(int var0, float var1, float var2, float var3, float var4) { ARBShaderObjects.glUniform4fARB(var0, var1, var2, var3, var4); }

  // LWJGL 2's matrix uniforms are named glUniformMatrixNARB (no "fv" suffix).
  public static final void glUniformMatrix2fvARB(int var0, int var1, boolean var2, float[] var3, int var4) {
    ARBShaderObjects.glUniformMatrix2ARB(var0, var2, slice(var3, var4));
  }
  public static final void glUniformMatrix3fvARB(int var0, int var1, boolean var2, float[] var3, int var4) {
    ARBShaderObjects.glUniformMatrix3ARB(var0, var2, slice(var3, var4));
  }
  public static final void glUniformMatrix4fvARB(int var0, int var1, boolean var2, float[] var3, int var4) {
    ARBShaderObjects.glUniformMatrix4ARB(var0, var2, slice(var3, var4));
  }

  public static final void glGetObjectParameterivARB(long var0, int var2, int[] var3, int var4) {
    int len = var3.length - var4;
    IntBuffer buf = BufferUtils.createIntBuffer(len);
    ARBShaderObjects.glGetObjectParameterARB((int) var0, var2, buf);
    buf.get(var3, var4, len);
  }
  public static final void glGetInfoLogARB(long var0, int var2, int[] var3, int var4, byte[] var5, int var6) {
    int logLen = var5.length - var6;
    int lenLen = var3.length - var4;
    IntBuffer lengthBuf = BufferUtils.createIntBuffer(lenLen);
    ByteBuffer logBuf = BufferUtils.createByteBuffer(logLen);
    ARBShaderObjects.glGetInfoLogARB((int) var0, lengthBuf, logBuf);
    for (int i = 0; i < lenLen; i++) var3[var4 + i] = lengthBuf.get(i);
    logBuf.get(var5, var6, logLen);
  }

  // --- ARB vertex program / assembly programs (methods live on ARBProgram superclass) ---

  public static final int glGenProgramARB() { return ARBProgram.glGenProgramsARB(); }
  public static final void glDeleteProgramARB(int var0) {
    ARBProgram.glDeleteProgramsARB(var0);
  }
  public static final void glBindProgramARB(int var0, int var1) { ARBProgram.glBindProgramARB(var0, var1); }
  public static final void glProgramStringARB(int var0, int var1, String var2) {
    ARBProgram.glProgramStringARB(var0, var1, var2);
  }
  public static final void glProgramRawARB(int var0, int var1, byte[] var2) {
    ARBProgram.glProgramStringARB(var0, var1, slice(var2, 0));
  }
  public static final void glProgramLocalParameter4fARB(int var0, int var1, float var2, float var3, float var4, float var5) {
    ARBProgram.glProgramLocalParameter4fARB(var0, var1, var2, var3, var4, var5);
  }
  public static final void glProgramLocalParameter4fvARB(int var0, int var1, float[] var2, int var3) {
    ARBProgram.glProgramLocalParameter4ARB(var0, var1, slice(var2, var3));
  }
  public static final void glGetProgramivARB(int var0, int var1, int[] var2, int var3) {
    int len = var2.length - var3;
    IntBuffer buf = BufferUtils.createIntBuffer(len);
    ARBProgram.glGetProgramARB(var0, var1, buf);
    buf.get(var2, var3, len);
  }

  // --- ARB draw buffers (multiple render targets) ---

  public static final void glDrawBuffersARB(int var0, int[] var1, int var2) {
    if (var0 <= 0) return;
    ARBDrawBuffers.glDrawBuffersARB(slice(var1, var2, var0));
  }

  // --- EXT framebuffer object / multisample / blit ---

  public static final void glBindFramebufferEXT(int var0, int var1) { EXTFramebufferObject.glBindFramebufferEXT(var0, var1); }
  public static final void glBindRenderbufferEXT(int var0, int var1) { EXTFramebufferObject.glBindRenderbufferEXT(var0, var1); }
  public static final void glGenFramebuffersEXT(int var0, int[] var1, int var2) {
    if (var0 <= 0) return;
    IntBuffer buf = BufferUtils.createIntBuffer(var0);
    EXTFramebufferObject.glGenFramebuffersEXT(buf);
    for (int i = 0; i < var0; i++) var1[var2 + i] = buf.get(i);
  }
  public static final void glDeleteFramebuffersEXT(int var0, int[] var1, int var2) {
    if (var0 <= 0) return;
    EXTFramebufferObject.glDeleteFramebuffersEXT(slice(var1, var2, var0));
  }
  public static final void glGenRenderbuffersEXT(int var0, int[] var1, int var2) {
    if (var0 <= 0) return;
    IntBuffer buf = BufferUtils.createIntBuffer(var0);
    EXTFramebufferObject.glGenRenderbuffersEXT(buf);
    for (int i = 0; i < var0; i++) var1[var2 + i] = buf.get(i);
  }
  public static final void glDeleteRenderbuffersEXT(int var0, int[] var1, int var2) {
    if (var0 <= 0) return;
    EXTFramebufferObject.glDeleteRenderbuffersEXT(slice(var1, var2, var0));
  }
  public static final void glRenderbufferStorageEXT(int var0, int var1, int var2, int var3) {
    EXTFramebufferObject.glRenderbufferStorageEXT(var0, var1, var2, var3);
  }
  public static final void glRenderbufferStorageMultisampleEXT(int var0, int var1, int var2, int var3, int var4) {
    EXTFramebufferMultisample.glRenderbufferStorageMultisampleEXT(var0, var1, var2, var3, var4);
  }
  public static final void glFramebufferTexture2DEXT(int var0, int var1, int var2, int var3, int var4) {
    EXTFramebufferObject.glFramebufferTexture2DEXT(var0, var1, var2, var3, var4);
  }
  public static final void glFramebufferTexture3DEXT(int var0, int var1, int var2, int var3, int var4, int var5) {
    EXTFramebufferObject.glFramebufferTexture3DEXT(var0, var1, var2, var3, var4, var5);
  }
  public static final void glFramebufferRenderbufferEXT(int var0, int var1, int var2, int var3) {
    EXTFramebufferObject.glFramebufferRenderbufferEXT(var0, var1, var2, var3);
  }
  public static final int glCheckFramebufferStatusEXT(int var0) {
    return EXTFramebufferObject.glCheckFramebufferStatusEXT(var0);
  }
  public static final void glGenerateMipmapEXT(int var0) { EXTFramebufferObject.glGenerateMipmapEXT(var0); }
  public static final void glBlitFramebufferEXT(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7, int var8, int var9) {
    EXTFramebufferBlit.glBlitFramebufferEXT(var0, var1, var2, var3, var4, var5, var6, var7, var8, var9);
  }
}
