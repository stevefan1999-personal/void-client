/*
 * Mixed AWT + OpenGL demo (cube + sphere) on top of the void-client
 * pure-Java port (jaggl + jaclib). Mirrors the obfuscated RuneScape
 * build-634 architecture pattern:
 *
 *   - JFrame hosts an AWTGLCanvas (created via jaggl.OpenGL.createSurfaceCanvas)
 *   - A dedicated game thread drives makeCurrent / draw / swapBuffers
 *   - Mouse listeners on the canvas feed a camera state from the EDT
 *   - jaclib.memory.heap.NativeHeap allocates the sphere vertex storage,
 *     proving the jaclib path is reachable end-to-end (synthetic addresses
 *     resolve via NativeHeap.lookupBuffer the same way the real renderer
 *     uses them through jaggl.OpenGL.glBufferDataARBa)
 *
 * The same jar is the CheerpJ deployment target — see
 *   docs/research/08-browsercraft-cheerpj-architecture.md
 *   docs/research/09-cheerpj-native-extension-strategy.md
 */
package demo;

import java.awt.BorderLayout;
import java.awt.Canvas;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.event.MouseWheelEvent;
import java.awt.event.MouseWheelListener;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

import org.lwjgl.LWJGLException;
import org.lwjgl.input.Mouse;

import jaclib.memory.Stream;
import jaclib.memory.heap.NativeHeap;
import jaclib.memory.heap.NativeHeapBuffer;
import jaggl.OpenGL;

public final class CubeSphereDemo {

  // ---- Cross-thread state. Swing/AWT writes from the EDT (slider, button,
  // ---- mouse listeners); the render thread reads under no lock — primitive
  // ---- reads are atomic on JVMs we target and torn values cause at most one
  // ---- frame of lag. Same pattern the obfuscated client uses for input →
  // ---- render-state.
  private static volatile float camYaw   = 35.0f;
  private static volatile float camPitch = 25.0f;
  private static volatile float camDist  = 6.0f;
  private static volatile float fovDeg   = 60.0f;
  private static volatile boolean wireframe = false;
  private static volatile int   viewportW = 960;
  private static volatile int   viewportH = 600;
  private static volatile double fpsEMA = 0;          // exponential-moving FPS

  // ---- Sphere mesh in jaclib-allocated direct memory. Each vertex is
  // ---- (x, y, z) floats packed as int bits (Stream's writer encoding,
  // ---- matching how the obfuscated client streams vertex data into
  // ---- NativeHeap-backed VBO uploads).
  private static final int SPHERE_LAT = 24;
  private static final int SPHERE_LON = 36;
  private static NativeHeapBuffer sphereVerts;
  private static int sphereVertCount;

  public static void main(String[] args) throws Exception {
    SwingUtilities.invokeAndWait(CubeSphereDemo::buildUI);
  }

