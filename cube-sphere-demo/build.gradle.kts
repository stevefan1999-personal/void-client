/*
 * Cube + sphere mixed AWT/OpenGL demo.
 *
 * Goal: validate that the pure-Java jaggl/jaclib port handles the same
 * AWTGLCanvas + game-thread render loop pattern that the obfuscated
 * RuneScape build-634 client uses, and that the resulting jar is shaped
 * exactly the same way Browsercraft's Minecraft jar is — so it drops into
 * a CheerpJ static site verbatim.
 *
 * Run: ./gradlew :cube-sphere-demo:run
 * Fat jar: ./gradlew :cube-sphere-demo:shadowJar
 */
plugins {
    `java`
    application
    id("com.github.johnrengelman.shadow") version "8.1.1"
}

group = "world.gregs.void.demo"
version = "1.0.0"

repositories {
    mavenCentral()
}

dependencies {
    implementation(project(":nativeport"))
}

java {
    toolchain {
        // Match CheerpJ's default JVM (Java 8). Demo must compile clean
        // under release-8 to prove deploy-readiness for the WASM JVM.
        languageVersion.set(JavaLanguageVersion.of(8))
    }
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

application {
    mainClass.set("demo.CubeSphereDemo")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:none", "-nowarn"))
}

tasks.named<JavaExec>("run") {
    // LWJGL 2 + AWT on a modern JDK requires explicit native-access opt-in
    // for org.lwjgl.Sys.<clinit>'s System.load call.
    jvmArgs = listOf("--enable-native-access=ALL-UNNAMED")
}

tasks.named<com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar>("shadowJar") {
    archiveBaseName.set("cube-sphere-demo")
    archiveClassifier.set("")
    // Do NOT minimize. shadowJar's minimize() strips the lwjgl-platform
    // jars because they contain no .class entries (only resources like
    // lwjgl64.dll / liblwjgl64.so / liblwjgl.dylib at the jar root).
    // Without those resources, OpenGL.<clinit>'s extractNatives can't find
    // the per-OS native to dump to the temp dir, and LWJGL's Sys.<clinit>
    // throws "no lwjgl64 in java.library.path" on desktop.
}
