plugins {
    application
    id("com.gradleup.shadow") version "8.3.10"
}

group = "world.gregs.void"
version = "1.2.0"

repositories {
    mavenCentral()
}

dependencies {
    implementation(project(":nativeport"))
}

java {
    sourceSets {
        main {
            java.srcDirs("src")
            resources.srcDirs("resources")
        }
    }
    // Source/target stay at 8 because the obfuscated client uses APIs removed in JDK 9+
    // (Component.getPeer in Class134/Callback_Sub1, JSObject.getWindow in Class224,
    // sun.net.www.protocol.http.AuthenticationInfo in Class272_Sub2). Those paths are
    // browser/Windows-only and never reached on standalone Linux, but the bytecode
    // verifier still needs to resolve them. Toolchain bump to 21+ stays as a Phase 4
    // item once the obfuscated client gets a small surgical patch — see DESIGN.md D3.
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(8))
    }

    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

application {
    mainClass = "Loader"
}

tasks.shadowJar {
    archiveBaseName.set("void-client")
    archiveClassifier.set("")
    // Bundle LWJGL natives so the fat jar runs without external native libs.
    // Keep their META-INF/native-image directories merged.
    mergeServiceFiles()
    minimize {
        // Don't dead-strip LWJGL or JOrbis — they're called via reflection / native bridges
        // and shadowJar's reachability scan does not see those edges.
        exclude(dependency("org.lwjgl:.*:.*"))
        exclude(dependency("org.lwjglx:.*:.*"))
        exclude(dependency("org.jcraft:jorbis:.*"))
    }
}

// JDK 21+ runtime image produced by jlink — replaces the historical bundled 32-bit JRE.
// `./gradlew :client:jlinkBundle` writes a self-contained runtime under build/dist/void-bundle/.
tasks.register<Zip>("bundleApp") {
    dependsOn(tasks.named("shadowJar"))

    archiveFileName.set("void-bundle.zip")
    destinationDirectory.set(layout.buildDirectory.dir("dist"))

    val shadowJar = tasks.shadowJar.get()
    from(shadowJar.archiveFile) {
        rename { "client.jar" }
        into("void-bundle")
    }
}