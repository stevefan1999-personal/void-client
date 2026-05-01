# 06 — Build-634 native resizable UI mode

## TL;DR

The obfuscated build-634 client has **first-class support for resizable UI** built into the engine. The viewport-stretch hack and `Class92.anInt1524` reflection writes attempted earlier are unnecessary — the engine has three screen modes (`FIXED`, `RESIZABLE`, `FULL_SCREEN`) and switching to `RESIZABLE` makes the UI rebuild itself from `Container.getSize()` every frame.

The only thing the pure-Java port needs to do is:
1. Provide an AWT canvas that genuinely tracks the JFrame's content-pane dimensions.
2. Switch the engine into screen-mode 2 at startup.

Neither requires touching obfuscated source.

## The three screen modes

`Class85.method830(int mode, int width, byte tag, boolean force, int height)` is the engine's screen-mode setter. Call sites observed:

| Source | Mode | Comment |
|---|---|---|
| `Class82.java:180` (`::wm1` debug command) | 1 = FIXED | hardcoded 765×503 (or 640×480) |
| `Class82.java:188` (`::wm2`) | 2 = RESIZABLE | container-driven layout |
| `Class82.java:197` (`::wm3`) | 3 = FULL_SCREEN | takes width/height args (e.g. 1024,768) |
| `Class164.java:271`, `Class348_Sub42_Sub8_Sub2.java:1265`, `Class66.java:811` | persisted preference | reads `Class316.aClass348_Sub51_3959.aClass239_Sub8_7227.method1751(-32350)` |

Default is 1 (FIXED) because the persisted preference defaults to 1.

The mode flows through `Class85.method830 → Class215.method1580` which dispatches:

```java
// Class215.method1580 (paraphrased, around line 49)
if (i_2_ == 1) {
    Class321.anInt4017 = Class92.anInt1524;                 // hardcoded 765
    Class348_Sub42_Sub8_Sub2.anInt10432 = ha_Sub2.anInt7666; // hardcoded 503
    Class348_Sub48.anInt7129 = (Class272.anInt3473 + -Class92.anInt1524) / 2;  // center offset
    Class335.anInt4167 = 0;
} else Class286_Sub5.method2158((byte) 56);
```

## RESIZABLE path: `Class286_Sub5.method2158`

```java
// Class286_Sub5.method2158, byte arg always 56 from method1580
int i_0_ = Class316.aClass348_Sub51_3959.aClass239_Sub8_7231.method1818(-32350); // sub-mode preference
if (i_0_ == 0) {
    // FULL-WINDOW: canvas spans the entire container
    Class348_Sub42_Sub8_Sub2.anInt10432 = Class348_Sub22.anInt6857;  // = container H
    Class321.anInt4017 = Class272.anInt3473;                          // = container W
    Class348_Sub48.anInt7129 = 0;                                     // no centering offset
    Class335.anInt4167 = 0;
} else if (i_0_ == 1) {
    // CLAMP TO 1024x768
    Class321.anInt4017 = Math.min(Class272.anInt3473, 1024);
    Class348_Sub42_Sub8_Sub2.anInt10432 = Math.min(Class348_Sub22.anInt6857, 768);
    Class348_Sub48.anInt7129 = (Class272.anInt3473 - Class321.anInt4017) / 2;
    Class335.anInt4167 = 0;
} else if (i_0_ == 2) {
    // CLAMP TO 800x600
    Class321.anInt4017 = Math.min(Class272.anInt3473, 800);
    Class348_Sub42_Sub8_Sub2.anInt10432 = Math.min(Class348_Sub22.anInt6857, 600);
    Class348_Sub48.anInt7129 = (Class272.anInt3473 - Class321.anInt4017) / 2;
    Class335.anInt4167 = 0;
}
```

Container width comes from `Class215`:

```java
// Class215.method1580, around line 40
container = (Class52.aFrame4904 == null)
    ? (Class93.anApplet1530 == null ? Class348_Sub40_Sub9.anApplet_Sub1_9169 : Class93.anApplet1530)
    : Class52.aFrame4904;
Class272.anInt3473 = container.getSize().width;
Class348_Sub22.anInt6857 = container.getSize().height;
```