  private static void buildUI() {
    JFrame frame = new JFrame("void-client demo: cube + sphere via jaggl/jaclib");
    frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
    frame.getContentPane().setLayout(new BorderLayout());

    // Same factory the patched Applet_Sub1.method87 uses — produces an
    // AWTGLCanvas that the obfuscated client treats as its render surface.
    Canvas canvas = OpenGL.createSurfaceCanvas(frame);
    canvas.setSize(viewportW, viewportH);
    frame.getContentPane().add(canvas, BorderLayout.CENTER);

    // Sibling Swing controls — proves heavyweight AWTGLCanvas and lightweight
    // Swing widgets repaint independently in the same JFrame. The obfuscated
    // RuneScape client uses the same model: GL canvas in CENTER, Swing/AWT
    // chrome (logout button, login screen, debug overlay) wrapping it.
    JPanel controls = buildControlPanel();
    frame.getContentPane().add(controls, BorderLayout.EAST);

    JLabel status = new JLabel(" Drag canvas to orbit. Wheel to zoom. Sliders + checkbox drive GL state live. ");
    status.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
    frame.getContentPane().add(status, BorderLayout.SOUTH);

    installCameraListeners(canvas);

    frame.pack();
    frame.setLocationRelativeTo(null);
    frame.setVisible(true);

    Thread render = new Thread(() -> renderLoop(canvas), "void-demo-render");
    render.setDaemon(true);
    render.start();

    // Periodic Swing-side refresh of stats labels so EDT paints alongside
    // the GL canvas. Pure Swing repaint pump — no GL involvement.
    new javax.swing.Timer(250, e -> {
      JLabel info = (JLabel) controls.getClientProperty("info");
      if (info != null) {
        info.setText(String.format(
            "<html><b>Live state</b><br>Yaw: %.1f&deg;<br>Pitch: %.1f&deg;<br>"
                + "Dist: %.2f<br>FOV: %.0f&deg;<br>FPS: %.1f<br>"
                + "Sphere verts: %d<br>jaclib addr: 0x%s</html>",
            camYaw, camPitch, camDist, fovDeg, fpsEMA, sphereVertCount,
            sphereVerts == null ? "?" : Long.toHexString(sphereVerts.getAddress())));
      }
    }).start();
  }

  private static JPanel buildControlPanel() {
    JPanel p = new JPanel();
    p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    p.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
    p.setPreferredSize(new java.awt.Dimension(220, 600));

    p.add(boxLabel("Camera"));
    JButton reset = new JButton("Reset");
    reset.addActionListener(e -> { camYaw = 35.0f; camPitch = 25.0f; camDist = 6.0f; fovDeg = 60.0f; });
    p.add(reset);
    p.add(Box.createVerticalStrut(8));

    p.add(boxLabel("FOV (deg)"));
    JSlider fovSlider = new JSlider(30, 120, (int) fovDeg);
    fovSlider.addChangeListener(new ChangeListener() {
      @Override public void stateChanged(ChangeEvent e) { fovDeg = fovSlider.getValue(); }
    });
    p.add(fovSlider);
    p.add(Box.createVerticalStrut(8));

    p.add(boxLabel("Distance"));
    JSlider distSlider = new JSlider(20, 300, (int) (camDist * 10));
    distSlider.addChangeListener(new ChangeListener() {
      @Override public void stateChanged(ChangeEvent e) { camDist = distSlider.getValue() / 10.0f; }
    });
    p.add(distSlider);
    p.add(Box.createVerticalStrut(8));

    JCheckBox wf = new JCheckBox("Wireframe");
    wf.addActionListener(e -> wireframe = wf.isSelected());
    p.add(wf);
    p.add(Box.createVerticalStrut(12));

    JLabel info = new JLabel(" ");
    info.setVerticalAlignment(JLabel.TOP);
    p.putClientProperty("info", info);
    p.add(info);
    p.add(Box.createVerticalGlue());
    return p;
  }

  private static JLabel boxLabel(String text) {
    JLabel l = new JLabel(text);
    l.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
    return l;
  }

  private static void installCameraListeners(Canvas canvas) {
    final int[] dragStart = { -1, -1 };
    final float[] dragBase = { 0, 0 };

    canvas.addMouseListener(new MouseAdapter() {
      @Override public void mousePressed(MouseEvent e) {
        dragStart[0] = e.getX();
        dragStart[1] = e.getY();
        dragBase[0] = camYaw;
        dragBase[1] = camPitch;
      }
      @Override public void mouseReleased(MouseEvent e) {
        dragStart[0] = -1;
      }
    });

    canvas.addMouseMotionListener(new MouseMotionAdapter() {
      @Override public void mouseDragged(MouseEvent e) {
        if (dragStart[0] < 0) return;
        float dx = e.getX() - dragStart[0];
        float dy = e.getY() - dragStart[1];
        camYaw   = dragBase[0] + dx * 0.4f;
        camPitch = clamp(dragBase[1] + dy * 0.4f, -89.0f, 89.0f);
      }
    });

    canvas.addMouseWheelListener(new MouseWheelListener() {
      @Override public void mouseWheelMoved(MouseWheelEvent e) {
        camDist = clamp(camDist + e.getWheelRotation() * 0.5f, 2.0f, 30.0f);
      }
    });

    canvas.addComponentListener(new java.awt.event.ComponentAdapter() {
      @Override public void componentResized(java.awt.event.ComponentEvent e) {
        viewportW = Math.max(1, canvas.getWidth());
        viewportH = Math.max(1, canvas.getHeight());
      }
    });
  }

