import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val repoRoot = rootProject.projectDir.parentFile
val isReleaseBuild = gradle.startParameter.taskNames.any {
    it.contains("Release", ignoreCase = true)
}
val rustProfile = if (isReleaseBuild) "release" else "debug"
val rustTargetDir = repoRoot.resolve("target/aarch64-linux-android/$rustProfile")
val rustLib = rustTargetDir.resolve("libsonora_ffi.so")
val appVersionName = providers.gradleProperty("sonoraVersionName").orElse("0.1.0").get()
val appVersionCode = providers.gradleProperty("sonoraVersionCode").map(String::toInt).orElse(1).get()

val buildRustLib = tasks.register<Exec>("buildRustLib") {
    workingDir = repoRoot
    environment(
        "CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS",
        listOfNotNull(
            System.getenv("CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS")?.takeIf { it.isNotBlank() },
            "-C link-arg=-Wl,-z,max-page-size=16384",
        ).joinToString(" "),
    )
    val args = mutableListOf(
        "cargo", "build",
        "-p", "sonora-ffi",
        "--lib",
        "--target", "aarch64-linux-android",
    )
    if (isReleaseBuild) {
        args += "--release"
    }
    commandLine(args)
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
        versionCode = appVersionCode
        versionName = appVersionName

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        val ksPath = System.getenv("SONORA_KEYSTORE_PATH")
        if (!ksPath.isNullOrBlank()) {
            create("release") {
                storeFile = file(ksPath)
                storePassword = System.getenv("SONORA_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("SONORA_KEY_ALIAS")
                keyPassword = System.getenv("SONORA_KEY_PASSWORD")
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfigs.findByName("release")?.let { signingConfig = it }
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
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-session:$media3Version")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("net.java.dev.jna:jna:5.14.0@aar")
}
