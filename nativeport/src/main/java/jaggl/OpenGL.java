/*
 * Pure-Java reimplementation of jaggl.OpenGL — a thin LWJGL 3 facade.
 * The obfuscated client links by symbol at runtime; every public/static/final
 * modifier and signature here must match the original native shim bit-exactly.
 */
package jaggl;

import java.awt.Canvas;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.Hashtable;
import java.util.HashMap;
import java.util.Map;

import org.lwjgl.opengl.ARBDrawBuffers;
import org.lwjgl.opengl.ARBMultitexture;
import org.lwjgl.opengl.ARBShaderObjects;
import org.lwjgl.opengl.ARBVertexBufferObject;
import org.lwjgl.opengl.ARBVertexProgram;
import org.lwjgl.opengl.EXTFramebufferBlit;
import org.lwjgl.opengl.EXTFramebufferMultisample;
import org.lwjgl.opengl.EXTFramebufferObject;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.awt.GLData;
import org.lwjgl.opengl.awt.PlatformGLCanvas;
import org.lwjgl.opengl.awt.PlatformLinuxGLCanvas;
import org.lwjgl.opengl.awt.PlatformMacOSXGLCanvas;
import org.lwjgl.opengl.awt.PlatformWin32GLCanvas;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.Platform;

public class OpenGL {
  private Thread a;
  private static Hashtable b = new Hashtable();
  private Hashtable c;
  long peer;

  // Per-instance JAWT/GLX bridge. The obfuscated client builds one OpenGL per Canvas;
  // these stay null until init() and are torn back down in release().
  private PlatformGLCanvas platformCanvas;
  private Canvas surface;
  private long context;

  // GL.createCapabilities() must run once per (thread, context) pair so LWJGL can
  // pick up the per-thread function-pointer table. The original native shim relied on
  // GLX's automatic dispatch table; we have to drive it from Java.
  private final java.util.Set<Thread> capsInitialised =
      java.util.Collections.synchronizedSet(new java.util.HashSet<Thread>());

  // Cache of buffers returned by glMapBufferARB so glUnmapBufferARB can locate them.
  // The native shim relied on the GL driver tracking the mapping per-target; we do it here.
  private static final Map<Integer, ByteBuffer> mappedBuffers = new HashMap<Integer, ByteBuffer>();

  // Build a fresh PlatformGLCanvas for the running OS. Mirrors the switch in
  // org.lwjgl.opengl.awt.AWTGLCanvas#createPlatformCanvas (which is private).
  private static PlatformGLCanvas newPlatformCanvas() {
    switch (Platform.get()) {
      case WINDOWS: return new PlatformWin32GLCanvas();
      case LINUX:   return new PlatformLinuxGLCanvas();
      case MACOSX:  return new PlatformMacOSXGLCanvas();
      default:
        throw new UnsupportedOperationException("Platform " + Platform.get() + " has no lwjgl3-awt backend");
    }
  }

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

  // --- Lifecycle: bridge to lwjgl3-awt's PlatformGLCanvas (GLX on Linux, WGL on Windows, NSGL on macOS). ---

  // Build a GLData from the obfuscated client's hint tuple (bpp, depthBits, stencilBits).
  // bpp covers RGBA — split evenly between RGB with alpha taking the remainder so
  // 32-bpp ⇒ R8G8B8A8, 24-bpp ⇒ R8G8B8A0, anything else falls back to driver defaults.
  private static GLData buildGLData(int bpp, int depthBits, int stencilBits) {
    GLData data = new GLData();
    data.doubleBuffer = true;
    if (bpp >= 24) {
      data.redSize = 8;
      data.greenSize = 8;
      data.blueSize = 8;
      data.alphaSize = bpp >= 32 ? 8 : 0;
    }
    if (depthBits > 0) data.depthSize = depthBits;
    if (stencilBits > 0) data.stencilSize = stencilBits;
    return data;
  }

  public final long init(Canvas var1, int var2, int var3, int var4, int var5, int var6, int var7) {
    if (var1 == null) throw new IllegalArgumentException("init: surface canvas is null");
    if (this.context != 0L) throw new IllegalStateException("init: GL context already created on this OpenGL instance");
    PlatformGLCanvas pgl = newPlatformCanvas();
    GLData attribs = buildGLData(var4, var5, var6);
    GLData effective = new GLData();
    long ctx;
    try {
      ctx = pgl.create(var1, attribs, effective);
    } catch (java.awt.AWTException e) {
      throw new RuntimeException("init: failed to create GL context", e);
    }
    if (ctx == 0L) {
      throw new RuntimeException("init: PlatformGLCanvas.create returned 0");
    }
    this.platformCanvas = pgl;
    this.surface = var1;
    this.context = ctx;
    this.peer = ctx;
    return ctx;
  }

