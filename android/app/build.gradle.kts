import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val repoRoot = rootProject.projectDir.parentFile
val rustTargetDir = repoRoot.resolve("target/aarch64-linux-android/debug")
val rustLib = rustTargetDir.resolve("libsonora_ffi.so")

val buildRustLib = tasks.register<Exec>("buildRustLib") {
    workingDir = repoRoot
    commandLine(
        "cargo", "build",
        "-p", "sonora-ffi",
        "--lib",
        "--target", "aarch64-linux-android",
    )
}

val copyRustLib = tasks.register<Copy>("copyRustLib") {
    dependsOn(buildRustLib)
    from(rustLib)
    into(layout.projectDirectory.dir("src/main/jniLibs/arm64-v8a"))
}

val generateUniffiBindings = tasks.register<Exec>("generateUniffiBindings") {
    dependsOn(buildRustLib)
    workingDir = repoRoot
    // Bypass desktop .cargo/config.toml `-fuse-ld=mold` when building the host bindgen binary.
    environment("CARGO_ENCODED_RUSTFLAGS", "")
    commandLine(
        "cargo", "run",
        "-p", "sonora-ffi",
        "--bin", "uniffi-bindgen",
        "--",
        "generate",
        "--no-format",
        "--language", "kotlin",
        "--out-dir", layout.projectDirectory.dir("src/main/java").asFile.absolutePath,
        rustLib.absolutePath,
    )
}

tasks.named("preBuild") {
    dependsOn(copyRustLib, generateUniffiBindings)
}

android {
    namespace = "io.github.pzwt4cc.sonora_android"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.pzwt4cc.sonora_android"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.51.1"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val media3Version = "1.6.1"

    implementation(platform("androidx.compose:compose-bom:2025.12.01"))
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-session:$media3Version")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("net.java.dev.jna:jna:5.14.0@aar")
}
