import org.gradle.api.tasks.testing.Test
import org.gradle.api.tasks.Exec

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val nativeProbeBuildDir = layout.buildDirectory.dir("generated/nativeProbe")
val nativeProbeJniLibsDir = nativeProbeBuildDir.map { it.dir("jniLibs") }
val nativeProbeExecutable = nativeProbeJniLibsDir.map { it.file("arm64-v8a/libappstudio_probe.so") }

val buildNativeProbe by tasks.registering(Exec::class) {
    val ndkVersion = "27.2.12479018"
    val ndkPath = providers.environmentVariable("ANDROID_NDK_HOME")
        .orElse(providers.environmentVariable("ANDROID_SDK_ROOT").orElse(providers.environmentVariable("ANDROID_HOME")).map { "$it/ndk/$ndkVersion" })
    val cmakeBuildDir = nativeProbeBuildDir.map { it.dir("cmake") }
    inputs.files(fileTree("../native-probe"))
    outputs.file(nativeProbeExecutable)

    doFirst {
        val ndk = ndkPath.orNull
            ?: throw GradleException("Android NDK $ndkVersion is required to build the debug native probe.")
        val toolchain = file("$ndk/build/cmake/android.toolchain.cmake")
        if (!toolchain.isFile) {
            throw GradleException("Android NDK toolchain not found: $toolchain")
        }
        val outputDir = nativeProbeJniLibsDir.get().dir("arm64-v8a").asFile
        outputDir.mkdirs()
        commandLine(
            "cmake",
            "-S", file("../native-probe").absolutePath,
            "-B", cmakeBuildDir.get().asFile.absolutePath,
            "-DCMAKE_TOOLCHAIN_FILE=${toolchain.absolutePath}",
            "-DANDROID_ABI=arm64-v8a",
            "-DANDROID_PLATFORM=android-24",
            "-DCMAKE_BUILD_TYPE=Release",
            "-DCMAKE_RUNTIME_OUTPUT_DIRECTORY=${outputDir.absolutePath}"
        )
    }

    doLast {
        exec {
            commandLine("cmake", "--build", cmakeBuildDir.get().asFile.absolutePath, "--config", "Release")
        }
    }
}

android.sourceSets.getByName("debug").jniLibs.srcDir(nativeProbeJniLibsDir)

tasks.configureEach {
    if (name == "mergeDebugJniLibFolders" || name == "mergeDebugNativeLibs") {
        dependsOn(buildNativeProbe)
    }
}
// Robolectric fetches instrumented Android SDK jars outside Gradle dependency resolution.
// GitHub runners can receive HTTP 429 for the large android-all-instrumented artifacts on
// Maven Central. Use Google's mirror, which Robolectric's own upstream CI also prioritizes
// for these SDK jars, to avoid rate-limited downloads during unit tests.
tasks.withType<Test>().configureEach {
    systemProperty(
        "robolectric.dependency.repo.url",
        "https://maven-central.storage-download.googleapis.com/maven2"
    )
}
android {
    namespace = "com.appstudio.mobile"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.appstudio.mobile"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures { compose = true }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(project(":build-engine"))
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.webkit:webkit:1.12.1")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
