# Void Client

Deobfuscated RuneScape build 634 (2010-12-14) client. The branch `feat/native-to-java-port`
replaces the JNI binding jar (`libs/clientlibs.jar`) with a pure-Java reimplementation
under `:nativeport` that targets LWJGL 3 (OpenGL) and JOrbis (Vorbis/Ogg). See
`ARCHITECTURE.md` and `DESIGN.md` for the system map and phased port plan.

## Requirements

- JDK 21 or newer (any 64-bit distribution; `vfox` users get the right JDK from
  `.vfox.toml` automatically). The historical 32-bit JRE constraint is gone — LWJGL 3
  needs a 64-bit JVM and a GL2-capable GPU.

## Build

```bash
./gradlew :client:shadowJar
```

The fat jar lands at `client/build/libs/void-client-1.2.0.jar`. It bundles LWJGL's
linux/x64 natives and the JOrbis runtime, so no extra native libraries are required.

## Run

```bash
java -jar client/build/libs/void-client-1.2.0.jar -ip 127.0.0.1 -p 43594
```

CLI flags (parsed in `Loader.java`): `-ip`/`--address`, `-p`/`--port`,
`-d`/`--debug`, `-t`/`--trace`. The client expects an emulator that speaks the
634 protocol on the supplied host/port.

## Cube + sphere demo (jaggl/jaclib smoke test)

`:cube-sphere-demo` is a minimum AWT + OpenGL project that exercises the
pure-Java `:nativeport` jaggl/jaclib surface end-to-end:
JFrame ⇄ AWTGLCanvas ⇄ jaggl.OpenGL ⇄ LWJGL 2.9.3 ⇄ libGL/gl4es.wasm.
Same threading model the obfuscated client uses; mixed Swing controls
beside the GL canvas (sliders, wireframe checkbox, live FPS label).

Run on desktop:

```bash
./gradlew :cube-sphere-demo:run
# or fat jar
./gradlew :cube-sphere-demo:shadowJar
java --enable-native-access=ALL-UNNAMED -jar cube-sphere-demo/build/libs/cube-sphere-demo-1.0.0.jar
```

Run in browser via the `browsercraft/` SvelteKit submodule + CheerpJ:

```bash
cp cube-sphere-demo/build/libs/cube-sphere-demo-1.0.0.jar browsercraft/static/void/
cd browsercraft && npm install && npm run dev
# open http://localhost:5173/demo
```

CheerpJ uses the same LWJGL 2.9.3 jar shipped at `browsercraft/static/lwjgl/`
and the `gl4es.wasm` WebGL backend that Browsercraft uses for Minecraft.
See `docs/research/08-browsercraft-cheerpj-architecture.md` and
`docs/research/09-cheerpj-native-extension-strategy.md`.