  // ----- Render thread -----

  private static void renderLoop(Canvas canvas) {
    OpenGL gl = new OpenGL();
    gl.init(canvas, 8, 8, 8, 24, 0, 0);

    // Allocate sphere via jaclib — this is the same allocation path the
    // obfuscated client uses for VBO staging buffers; we just don't bind
    // the result to a VBO here (keeps the demo within fixed-function GL).
    buildSphereInJaclib();

    long lastFrame = System.nanoTime();
    int waitTicks = 0;
    boolean mouseInited = false;
    final boolean cheerpJ = OpenGL.isCheerpJRuntime();
    while (true) {
      if (!gl.b()) {                  // makeCurrent (retry-on-fail like ha_Sub2:2135)
        // Under CheerpJ the JAWT peer_info isn't ready until the EDT paints
        // the canvas at least once. Backoff so we don't spin a CPU.
        waitTicks++;
        if (waitTicks == 50) System.out.println("[demo] waiting for GL context…");
        sleep(20);
        continue;
      }
      if (waitTicks > 0) {
        System.out.println("[demo] GL context ready after " + waitTicks + " retries");
        waitTicks = 0;
      }
      // Under CheerpJ Display has its own X11 input grab, so AWT mouse
      // listeners on the parent canvas don't fire. Poll org.lwjgl.input.Mouse
      // and translate to our camera state. On desktop AWTGLCanvas mode the
      // listeners installed in installCameraListeners are authoritative —
      // skip Mouse there.
      if (cheerpJ) {
        if (!mouseInited) {
          try {
            Mouse.create();
            System.out.println("[demo] Mouse.create OK; created=" + Mouse.isCreated()
                + " buttons=" + Mouse.getButtonCount());
            mouseInited = true;
          } catch (LWJGLException e) {
            System.err.println("[demo] Mouse.create: " + e);
          }
        }
        if (mouseInited) pollLwjglMouse();
      }
      try { drawFrame(); }
      catch (Throwable t) {
        System.err.println("[demo] drawFrame: " + t);
        t.printStackTrace();
      }
      gl.swapBuffers();

      long now = System.nanoTime();
      long elapsed = now - lastFrame;
      lastFrame = now;
      double inst = elapsed > 0 ? 1.0e9 / elapsed : 0;
      fpsEMA = fpsEMA == 0 ? inst : fpsEMA * 0.9 + inst * 0.1;
      long target = 16_000_000L;      // ~60 fps cap
      if (elapsed < target) sleep((int) ((target - elapsed) / 1_000_000L));
    }
  }

