plugins {
    `java-library`
}

group = "world.gregs.void.nativeport"
version = "1.0.0"

repositories {
    mavenCentral()
}

val lwjglVersion = "3.3.5"

// Bundle native blobs for every platform we want to ship. LWJGL picks the right
// one at runtime via the META-INF/<os>/<arch>/ dispatch table.
val lwjglNativesAll = listOf(
    "natives-linux",
    "natives-linux-arm64",
    "natives-windows",
    "natives-windows-arm64",
    "natives-macos",
    "natives-macos-arm64",
)

dependencies {
    api(platform("org.lwjgl:lwjgl-bom:$lwjglVersion"))
    api("org.lwjgl:lwjgl")
    api("org.lwjgl:lwjgl-opengl")
    // lwjgl-jawt provides org.lwjgl.system.jawt.JAWT used by lwjgl3-awt's PlatformGLCanvas
    // implementations. It's a JNI header binding (no per-platform native blob — it links
    // against the JRE's libjawt at runtime).
    api("org.lwjgl:lwjgl-jawt")
    lwjglNativesAll.forEach { classifier ->
        runtimeOnly("org.lwjgl:lwjgl::$classifier")
        runtimeOnly("org.lwjgl:lwjgl-opengl::$classifier")
    }

    api("org.lwjglx:lwjgl3-awt:0.2.3") {
        // lwjgl3-awt's POM declares an unresolved ${lwjgl.natives} classifier; supply our own.
        exclude(group = "org.lwjgl")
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