  public final boolean setSurface(long var1) {
    // Re-bind an existing context to the current thread. The obfuscated client passes back
    // the same handle init() returned, so we ignore var1 and use our stored context.
    if (this.platformCanvas == null || this.context == 0L) return false;
    try {
      this.platformCanvas.lock();
    } catch (java.awt.AWTException e) {
      return false;
    }
    if (!this.platformCanvas.makeCurrent(this.context)) {
      try { this.platformCanvas.unlock(); } catch (java.awt.AWTException ignored) {}
      return false;
    }
    if (this.capsInitialised.add(Thread.currentThread())) {
      GL.createCapabilities();
    }
    return true;
  }

  private final boolean attachPeer() {
    return setSurface(this.context);
  }

  private final void detachPeer() {
    if (this.platformCanvas == null) return;
    // Releasing the context (makeCurrent(0)) before unlock is the GLX-safe order.
    this.platformCanvas.makeCurrent(0L);
    try { this.platformCanvas.unlock(); } catch (java.awt.AWTException ignored) {}
  }

  public final void swapBuffers() {
    if (this.platformCanvas == null) return;
    this.platformCanvas.swapBuffers();
  }

  public final void surfaceResized(long var1) {
    // GLX/WGL pick up the new drawable size on the next makeCurrent; the obfuscated
    // client follows up with its own glViewport call, so nothing to do here.
  }

  public final void release() {
    if (this.platformCanvas != null && this.context != 0L) {
      this.platformCanvas.deleteContext(this.context);
      this.platformCanvas.dispose();
    }
    this.platformCanvas = null;
    this.surface = null;
    this.context = 0L;
    this.peer = 0L;
    this.capsInitialised.clear();
  }

  public final long prepareSurface(Canvas var1) {
    // Pre-frame hook. attachPeer/detachPeer already wrap each GL frame in JAWT lock/unlock
    // via PlatformGLCanvas, so this stays a no-op. Returning 0 is treated as "no opaque token".
    return 0L;
  }

  public final void releaseSurface(Canvas var1, long var2) {
    // Symmetric counterpart of prepareSurface — see comment there.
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
    // No-op until AWTGLCanvas is wired; vsync is best-effort and a missing impl shouldn't crash callers.
  }

  // --- Buffer mapping (cache by target so unmap can recover the ByteBuffer) ---

  static final long glMapBufferARB(int var0, int var1) {
    ByteBuffer buf = ARBVertexBufferObject.glMapBufferARB(var0, var1);
    if (buf == null) {
      return 0L;
    }
    synchronized (mappedBuffers) {
      mappedBuffers.put(Integer.valueOf(var0), buf);
    }
    return MemoryUtil.memAddress(buf);
  }

  static final boolean glUnmapBufferARB(int var0) {
    synchronized (mappedBuffers) {
      mappedBuffers.remove(Integer.valueOf(var0));
    }
    return ARBVertexBufferObject.glUnmapBufferARB(var0);
  }

  // --- Long-as-pointer methods: forward through to native-pointer overloads ---

  public static final void glBufferDataARBa(int var0, int var1, long var2, int var4) {
    ARBVertexBufferObject.nglBufferDataARB(var0, var1, var2, var4);
  }

  public static final void glBufferSubDataARBa(int var0, int var1, int var2, long var3) {
    ARBVertexBufferObject.nglBufferSubDataARB(var0, var1, var2, var3);
  }

  public static final void glDrawElements(int var0, int var1, int var2, long var3) {
    GL11.nglDrawElements(var0, var1, var2, var3);
  }