i.e. it reads from the running `Applet` (or `JFrame` if running standalone). The Loader runs the client as a standalone `JFrame`, so `Class52.aFrame4904` is non-null and `getSize()` of that frame drives the canvas dim.

This call path runs **every frame** as part of the layout-recompute, so the engine continuously tracks the frame size. No reflection, no hacks needed.

## Canvas re-sizing

`Applet_Sub1.method184` (which sets up `Canvas_Sub1`) does:

```java
Class305.aCanvas3869 = new Canvas_Sub1(this);
container.add(Class305.aCanvas3869);
Class305.aCanvas3869.setSize(Class321.anInt4017, Class348_Sub42_Sub8_Sub2.anInt10432);
```

In RESIZABLE mode, `Class321.anInt4017 = Class272.anInt3473 = container.getSize().width`, so the canvas is set to fill the container. UI elements (chatbox, inventory, minimap) read from `Class321.anInt4017` and `Class348_Sub42_Sub8_Sub2.anInt10432` for their layout math, so they relayout naturally.

There is also `Class348_Sub48.anInt7129` (centering X-offset) which is 0 in RESIZABLE mode 0, non-zero in clamped modes 1/2. The render pipeline uses this offset when binding `glViewport`, so geometry stays correct under either policy.

## Why the prior `Class92.anInt1524` reflection didn't help

Two reasons:

1. **In FIXED mode (the default), the engine doesn't read `Class272.anInt3473` (container) for canvas dim** — it uses `Class92.anInt1524` directly. Setting `Class92.anInt1524 = 1280` did make the canvas 1280-wide, but other places in the engine (e.g. UI element coordinates that read from `Class321.anInt4017`) did get the new value... yet the actual GL viewport was still 765×503 because the obfuscated `oa.java` (renderer dispatcher) calls `OpenGL.glViewport` with values computed before our reflection write took effect on the very first frame, and after that we hit the JFrame-hidden-canvas issue described in the lean rewrite (`canvas.getWidth()` returning 0 made the viewport-scaling shim a no-op).
2. **Even if it had worked, FIXED mode's UI is centered, not stretched.** `Class348_Sub48.anInt7129 = (Class272.anInt3473 - Class92.anInt1524) / 2` — increasing `Class92.anInt1524` makes `anInt7129` go negative, causing rendering to clip off the left edge.

In RESIZABLE mode, `anInt7129 = 0` and `Class321.anInt4017 = Class272.anInt3473`, so everything stays consistent.

## Implementation requirements

To get adaptive UI, the pure-Java port needs to:

1. **Provide a real AWT canvas** sized by the JFrame layout. This is what `org.lwjgl.opengl.AWTGLCanvas` does — see `docs/research/07-lwjgl2-awtglcanvas-integration.md`.
2. **Switch to mode 2 at boot** by reflecting into `Class85.method830(int, int, byte, boolean, int)` and invoking `(2, -1, (byte) 102, false, -1)`. Optionally also write the persisted preference at `Class316.aClass348_Sub51_3959.aClass239_Sub8_7227` so the user doesn't see FIXED mode for one frame.

That's it. No viewport scaling, no `Class92.anInt1524` reflection, no input pump, no canvas substitution gymnastics.

## Verification anchor

To confirm screen mode at runtime: `Class348_Sub42_Sub12.method3229(-82)` returns the active mode (1/2/3). The `::wm2` chat command is also a manual trigger — typing it in the in-game chat will switch modes live.

## Open questions

- The persisted preference is stored where? `Class316.aClass348_Sub51_3959.aClass239_Sub8_7227` is the read path; the write path needs tracing if we want startup mode without a one-frame flicker.
- Does mode 2 require the JFrame to expose `getSize()` minus insets, or raw `getSize()`? Class215 uses raw `getSize()` for the applet path but subtracts insets for the JFrame path — verify on first launch.
