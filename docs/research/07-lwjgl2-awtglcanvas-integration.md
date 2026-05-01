# 07 — LWJGL 2 `AWTGLCanvas` integration

## Why this replaces standalone `Display`

Earlier revisions of the LWJGL 2 port used `org.lwjgl.opengl.Display` as a standalone top-level window, with an input-pump thread bridging LWJGL `Mouse`/`Keyboard` polls back to the obfuscated client's hidden AWT canvas. That approach accumulated ~250 LOC of glue (input pump, focus bypass, viewport-scale hacks, reflection into static dim fields) and still did not produce adaptive UI.

`org.lwjgl.opengl.AWTGLCanvas` is the LWJGL 2 native answer to "embed GL inside an AWT canvas." It:
- extends `java.awt.Canvas` directly (so it IS the AWT canvas the obfuscated client passes around),
- implements `Drawable` (`makeCurrent`, `releaseContext`, `swapBuffers`, `setSwapInterval`),
- handles JAWT lock/unlock automatically across all platforms LWJGL 2 supports (Linux GLX, Windows WGL, macOS NSGL),
- resizes with the parent container via the standard AWT layout — no `componentResized` listeners required.

When wired up correctly, AWTGLCanvas turns the JFrame's content pane into the rendering surface. Combined with build-634's RESIZABLE screen mode (see `docs/research/06-build634-resizable-ui-mode.md`), the game becomes fully adaptive with no obfuscated-source edits.

## API surface (LWJGL 2.9.3)

From `javap -p org.lwjgl.opengl.AWTGLCanvas`:

```
public class AWTGLCanvas extends java.awt.Canvas implements DrawableLWJGL, ComponentListener, HierarchyListener {
  public AWTGLCanvas() throws LWJGLException;
  public AWTGLCanvas(PixelFormat) throws LWJGLException;
  public AWTGLCanvas(GraphicsDevice, PixelFormat) throws LWJGLException;
  public AWTGLCanvas(GraphicsDevice, PixelFormat, Drawable) throws LWJGLException;
  public AWTGLCanvas(GraphicsDevice, PixelFormat, Drawable, ContextAttribs) throws LWJGLException;

  public void  setPixelFormat(PixelFormatLWJGL) throws LWJGLException;
  public PixelFormatLWJGL getPixelFormat();
  public void  setSwapInterval(int);
  public void  setVSyncEnabled(boolean);
  public void  swapBuffers() throws LWJGLException;
  public boolean isCurrent() throws LWJGLException;
  public void  makeCurrent() throws LWJGLException;
  public void  releaseContext() throws LWJGLException;
  public final void destroy();

  public void addNotify();
  public void removeNotify();
  public final void paint(Graphics);
  protected void initGL();
  protected void paintGL();
  public void componentResized(ComponentEvent);
  public void hierarchyChanged(HierarchyEvent);
}
```

All `Display`-ish lifecycle methods are present as instance methods on the canvas. There is no global GL context — each `AWTGLCanvas` owns its context.

## Threading model

LWJGL's `AWTGLCanvas` documents two patterns:

### Pattern A — EDT-driven (intended use)
Subclass `AWTGLCanvas`, override `protected void paintGL()`, schedule `repaint()` from a timer. The framework makes the context current before `paintGL()` and releases it after, all on the EDT.

Doesn't fit the obfuscated client: it owns its own game-loop thread, calls `OpenGL.b()` (= `setSurface` = `makeCurrent`) explicitly, draws, calls `swapBuffers()`, repeats.

### Pattern B — external thread, manual binding
Public `makeCurrent()` and `swapBuffers()` are exposed precisely so any thread can bind. The obfuscated client's `b()` → `makeCurrent()`, `swapBuffers()` → `swapBuffers()`. EDT does nothing — we override `paintGL()` to a no-op so AWT's auto-paint cycle doesn't try to grab the context.

The catch: AWTGLCanvas's GL context is **created lazily**. Specifically, `addNotify()` (when added to a visible parent) creates the JAWT peer, and the first `paintGL()` invocation (from EDT) creates the GL context. If we never let EDT paint, the context is never created and the game thread's `makeCurrent()` throws.

Workaround: after adding the canvas to its parent, force one EDT paint. `paint(graphics)` is `final` and calls `paintGL()` internally; calling `awtCanvas.repaint()` then `Toolkit.getDefaultToolkit().sync()` (or `SwingUtilities.invokeAndWait` on a no-op runnable) flushes pending paint events. After that, `makeCurrent()` from the game thread works.

A cleaner alternative: poll `awtCanvas.getContext() != null` after `addNotify()` — but `getContext()` is private to LWJGL internals; exposing it requires reflection. We use the force-paint approach.

## Lifecycle mapping