  public static final void glTexCoordPointer(int var0, int var1, int var2, long var3) {
    GL11.nglTexCoordPointer(var0, var1, var2, var3);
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
  public static final void glViewport(int var0, int var1, int var2, int var3) { GL11.glViewport(var0, var1, var2, var3); }
  public static final void glScissor(int var0, int var1, int var2, int var3) { GL11.glScissor(var0, var1, var2, var3); }

  // Element-offset arrays — slice via Buffer.position when offset != 0, else pass array straight through.
  public static final void glLoadMatrixf(float[] var0, int var1) {
    if (var1 == 0) {
      GL11.glLoadMatrixf(var0);
    } else {
      if (var1 == 0) GL11.glLoadMatrixf(var0);
      else GL11.glLoadMatrixf(java.util.Arrays.copyOfRange(var0, var1, var0.length));
    }
  }

  public static final void glMultMatrixf(float[] var0, int var1) {
    if (var1 == 0) {
      GL11.glMultMatrixf(var0);
    } else {
      if (var1 == 0) GL11.glMultMatrixf(var0);
      else GL11.glMultMatrixf(java.util.Arrays.copyOfRange(var0, var1, var0.length));
    }
  }

  // --- Drawing primitives ---

  public static final void glBegin(int var0) { GL11.glBegin(var0); }
  public static final void glEnd() { GL11.glEnd(); }
  public static final void glDrawArrays(int var0, int var1, int var2) { GL11.glDrawArrays(var0, var1, var2); }
  public static final void glVertex2i(int var0, int var1) { GL11.glVertex2i(var0, var1); }
  public static final void glVertex2f(float var0, float var1) { GL11.glVertex2f(var0, var1); }
  public static final void glVertex3f(float var0, float var1, float var2) { GL11.glVertex3f(var0, var1, var2); }
  public static final void glNormal3f(float var0, float var1, float var2) { GL11.glNormal3f(var0, var1, var2); }
  public static final void glTexCoord2i(int var0, int var1) { GL11.glTexCoord2i(var0, var1); }
  public static final void glTexCoord2f(float var0, float var1) { GL11.glTexCoord2f(var0, var1); }
  public static final void glTexCoord3i(int var0, int var1, int var2) { GL11.glTexCoord3i(var0, var1, var2); }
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
  public static final void glClear(int var0) { GL11.glClear(var0); }
  public static final void glClearColor(float var0, float var1, float var2, float var3) { GL11.glClearColor(var0, var1, var2, var3); }
  public static final void glClearDepth(float var0) { GL11.glClearDepth(var0); }
  public static final void glDepthFunc(int var0) { GL11.glDepthFunc(var0); }
  public static final void glDepthMask(boolean var0) { GL11.glDepthMask(var0); }
  public static final void glColorMask(boolean var0, boolean var1, boolean var2, boolean var3) { GL11.glColorMask(var0, var1, var2, var3); }
  public static final void glStencilFunc(int var0, int var1, int var2) { GL11.glStencilFunc(var0, var1, var2); }
  public static final void glStencilOp(int var0, int var1, int var2) { GL11.glStencilOp(var0, var1, var2); }
  public static final void glAlphaFunc(int var0, float var1) { GL11.glAlphaFunc(var0, var1); }
  public static final void glBlendFunc(int var0, int var1) { GL11.glBlendFunc(var0, var1); }
  public static final void glEnable(int var0) { GL11.glEnable(var0); }
  public static final void glDisable(int var0) { GL11.glDisable(var0); }
  public static final void glEnableClientState(int var0) { GL11.glEnableClientState(var0); }
  public static final void glDisableClientState(int var0) { GL11.glDisableClientState(var0); }
  public static final void glReadBuffer(int var0) { GL11.glReadBuffer(var0); }
  public static final void glDrawBuffer(int var0) { GL11.glDrawBuffer(var0); }
  public static final void glPixelStorei(int var0, int var1) { GL11.glPixelStorei(var0, var1); }
  public static final void glPixelTransferf(int var0, float var1) { GL11.glPixelTransferf(var0, var1); }
  public static final void glPixelZoom(float var0, float var1) { GL11.glPixelZoom(var0, var1); }
  public static final void glCopyPixels(int var0, int var1, int var2, int var3, int var4) { GL11.glCopyPixels(var0, var1, var2, var3, var4); }

  public static final String glGetString(int var0) { return GL11.glGetString(var0); }

  public static final void glGetFloatv(int var0, float[] var1, int var2) {
    if (var2 == 0) {
      GL11.glGetFloatv(var0, var1);
    } else {
      if (var2 == 0) GL11.glGetFloatv(var0, var1);
      else GL11.glGetFloatv(var0, java.util.Arrays.copyOfRange(var1, var2, var1.length));
    }
  }

  public static final void glGetIntegerv(int var0, int[] var1, int var2) {
    if (var2 == 0) {
      GL11.glGetIntegerv(var0, var1);
    } else {
      if (var2 == 0) GL11.glGetIntegerv(var0, var1);
      else GL11.glGetIntegerv(var0, java.util.Arrays.copyOfRange(var1, var2, var1.length));
    }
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
    if (var3 == 0) {
      GL11.glLightfv(var0, var1, var2);
    } else {
      if (var3 == 0) GL11.glLightfv(var0, var1, var2);
      else GL11.glLightfv(var0, var1, java.util.Arrays.copyOfRange(var2, var3, var2.length));
    }
  }
  public static final void glLightModelfv(int var0, float[] var1, int var2) {
    if (var2 == 0) {
      GL11.glLightModelfv(var0, var1);
    } else {
      if (var2 == 0) GL11.glLightModelfv(var0, var1);
      else GL11.glLightModelfv(var0, java.util.Arrays.copyOfRange(var1, var2, var1.length));
    }
  }
  public static final void glMaterialfv(int var0, int var1, float[] var2, int var3) {
    if (var3 == 0) {
      GL11.glMaterialfv(var0, var1, var2);
    } else {
      if (var3 == 0) GL11.glMaterialfv(var0, var1, var2);
      else GL11.glMaterialfv(var0, var1, java.util.Arrays.copyOfRange(var2, var3, var2.length));
    }
  }
  public static final void glColorMaterial(int var0, int var1) { GL11.glColorMaterial(var0, var1); }
  public static final void glFogi(int var0, int var1) { GL11.glFogi(var0, var1); }
  public static final void glFogf(int var0, float var1) { GL11.glFogf(var0, var1); }
  public static final void glFogfv(int var0, float[] var1, int var2) {
    if (var2 == 0) {
      GL11.glFogfv(var0, var1);
    } else {
      if (var2 == 0) GL11.glFogfv(var0, var1);
      else GL11.glFogfv(var0, java.util.Arrays.copyOfRange(var1, var2, var1.length));
    }
  }

  // --- Textures (1.1 core + 1.2 3D) ---

  public static final void glBindTexture(int var0, int var1) { GL11.glBindTexture(var0, var1); }
  public static final void glGenTextures(int var0, int[] var1, int var2) {
    if (var0 <= 0) return;
    try (MemoryStack stack = MemoryStack.stackPush()) {
      IntBuffer buf = stack.mallocInt(var0);
      GL11.glGenTextures(buf);
      for (int i = 0; i < var0; i++) var1[var2 + i] = buf.get(i);
    }
  }
  public static final void glDeleteTextures(int var0, int[] var1, int var2) {
    if (var0 <= 0) return;
    try (MemoryStack stack = MemoryStack.stackPush()) {
      IntBuffer buf = stack.mallocInt(var0);
      for (int i = 0; i < var0; i++) buf.put(i, var1[var2 + i]);
      GL11.glDeleteTextures(buf);
    }
  }
  public static final void glTexParameteri(int var0, int var1, int var2) { GL11.glTexParameteri(var0, var1, var2); }
  public static final void glTexParameterf(int var0, int var1, float var2) { GL11.glTexParameterf(var0, var1, var2); }
  public static final void glTexEnvi(int var0, int var1, int var2) { GL11.glTexEnvi(var0, var1, var2); }
  public static final void glTexEnvf(int var0, int var1, float var2) { GL11.glTexEnvf(var0, var1, var2); }
  public static final void glTexEnvfv(int var0, int var1, float[] var2, int var3) {
    if (var3 == 0) {
      GL11.glTexEnvfv(var0, var1, var2);
    } else {
      if (var3 == 0) GL11.glTexEnvfv(var0, var1, var2);
      else GL11.glTexEnvfv(var0, var1, java.util.Arrays.copyOfRange(var2, var3, var2.length));
    }
  }
  public static final void glTexGeni(int var0, int var1, int var2) { GL11.glTexGeni(var0, var1, var2); }
  public static final void glTexGenfv(int var0, int var1, float[] var2, int var3) {
    if (var3 == 0) {
      GL11.glTexGenfv(var0, var1, var2);
    } else {
      if (var3 == 0) GL11.glTexGenfv(var0, var1, var2);
      else GL11.glTexGenfv(var0, var1, java.util.Arrays.copyOfRange(var2, var3, var2.length));
    }
  }

  // Texture-upload methods accept a null pixel pointer (legal in GL — allocates storage
  // with no initial data). Wrapping a null array would NPE in Buffer.wrap; route nulls
  // straight to LWJGL's null-accepting overload.
  public static final void glTexImage1Dub(int var0, int var1, int var2, int var3, int var4, int var5, int var6, byte[] var7, int var8) {
    if (var7 == null) {
      GL11.glTexImage1D(var0, var1, var2, var3, var4, var5, var6, (ByteBuffer) null);
    } else {
      int __len_bb = var7.length - var8;

      java.nio.ByteBuffer __buf_bb = org.lwjgl.system.MemoryUtil.memAlloc(__len_bb);

      try { __buf_bb.put(var7, var8, __len_bb); __buf_bb.flip();

        GL11.glTexImage1D(var0, var1, var2, var3, var4, var5, var6, __buf_bb);

      } finally { org.lwjgl.system.MemoryUtil.memFree(__buf_bb); }
    }
  }

  public static final void glTexImage2Df(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7, float[] var8, int var9) {
    if (var8 == null) {
      GL11.glTexImage2D(var0, var1, var2, var3, var4, var5, var6, var7, (FloatBuffer) null);
    } else if (var9 == 0) {
      GL11.glTexImage2D(var0, var1, var2, var3, var4, var5, var6, var7, var8);
    } else {
      if (var9 == 0) GL11.glTexImage2D(var0, var1, var2, var3, var4, var5, var6, var7, var8);
      else GL11.glTexImage2D(var0, var1, var2, var3, var4, var5, var6, var7, java.util.Arrays.copyOfRange(var8, var9, var8.length));
    }
  }
  public static final void glTexImage2Di(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7, int[] var8, int var9) {
    if (var8 == null) {
      GL11.glTexImage2D(var0, var1, var2, var3, var4, var5, var6, var7, (IntBuffer) null);
    } else if (var9 == 0) {
      GL11.glTexImage2D(var0, var1, var2, var3, var4, var5, var6, var7, var8);
    } else {
      if (var9 == 0) GL11.glTexImage2D(var0, var1, var2, var3, var4, var5, var6, var7, var8);
      else GL11.glTexImage2D(var0, var1, var2, var3, var4, var5, var6, var7, java.util.Arrays.copyOfRange(var8, var9, var8.length));
    }
  }
  public static final void glTexImage2Dub(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7, byte[] var8, int var9) {
    if (var8 == null) {
      GL11.glTexImage2D(var0, var1, var2, var3, var4, var5, var6, var7, (ByteBuffer) null);
    } else {
      int __len_bb = var8.length - var9;

      java.nio.ByteBuffer __buf_bb = org.lwjgl.system.MemoryUtil.memAlloc(__len_bb);

      try { __buf_bb.put(var8, var9, __len_bb); __buf_bb.flip();

        GL11.glTexImage2D(var0, var1, var2, var3, var4, var5, var6, var7, __buf_bb);

      } finally { org.lwjgl.system.MemoryUtil.memFree(__buf_bb); }
    }
  }

  public static final void glTexImage3Dub(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7, int var8, byte[] var9, int var10) {
    if (var9 == null) {
      GL12.glTexImage3D(var0, var1, var2, var3, var4, var5, var6, var7, var8, (ByteBuffer) null);
    } else {
      int __len_bb = var9.length - var10;

      java.nio.ByteBuffer __buf_bb = org.lwjgl.system.MemoryUtil.memAlloc(__len_bb);

      try { __buf_bb.put(var9, var10, __len_bb); __buf_bb.flip();

        GL12.glTexImage3D(var0, var1, var2, var3, var4, var5, var6, var7, var8, __buf_bb);

      } finally { org.lwjgl.system.MemoryUtil.memFree(__buf_bb); }
    }
  }

  public static final void glTexSubImage2Df(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7, float[] var8, int var9) {
    if (var8 == null) return;
    if (var9 == 0) GL11.glTexSubImage2D(var0, var1, var2, var3, var4, var5, var6, var7, var8);
    else GL11.glTexSubImage2D(var0, var1, var2, var3, var4, var5, var6, var7, java.util.Arrays.copyOfRange(var8, var9, var8.length));
  }
  public static final void glTexSubImage2Di(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7, int[] var8, int var9) {
    if (var8 == null) return;
    if (var9 == 0) GL11.glTexSubImage2D(var0, var1, var2, var3, var4, var5, var6, var7, var8);
    else GL11.glTexSubImage2D(var0, var1, var2, var3, var4, var5, var6, var7, java.util.Arrays.copyOfRange(var8, var9, var8.length));
  }
  public static final void glTexSubImage2Dub(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7, byte[] var8, int var9) {
    if (var8 == null) return;
    int __len_bb = var8.length - var9;

    java.nio.ByteBuffer __buf_bb = org.lwjgl.system.MemoryUtil.memAlloc(__len_bb);

    try { __buf_bb.put(var8, var9, __len_bb); __buf_bb.flip();

      GL11.glTexSubImage2D(var0, var1, var2, var3, var4, var5, var6, var7, __buf_bb);

    } finally { org.lwjgl.system.MemoryUtil.memFree(__buf_bb); }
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
    int __len_bb = var4.length - var5;

    java.nio.ByteBuffer __buf_bb = org.lwjgl.system.MemoryUtil.memAlloc(__len_bb);

    try { __buf_bb.put(var4, var5, __len_bb); __buf_bb.flip();

      GL11.glGetTexImage(var0, var1, var2, var3, __buf_bb);

    } finally { org.lwjgl.system.MemoryUtil.memFree(__buf_bb); }
  }
  public static final void glGetTexImagei(int var0, int var1, int var2, int var3, int[] var4, int var5) {
    if (var5 == 0) {
      GL11.glGetTexImage(var0, var1, var2, var3, var4);
    } else {
      if (var5 == 0) GL11.glGetTexImage(var0, var1, var2, var3, var4);
      else GL11.glGetTexImage(var0, var1, var2, var3, java.util.Arrays.copyOfRange(var4, var5, var4.length));
    }
  }

  public static final void glReadPixelsi(int var0, int var1, int var2, int var3, int var4, int var5, int[] var6, int var7) {
    if (var7 == 0) {
      GL11.glReadPixels(var0, var1, var2, var3, var4, var5, var6);
    } else {
      if (var7 == 0) GL11.glReadPixels(var0, var1, var2, var3, var4, var5, var6);
      else GL11.glReadPixels(var0, var1, var2, var3, var4, var5, java.util.Arrays.copyOfRange(var6, var7, var6.length));
    }
  }
  public static final void glReadPixelsub(int var0, int var1, int var2, int var3, int var4, int var5, byte[] var6, int var7) {
    int __len_bb = var6.length - var7;

    java.nio.ByteBuffer __buf_bb = org.lwjgl.system.MemoryUtil.memAlloc(__len_bb);

    try { __buf_bb.put(var6, var7, __len_bb); __buf_bb.flip();

      GL11.glReadPixels(var0, var1, var2, var3, var4, var5, __buf_bb);

    } finally { org.lwjgl.system.MemoryUtil.memFree(__buf_bb); }
  }
  public static final void glDrawPixelsi(int var0, int var1, int var2, int var3, int[] var4, int var5) {
    if (var5 == 0) {
      GL11.glDrawPixels(var0, var1, var2, var3, var4);
    } else {
      if (var5 == 0) GL11.glDrawPixels(var0, var1, var2, var3, var4);
      else GL11.glDrawPixels(var0, var1, var2, var3, java.util.Arrays.copyOfRange(var4, var5, var4.length));
    }
  }
  public static final void glDrawPixelsub(int var0, int var1, int var2, int var3, byte[] var4, int var5) {
    int __len_bb = var4.length - var5;

    java.nio.ByteBuffer __buf_bb = org.lwjgl.system.MemoryUtil.memAlloc(__len_bb);

    try { __buf_bb.put(var4, var5, __len_bb); __buf_bb.flip();

      GL11.glDrawPixels(var0, var1, var2, var3, __buf_bb);

    } finally { org.lwjgl.system.MemoryUtil.memFree(__buf_bb); }
  }

  // --- Multitexture (GL13 core, name keeps non-suffixed because client uses core names) ---

  public static final void glActiveTexture(int var0) { GL13.glActiveTexture(var0); }
  public static final void glClientActiveTexture(int var0) { GL13.glClientActiveTexture(var0); }
  public static final void glMultiTexCoord2f(int var0, float var1, float var2) { GL13.glMultiTexCoord2f(var0, var1, var2); }
  public static final void glMultiTexCoord2i(int var0, int var1, int var2) { GL13.glMultiTexCoord2i(var0, var1, var2); }
  public static final void glMultiTexCoord3i(int var0, int var1, int var2, int var3) { GL13.glMultiTexCoord3i(var0, var1, var2, var3); }

  // --- ARB Vertex Buffer Object (array-and-offset variants alongside the long-pointer ones above) ---

  public static final void glBindBufferARB(int var0, int var1) { ARBVertexBufferObject.glBindBufferARB(var0, var1); }
  public static final void glGenBuffersARB(int var0, int[] var1, int var2) {
    if (var0 <= 0) return;
    try (MemoryStack stack = MemoryStack.stackPush()) {
      IntBuffer buf = stack.mallocInt(var0);
      ARBVertexBufferObject.glGenBuffersARB(buf);
      for (int i = 0; i < var0; i++) var1[var2 + i] = buf.get(i);
    }
  }
  public static final void glDeleteBuffersARB(int var0, int[] var1, int var2) {
    if (var0 <= 0) return;
    try (MemoryStack stack = MemoryStack.stackPush()) {
      IntBuffer buf = stack.mallocInt(var0);
      for (int i = 0; i < var0; i++) buf.put(i, var1[var2 + i]);
      ARBVertexBufferObject.glDeleteBuffersARB(buf);
    }
  }
  public static final void glBufferDataARBub(int var0, int var1, byte[] var2, int var3, int var4) {
    if (var2 == null) { ARBVertexBufferObject.nglBufferDataARB(var0, var1, 0L, var4); return; }
    ByteBuffer buf = MemoryUtil.memAlloc(var1);
    try {
      buf.put(var2, var3, var1);
      buf.flip();
      ARBVertexBufferObject.glBufferDataARB(var0, buf, var4);
    } finally {
      MemoryUtil.memFree(buf);
    }
  }
  // Signature: glBufferSubDataARBub(target, offset, size, byte[] data, int dataOffset).
  // Upload exactly `size` bytes (var2), NOT the rest of the array — the original native
  // shim respects the explicit size argument and the obfuscated client passes byte[]
  // arrays larger than the upload size for many call sites.
  public static final void glBufferSubDataARBub(int var0, int var1, int var2, byte[] var3, int var4) {
    if (var3 == null || var2 <= 0) return;
    ByteBuffer buf = MemoryUtil.memAlloc(var2);
    try {
      buf.put(var3, var4, var2);
      buf.flip();
      ARBVertexBufferObject.glBufferSubDataARB(var0, var1, buf);
    } finally {
      MemoryUtil.memFree(buf);
    }
  }

  // --- ARB shader objects: native API uses long for handles; LWJGL uses int — narrow at the boundary ---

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
    ByteBuffer bb = ByteBuffer.allocateDirect(var2.length);
    bb.put(var2);
    bb.flip();
    long addr = MemoryUtil.memAddress(bb);
    long lenAddr = MemoryUtil.memAddress(stackInt(var2.length));
    long ptrAddr = MemoryUtil.memAddress(stackLong(addr));
    ARBShaderObjects.nglShaderSourceARB((int) var0, 1, ptrAddr, lenAddr);
  }

