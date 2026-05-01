plugins {
    `java-library`
}

group = "world.gregs.void.nativeport"
version = "1.0.0"

repositories {
    mavenCentral()
}

val lwjglVersion = "3.3.5"
val lwjglNatives = "natives-linux"

dependencies {
    api(platform("org.lwjgl:lwjgl-bom:$lwjglVersion"))
    api("org.lwjgl:lwjgl")
    api("org.lwjgl:lwjgl-opengl")
    runtimeOnly("org.lwjgl:lwjgl::$lwjglNatives")
    runtimeOnly("org.lwjgl:lwjgl-opengl::$lwjglNatives")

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
