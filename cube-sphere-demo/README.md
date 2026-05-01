# cube-sphere-demo

Mixed AWT + OpenGL demo proving the void-client pure-Java port (jaggl + jaclib) is shaped correctly for CheerpJ deployment.

## What it does

- Hosts an `org.lwjgl.opengl.AWTGLCanvas` inside a `JFrame`, created via `jaggl.OpenGL.createSurfaceCanvas` — same factory the patched `Applet_Sub1.method87` calls in the obfuscated client.
- A dedicated render thread drives `OpenGL.b()` / `OpenGL.swapBuffers()` (matching the obfuscated client's per-frame loop in `ha_Sub2`).
- The sphere mesh lives in `jaclib.memory.heap.NativeHeap` storage; `NativeHeap.lookupBuffer` resolves the synthetic address back to a `ByteBuffer` per frame, exactly the round-trip jaggl uses for `glBufferDataARBa`.
- Mouse drag orbits the camera; mouse wheel zooms.
- Cube uses fixed-function `glBegin(GL_QUADS)`; sphere uses `GL_TRIANGLE_STRIP` per latitude band.

## Run on desktop

```bash
./gradlew :cube-sphere-demo:run
# or, fat jar:
./gradlew :cube-sphere-demo:shadowJar
java --enable-native-access=ALL-UNNAMED -jar cube-sphere-demo/build/libs/cube-sphere-demo-1.0.0.jar
```

If startup logs `[demo] jaclib OK: sphere=900 vtx, addr=0x...` then jaclib is wired through correctly.

## Run in CheerpJ (browser, via the browsercraft submodule)

The `browsercraft/` submodule is set up as the SvelteKit dev host for browser testing. Layout (already in place):

```
browsercraft/static/
├── lwjgl/
│   ├── lwjgl-2.9.3.jar                   ← stock LWJGL 2 jar (md5 339e28b...)
│   └── libraries/
│       ├── liblwjgl.so                   ← CheerpJ auto-recompiles (mode A)
│       └── gl4es.wasm                    ← libGL.so.1 replacement (mode B)
└── void/
    └── cube-sphere-demo-1.0.0.jar        ← copy of our shadowJar output
```

Stage + serve:

```bash
./gradlew :cube-sphere-demo:shadowJar
cp cube-sphere-demo/build/libs/cube-sphere-demo-1.0.0.jar browsercraft/static/void/

cd browsercraft
npm install   # first run only
npm run dev
# open http://localhost:5173/demo
```

The route `/demo` resolves to `browsercraft/src/routes/demo/+page.svelte`, which mounts the `CubeSphereDemo` Svelte component at `browsercraft/src/lib/CubeSphereDemo.svelte`. That component drives `cheerpjInit({ libraries: { 'libGL.so.1': '/app/lwjgl/libraries/gl4es.wasm' }, … })` and then `cheerpjRunMain('demo.CubeSphereDemo', …)` against our staged jar — same JVM boot path Browsercraft uses for Minecraft.

## What this validates

- `jaggl.OpenGL.createSurfaceCanvas` works against an AWT canvas embedded in a real Swing parent.
- `OpenGL.init` → `ensureDisplayable` → `forceContextInit` boots the AWTGLCanvas peer reliably from a non-EDT thread.
- Game-thread `b()` + `swapBuffers` loop coexists with EDT-driven AWT events without deadlocking (the obfuscated client's exact threading model).
- `jaclib.memory.heap.NativeHeap` allocations and `NativeHeap.lookupBuffer` synthetic-address round-trip are usable from caller code.
- The fat jar shape matches what CheerpJ's `cheerpjRunMain` expects.

## What this does NOT validate (yet)

- Audio (we don't play sound).
- VBO / shader paths (`glBufferDataARBa`, ARB shader objects).
- Theora / video.
- Networking through a CheerpJ WebSocket bridge.

These are checkpoints for later phases — see `DESIGN.md` and `docs/research/09-cheerpj-native-extension-strategy.md`.