  public static final int glGetUniformLocationARB(long var0, String var2) {
    return ARBShaderObjects.glGetUniformLocationARB((int) var0, var2);
  }

  public static final void glUniform1iARB(int var0, int var1) { ARBShaderObjects.glUniform1iARB(var0, var1); }
  public static final void glUniform1fARB(int var0, float var1) { ARBShaderObjects.glUniform1fARB(var0, var1); }
  public static final void glUniform2fARB(int var0, float var1, float var2) { ARBShaderObjects.glUniform2fARB(var0, var1, var2); }
  public static final void glUniform3fARB(int var0, float var1, float var2, float var3) { ARBShaderObjects.glUniform3fARB(var0, var1, var2, var3); }
  public static final void glUniform4fARB(int var0, float var1, float var2, float var3, float var4) { ARBShaderObjects.glUniform4fARB(var0, var1, var2, var3, var4); }

  public static final void glUniformMatrix2fvARB(int var0, int var1, boolean var2, float[] var3, int var4) {
    if (var4 == 0) ARBShaderObjects.glUniformMatrix2fvARB(var0, var2, var3);
    else ARBShaderObjects.glUniformMatrix2fvARB(var0, var2, java.util.Arrays.copyOfRange(var3, var4, var3.length));
  }
  public static final void glUniformMatrix3fvARB(int var0, int var1, boolean var2, float[] var3, int var4) {
    if (var4 == 0) ARBShaderObjects.glUniformMatrix3fvARB(var0, var2, var3);
    else ARBShaderObjects.glUniformMatrix3fvARB(var0, var2, java.util.Arrays.copyOfRange(var3, var4, var3.length));
  }
  public static final void glUniformMatrix4fvARB(int var0, int var1, boolean var2, float[] var3, int var4) {
    if (var4 == 0) ARBShaderObjects.glUniformMatrix4fvARB(var0, var2, var3);
    else ARBShaderObjects.glUniformMatrix4fvARB(var0, var2, java.util.Arrays.copyOfRange(var3, var4, var3.length));
  }