  private static void drawFrame() {
    int w = viewportW, h = viewportH;
    OpenGL.glViewport(0, 0, w, h);
    OpenGL.glClearColor(0.07f, 0.09f, 0.12f, 1.0f);
    OpenGL.glClear(0x4100);          // GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT
    OpenGL.glEnable(0x0B71);         // GL_DEPTH_TEST

    // glPolygonMode is a no-op under WebGL ES 2.0 (gl4es target). Wireframe
    // is implemented inside drawCube/drawSphere by emitting GL_LINES /
    // GL_LINE_STRIP geometry directly when the toggle is on.

    // Projection: live FOV from Swing slider, aspect = w/h, near=0.1, far=100.
    float aspect = (float) w / Math.max(1, h);
    float fovY = fovDeg * (float) Math.PI / 180.0f;
    float f = 1.0f / (float) Math.tan(fovY * 0.5f);
    float nearZ = 0.1f, farZ = 100.0f;
    float[] proj = {
        f / aspect, 0, 0, 0,
        0,          f, 0, 0,
        0, 0, (farZ + nearZ) / (nearZ - farZ),                  -1,
        0, 0, (2.0f * farZ * nearZ) / (nearZ - farZ),            0
    };
    OpenGL.glMatrixMode(0x1701);     // GL_PROJECTION
    OpenGL.glLoadIdentity();
    OpenGL.glLoadMatrixf(proj, 0);

    // View: orbit camera around origin via yaw/pitch/dist.
    OpenGL.glMatrixMode(0x1700);     // GL_MODELVIEW
    OpenGL.glLoadIdentity();
    OpenGL.glTranslatef(0, 0, -camDist);
    OpenGL.glRotatef(camPitch, 1, 0, 0);
    OpenGL.glRotatef(camYaw,   0, 1, 0);

    drawAxes();
    drawCube(-1.6f, 0, 0);
    drawSphere(1.6f, 0, 0, 1.0f);
  }

  private static void drawAxes() {
    OpenGL.glDisable(0x0B50);        // GL_LIGHTING
    OpenGL.glLineWidth(2.0f);
    OpenGL.glBegin(0x0001);          // GL_LINES
    OpenGL.glColor3f(1, 0, 0); OpenGL.glVertex3f(0, 0, 0); OpenGL.glVertex3f(3, 0, 0);
    OpenGL.glColor3f(0, 1, 0); OpenGL.glVertex3f(0, 0, 0); OpenGL.glVertex3f(0, 3, 0);
    OpenGL.glColor3f(0, 0, 1); OpenGL.glVertex3f(0, 0, 0); OpenGL.glVertex3f(0, 0, 3);
    OpenGL.glEnd();
  }

  private static long animStartNanos = System.nanoTime();

  private static void drawCube(float cx, float cy, float cz) {
    OpenGL.glPushMatrix();
    OpenGL.glTranslatef(cx, cy, cz);
    // Spin: 45°/s yaw, 30°/s pitch, 15°/s roll. Animation independent of
    // the orbiting camera so dragging does not freeze the spin.
    float t = (System.nanoTime() - animStartNanos) * 1e-9f;
    OpenGL.glRotatef(t * 45.0f, 0, 1, 0);
    OpenGL.glRotatef(t * 30.0f, 1, 0, 0);
    OpenGL.glRotatef(t * 15.0f, 0, 0, 1);
    if (wireframe) {
      // Emit cube edges as GL_LINES. gl4es under CheerpJ ignores
      // glPolygonMode(GL_LINE) because WebGL ES 2.0 has no polygon-fill
      // mode toggle — explicit line geometry is the portable path.
      OpenGL.glColor3f(0.9f, 0.95f, 1.0f);
      OpenGL.glBegin(0x0001);        // GL_LINES
      cubeEdge(-1,-1,-1,  1,-1,-1); cubeEdge( 1,-1,-1,  1,-1, 1);
      cubeEdge( 1,-1, 1, -1,-1, 1); cubeEdge(-1,-1, 1, -1,-1,-1);
      cubeEdge(-1, 1,-1,  1, 1,-1); cubeEdge( 1, 1,-1,  1, 1, 1);
      cubeEdge( 1, 1, 1, -1, 1, 1); cubeEdge(-1, 1, 1, -1, 1,-1);
      cubeEdge(-1,-1,-1, -1, 1,-1); cubeEdge( 1,-1,-1,  1, 1,-1);
      cubeEdge( 1,-1, 1,  1, 1, 1); cubeEdge(-1,-1, 1, -1, 1, 1);
      OpenGL.glEnd();
    } else {
      OpenGL.glBegin(0x0004);        // GL_TRIANGLES
      cubeFaceTri(0.9f, 0.2f, 0.2f,  1,-1,-1,  1, 1,-1,  1, 1, 1,  1,-1, 1);  // +X red
      cubeFaceTri(0.2f, 0.8f, 0.9f, -1,-1, 1, -1, 1, 1, -1, 1,-1, -1,-1,-1);  // -X cyan
      cubeFaceTri(0.3f, 0.9f, 0.3f, -1, 1,-1, -1, 1, 1,  1, 1, 1,  1, 1,-1);  // +Y green
      cubeFaceTri(0.9f, 0.3f, 0.8f, -1,-1, 1, -1,-1,-1,  1,-1,-1,  1,-1, 1);  // -Y magenta
      cubeFaceTri(0.95f,0.85f,0.2f, -1,-1, 1,  1,-1, 1,  1, 1, 1, -1, 1, 1);  // +Z yellow
      cubeFaceTri(0.55f,0.25f,0.85f, 1,-1,-1, -1,-1,-1, -1, 1,-1,  1, 1,-1);  // -Z purple
      OpenGL.glEnd();
    }
    OpenGL.glPopMatrix();
  }