| Obfuscated `OpenGL` API | AWTGLCanvas equivalent |
|---|---|
| `OpenGL.init(Canvas, ...)` | `new AWTGLCanvas(pixelFormat)`, replace the passed canvas in its parent, force a paint |
| `OpenGL.b()` (acquire) | `awtCanvas.makeCurrent()` |
| `OpenGL.a()` (release) | `awtCanvas.releaseContext()` |
| `OpenGL.swapBuffers()` | `awtCanvas.swapBuffers()` |
| `OpenGL.setSwapInterval(n)` | `awtCanvas.setSwapInterval(n)` |
| `OpenGL.surfaceResized(long)` | no-op (AWT layout drives canvas size) |
| `OpenGL.release()` | `awtCanvas.destroy()` |

`prepareSurface(Canvas)` / `releaseSurface(Canvas, long)` stay no-ops — they were JAWT-lock helpers in the native shim, not needed under AWTGLCanvas.

`setSurface(long)` becomes synonymous with `makeCurrent()` — the synthetic `peer` long stays as a sentinel for null checks in the obfuscated client.

## Canvas substitution

The obfuscated client constructs its own `Canvas_Sub1` inside `Applet_Sub1.method184` and stores it in the static field `Class305.aCanvas3869`. It also passes the same canvas to `OpenGL.init(canvas, ...)`. We can't make `Canvas_Sub1` extend `AWTGLCanvas` without modifying obfuscated source.

Strategy:

1. In `OpenGL.init(canvas, ...)`:
   - Create `AWTGLCanvas` with the requested pixel format.
   - Get `canvas.getParent()` (the Loader's `aJPanel3`, layout = `BorderLayout`).
   - Save the index of `canvas` in the parent and copy all listeners (`KeyListener`, `MouseListener`, `MouseMotionListener`, `MouseWheelListener`, `FocusListener`, `ComponentListener`) from `canvas` to the AWTGLCanvas.
   - On the EDT: `parent.remove(canvas); parent.add(awtCanvas, BorderLayout.CENTER); parent.revalidate();`
   - Reflect `Class305.aCanvas3869 = awtCanvas` so subsequent `setSize`/`requestFocus` calls reach the new canvas.
   - Force one paint so the GL context is initialized.
2. In `OpenGL.release()`:
   - Restore the original canvas (or just destroy the AWTGLCanvas; the obfuscated client calls release on shutdown anyway).

Listener migration: the obfuscated client's `Canvas_Sub1` constructor likely registers `this` as its own focus/component listener. After substitution the AWTGLCanvas hosts those listeners and they fire on real AWT events. No input pump needed.

## Resize → mode 2 → adaptive UI

Once the AWTGLCanvas is in the JFrame's content pane:
- User drags JFrame edge → BorderLayout resizes content pane → AWTGLCanvas resized → `componentResized` fires.
- Screen mode 2 (set via `Class85.method830(2, -1, (byte) 102, false, -1)`) makes `Class215.method1580` defer to `Class286_Sub5.method2158`, which reads `Class272.anInt3473 = container.getSize().width` per frame.
- `Class272.anInt3473` flows to `Class321.anInt4017` (the canvas-width source-of-truth) which the engine uses for UI layout, viewport set, mouse picking, and FBO render targets.

End result: `glViewport(0, 0, container.getWidth(), container.getHeight())` is what the obfuscated renderer issues, the AWTGLCanvas-backed default framebuffer is exactly that size, and UI elements lay themselves out around the new edges.

## Caveats / known landmines

- **JFrame must stay visible.** Hiding the JFrame (the previous Loader did this once standalone Display was up) destroys the JAWT peer and the GL context. Drop `Loader.watchForDisplay()` entirely.
- **AWTGLCanvas.paint()` is `final`.** Cannot override paint(); only paintGL(). Override paintGL to a no-op so EDT paint cycles don't compete with the game thread for the context.
- **Mode switch must happen after the engine boots.** `Class85.method830` calls into the renderer; calling it during `Loader.startClient()` before `client.init()` finishes will NPE. Trigger it from inside `OpenGL.init()` AFTER the canvas substitution, or attach a one-shot listener.
- **Linux: requires libjawt.so.** LWJGL 2's `AWTGLCanvas` JNI calls into JAWT; on JDK 21+ JAWT lives in `$JAVA_HOME/lib/libjawt.so` and is present by default. No special flags.
- **`Display.create()` and `AWTGLCanvas` are mutually exclusive at runtime.** LWJGL 2 supports either as a global GL surface but not both. The native extraction in `OpenGL.<clinit>` still runs because `org.lwjgl.Sys.<clinit>` triggers when AWTGLCanvas is loaded — it loads `liblwjgl.so` regardless of which surface API we end up using.

## Implementation status

This document is the foundation. The implementation lands in:
- `nativeport/src/main/java/jaggl/OpenGL.java` (rewrite)
- `client/src/Loader.java` (drop `watchForDisplay`)
- See `DESIGN.md § Phase 1 (revised)` for the integration checklist.