  public static final void glGetObjectParameterivARB(long var0, int var2, int[] var3, int var4) {
    if (var4 == 0) {
      ARBShaderObjects.glGetObjectParameterivARB((int) var0, var2, var3);
    } else {
      ARBShaderObjects.glGetObjectParameterivARB((int) var0, var2, java.util.Arrays.copyOfRange(var3, var4, var3.length));
    }
  }
  public static final void glGetInfoLogARB(long var0, int var2, int[] var3, int var4, byte[] var5, int var6) {
    int logLen = var5.length - var6;
    try (MemoryStack stack = MemoryStack.stackPush()) {
      IntBuffer lengthBuf = stack.callocInt(var3.length - var4);
      ByteBuffer logBuf = MemoryUtil.memAlloc(logLen);
      try {
        ARBShaderObjects.glGetInfoLogARB((int) var0, lengthBuf, logBuf);
        for (int i = 0; i < lengthBuf.capacity(); i++) var3[var4 + i] = lengthBuf.get(i);
        logBuf.get(var5, var6, logLen);
      } finally {
        MemoryUtil.memFree(logBuf);
      }
    }
  }

  // --- ARB vertex program / assembly programs ---

  public static final int glGenProgramARB() { return ARBVertexProgram.glGenProgramsARB(); }
  public static final void glDeleteProgramARB(int var0) {
    ARBVertexProgram.glDeleteProgramsARB(new int[]{var0});
  }
  public static final void glBindProgramARB(int var0, int var1) { ARBVertexProgram.glBindProgramARB(var0, var1); }
  public static final void glProgramStringARB(int var0, int var1, String var2) {
    byte[] bytes = var2.getBytes();
    ByteBuffer bb = ByteBuffer.allocateDirect(bytes.length);
    bb.put(bytes);
    bb.flip();
    ARBVertexProgram.glProgramStringARB(var0, var1, bb);
  }
  public static final void glProgramRawARB(int var0, int var1, byte[] var2) {
    ByteBuffer bb = ByteBuffer.allocateDirect(var2.length);
    bb.put(var2);
    bb.flip();
    ARBVertexProgram.glProgramStringARB(var0, var1, bb);
  }
  public static final void glProgramLocalParameter4fARB(int var0, int var1, float var2, float var3, float var4, float var5) {
    ARBVertexProgram.glProgramLocalParameter4fARB(var0, var1, var2, var3, var4, var5);
  }
  public static final void glProgramLocalParameter4fvARB(int var0, int var1, float[] var2, int var3) {
    if (var3 == 0) ARBVertexProgram.glProgramLocalParameter4fvARB(var0, var1, var2);
    else ARBVertexProgram.glProgramLocalParameter4fvARB(var0, var1, java.util.Arrays.copyOfRange(var2, var3, var2.length));
  }
  public static final void glGetProgramivARB(int var0, int var1, int[] var2, int var3) {
    if (var3 == 0) ARBVertexProgram.glGetProgramivARB(var0, var1, var2);
    else ARBVertexProgram.glGetProgramivARB(var0, var1, java.util.Arrays.copyOfRange(var2, var3, var2.length));
  }

