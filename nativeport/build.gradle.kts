plugins {
    `java-library`
}

group = "world.gregs.void.nativeport"
version = "1.0.0"

repositories {
    mavenCentral()
}

// LWJGL 2.9.3 (legacy) — chosen for CheerpJ compatibility. CheerpJ's WebGL backend
// emulates the LWJGL 2 JNI surface; LWJGL 3's nXxx long-pointer + MemoryStack design
// does not translate to a WASM/WebGL host. The lwjgl-platform artifact carries the
// per-OS .so/.dll/.dylib natives; one classifier per platform we ship, all bundled
// into the shadowJar so the fat jar runs on any host.
val lwjglVersion = "2.9.3"
val lwjglNativesAll = listOf("natives-linux", "natives-windows", "natives-osx")

dependencies {
    api("org.lwjgl.lwjgl:lwjgl:$lwjglVersion")
    api("org.lwjgl.lwjgl:lwjgl_util:$lwjglVersion")
    lwjglNativesAll.forEach { classifier ->
        runtimeOnly("org.lwjgl.lwjgl:lwjgl-platform:$lwjglVersion:$classifier")
    }

    api("org.jcraft:jorbis:0.0.17")
}

java {
    sourceSets {
        main {
            java.srcDirs("src/main/java")
        }
    }
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(8))
    }
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:none", "-nowarn"))
}