  private static void cubeEdge(float x0, float y0, float z0, float x1, float y1, float z1) {
    OpenGL.glVertex3f(x0, y0, z0); OpenGL.glVertex3f(x1, y1, z1);
  }

  private static void cubeFaceTri(float r, float g, float b,
      float x0, float y0, float z0, float x1, float y1, float z1,
      float x2, float y2, float z2, float x3, float y3, float z3) {
    OpenGL.glColor3f(r, g, b);
    OpenGL.glVertex3f(x0, y0, z0); OpenGL.glVertex3f(x1, y1, z1); OpenGL.glVertex3f(x2, y2, z2);
    OpenGL.glVertex3f(x0, y0, z0); OpenGL.glVertex3f(x2, y2, z2); OpenGL.glVertex3f(x3, y3, z3);
  }

  // ---- Sphere streamed from jaclib NativeHeap memory.
  // Each lat band emits a triangle strip; the (x,y,z) of every emitted
  // vertex is read back from NativeHeap.lookupBuffer using the synthetic
  // address — the same round-trip jaggl uses for glBufferDataARBa.

  private static void buildSphereInJaclib() {
    int floatsPerVertex = 3;
    int verts = (SPHERE_LAT + 1) * (SPHERE_LON + 1);
    int bytes = verts * floatsPerVertex * 4;
    NativeHeap heap = new NativeHeap(bytes);
    sphereVerts = heap.a(bytes, true);

    // jaclib.memory.Stream over the NativeHeapBuffer's underlying ByteBuffer
    // would be the production path; for a self-contained demo we resolve
    // the synthetic address back to its ByteBuffer and write floats directly.
    ByteBuffer bb = NativeHeap.lookupBuffer(sphereVerts.getAddress());
    bb.order(ByteOrder.nativeOrder()).clear();

    for (int i = 0; i <= SPHERE_LAT; i++) {
      double lat = Math.PI * (-0.5 + (double) i / SPHERE_LAT);
      float y = (float) Math.sin(lat);
      float r = (float) Math.cos(lat);
      for (int j = 0; j <= SPHERE_LON; j++) {
        double lon = 2.0 * Math.PI * (double) j / SPHERE_LON;
        bb.putFloat(r * (float) Math.cos(lon));
        bb.putFloat(y);
        bb.putFloat(r * (float) Math.sin(lon));
      }
    }
    sphereVertCount = verts;

    // Sanity: round-trip a value through Stream.floatToRawIntBits to prove
    // jaclib.memory.Stream is on the classpath and fully Java.
    int bits = Stream.floatToRawIntBits(1.5f);
    System.out.println("[demo] jaclib OK: sphere=" + sphereVertCount
        + " vtx, addr=0x" + Long.toHexString(sphereVerts.getAddress())
        + ", Stream.floatToRawIntBits(1.5f)=0x" + Integer.toHexString(bits));
  }