  // --- ARB draw buffers (multiple render targets) ---

  public static final void glDrawBuffersARB(int var0, int[] var1, int var2) {
    if (var2 == 0 && var1.length == var0) {
      ARBDrawBuffers.glDrawBuffersARB(var1);
    } else {
      if (var2 == 0) ARBDrawBuffers.glDrawBuffersARB(var1);
      else ARBDrawBuffers.glDrawBuffersARB(java.util.Arrays.copyOfRange(var1, var2, var1.length));
    }
  }

  // --- EXT framebuffer object / multisample / blit ---

  public static final void glBindFramebufferEXT(int var0, int var1) { EXTFramebufferObject.glBindFramebufferEXT(var0, var1); }
  public static final void glBindRenderbufferEXT(int var0, int var1) { EXTFramebufferObject.glBindRenderbufferEXT(var0, var1); }
  public static final void glGenFramebuffersEXT(int var0, int[] var1, int var2) {
    if (var0 <= 0) return;
    try (MemoryStack stack = MemoryStack.stackPush()) {
      IntBuffer buf = stack.mallocInt(var0);
      EXTFramebufferObject.glGenFramebuffersEXT(buf);
      for (int i = 0; i < var0; i++) var1[var2 + i] = buf.get(i);
    }
  }
  public static final void glDeleteFramebuffersEXT(int var0, int[] var1, int var2) {
    if (var0 <= 0) return;
    try (MemoryStack stack = MemoryStack.stackPush()) {
      IntBuffer buf = stack.mallocInt(var0);
      for (int i = 0; i < var0; i++) buf.put(i, var1[var2 + i]);
      EXTFramebufferObject.glDeleteFramebuffersEXT(buf);
    }
  }
  public static final void glGenRenderbuffersEXT(int var0, int[] var1, int var2) {
    if (var0 <= 0) return;
    try (MemoryStack stack = MemoryStack.stackPush()) {
      IntBuffer buf = stack.mallocInt(var0);
      EXTFramebufferObject.glGenRenderbuffersEXT(buf);
      for (int i = 0; i < var0; i++) var1[var2 + i] = buf.get(i);
    }
  }
  public static final void glDeleteRenderbuffersEXT(int var0, int[] var1, int var2) {
    if (var0 <= 0) return;
    try (MemoryStack stack = MemoryStack.stackPush()) {
      IntBuffer buf = stack.mallocInt(var0);
      for (int i = 0; i < var0; i++) buf.put(i, var1[var2 + i]);
      EXTFramebufferObject.glDeleteRenderbuffersEXT(buf);
    }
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

  // Helpers to materialise a single int / long onto a direct buffer for native pointer params.
  // Used only for glShaderSourceRawARB; kept private to avoid leaking utility into the public API.
  private static IntBuffer stackInt(int value) {
    IntBuffer buf = ByteBuffer.allocateDirect(4).order(java.nio.ByteOrder.nativeOrder()).asIntBuffer();
    buf.put(0, value);
    return buf;
  }

  private static java.nio.LongBuffer stackLong(long value) {
    java.nio.LongBuffer buf = ByteBuffer.allocateDirect(8).order(java.nio.ByteOrder.nativeOrder()).asLongBuffer();
    buf.put(0, value);
    return buf;
  }
}
