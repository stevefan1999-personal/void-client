/*
 * Gradle wrapper for the CheerpJ Rust→WASM JNI proof of concept.
 *
 * Two outputs land in build/dist/:
 *   - libhello.wasm — Rust crate compiled to wasm32-unknown-unknown
 *   - hello.jar     — the demo.jni.Hello main class + native bindings
 *
 * Both get staged into browsercraft/static/jni/ for the SvelteKit demo
 * route at /jni-demo (see browsercraft/src/routes/jni-demo/).
 */
plugins {
    `java`
}

group = "world.gregs.void.cheerpj-jni"
version = "0.1.0"

java {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
    sourceSets {
        main {
            java.srcDirs("jvm/src/main/java")
        }
    }
    toolchain { languageVersion.set(JavaLanguageVersion.of(8)) }
}

val rustDir   = layout.projectDirectory
val wasmOut   = rustDir.file("target/wasm32-unknown-unknown/release/cheerpj_jni_demo.wasm")
val distDir   = layout.buildDirectory.dir("dist")
val staged    = layout.projectDirectory.dir("../browsercraft/static/jni")

val cargoBuild = tasks.register<Exec>("cargoBuild") {
    description = "Compile the Rust JNI lib to wasm32-unknown-unknown."
    workingDir = rustDir.asFile
    commandLine("cargo", "build", "--release", "--target", "wasm32-unknown-unknown")
    inputs.files(rustDir.dir("src").asFileTree)
    inputs.file(rustDir.file("Cargo.toml"))
    inputs.file(rustDir.file(".cargo/config.toml"))
    outputs.file(wasmOut)
}

val packageWasm = tasks.register<Copy>("packageWasm") {
    dependsOn(cargoBuild)
    from(wasmOut) { rename { "libhello.wasm" } }
    into(distDir)
}

tasks.named<Jar>("jar") {
    archiveBaseName.set("hello")
    archiveVersion.set("")
    destinationDirectory.set(distDir)
    manifest { attributes(mapOf("Main-Class" to "demo.jni.Hello")) }
}

val stage = tasks.register<Copy>("stage") {
    description = "Stage wasm + jar into browsercraft/static/jni/ for the dev server."
    dependsOn(packageWasm, "jar")
    from(distDir) { include("libhello.wasm", "hello.jar") }
    into(staged)
}

tasks.named("build") { dependsOn(stage) }