  private static void drawSphere(float cx, float cy, float cz, float radius) {
    OpenGL.glPushMatrix();
    OpenGL.glTranslatef(cx, cy, cz);
    OpenGL.glScalef(radius, radius, radius);

    ByteBuffer bb = NativeHeap.lookupBuffer(sphereVerts.getAddress())
        .order(ByteOrder.nativeOrder());

    int stride = 3 * 4;
    int rowVerts = SPHERE_LON + 1;

    if (wireframe) {
      OpenGL.glColor3f(0.95f, 0.6f, 0.95f);
      // Latitude rings (parallels)
      for (int i = 0; i <= SPHERE_LAT; i++) {
        OpenGL.glBegin(0x0003);      // GL_LINE_STRIP
        for (int j = 0; j <= SPHERE_LON; j++) emit(bb, i * rowVerts + j, stride);
        OpenGL.glEnd();
      }
      // Longitude rings (meridians)
      for (int j = 0; j <= SPHERE_LON; j += 2) {
        OpenGL.glBegin(0x0003);      // GL_LINE_STRIP
        for (int i = 0; i <= SPHERE_LAT; i++) emit(bb, i * rowVerts + j, stride);
        OpenGL.glEnd();
      }
    } else {
      for (int i = 0; i < SPHERE_LAT; i++) {
        OpenGL.glBegin(0x0005);      // GL_TRIANGLE_STRIP
        float hue = (float) i / SPHERE_LAT;
        OpenGL.glColor3f(0.4f + 0.6f * hue, 0.3f + 0.5f * (1f - hue), 0.7f);
        for (int j = 0; j <= SPHERE_LON; j++) {
          emit(bb, (i)     * rowVerts + j, stride);
          emit(bb, (i + 1) * rowVerts + j, stride);
        }
        OpenGL.glEnd();
      }
    }
    OpenGL.glPopMatrix();
  }

  private static void emit(ByteBuffer bb, int vertexIndex, int stride) {
    int off = vertexIndex * stride;
    OpenGL.glVertex3f(bb.getFloat(off), bb.getFloat(off + 4), bb.getFloat(off + 8));
  }

  // ----- LWJGL mouse polling for CheerpJ mode -----

  // org.lwjgl.input.Mouse.getX/Y are bottom-up screen coords; we track
  // deltas across drag instead of absolute positions to avoid the flip.
  private static boolean mouseDragging = false;

  private static void pollLwjglMouse() {
    while (Mouse.next()) {
      int btn = Mouse.getEventButton();
      boolean down = Mouse.getEventButtonState();
      if (btn == 0) mouseDragging = down;
      int dWheel = Mouse.getEventDWheel();
      if (dWheel != 0) {
        // dWheel is in 120 units per notch; one notch ≈ 0.5 dist step.
        camDist = clamp(camDist - dWheel * 0.005f, 2.0f, 30.0f);
      }
    }
    if (mouseDragging) {
      // Mouse.getDX/getDY are framewise deltas (LWJGL drains them per call).
      float dx = Mouse.getDX();
      float dy = Mouse.getDY();
      if (dx != 0 || dy != 0) {
        camYaw += dx * 0.4f;
        camPitch = clamp(camPitch + dy * 0.4f, -89.0f, 89.0f);
      }
    } else {
      // Drain so accumulated deltas don't fire when drag resumes.
      Mouse.getDX(); Mouse.getDY();
    }
  }

  // ----- helpers -----

  private static float clamp(float v, float lo, float hi) {
    return v < lo ? lo : v > hi ? hi : v;
  }

  private static void sleep(int ms) {
    try { Thread.sleep(ms); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
  }
}
