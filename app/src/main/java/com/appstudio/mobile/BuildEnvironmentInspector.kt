package com.appstudio.mobile

import java.io.File

/**
 * Reports whether the locally provisioned Android build toolchain is present.
 * Presence does not prove that host tools are executable on Android/ARM64.
 */
data class BuildRequirement(
    val label: String,
    val path: String,
    val present: Boolean,
    val executable: Boolean = false
)

data class BuildEnvironmentReport(
    val requirements: List<BuildRequirement>,
    val availableBytes: Long
) {
    val readyByPresence: Boolean
        get() = requirements.all { it.present }

    val missing: List<BuildRequirement>
        get() = requirements.filterNot { it.present }

    fun toPersianSummary(): String = buildString {
        appendLine("بررسی ابزارهای ساخت محلی")
        requirements.forEach { appendLine("${if (it.present) "✓" else "✗"} ${it.label}") }
        appendLine("فضای آزاد: ${availableBytes / (1024L * 1024L)} مگابایت")
        if (missing.isEmpty()) {
            append("فایل‌های لازم پیدا شدند؛ سازگاری اجرایی ابزارها هنوز باید جداگانه آزمایش شود.")
        } else {
            append("موتور ساخت آفلاین هنوز آماده نیست؛ ابزارهای بالا باید به‌صورت محلی نصب و همراه نسخهٔ برنامه فراهم شوند.")
        }
    }
}

object BuildEnvironmentInspector {
    const val MIN_FREE_BYTES = 3L * 1024L * 1024L * 1024L

    fun inspect(filesDir: File, nativeLibraryDir: File, availableBytes: Long): BuildEnvironmentReport {
        val root = File(filesDir, "toolchain")
        val sdk = File(root, "android-sdk")
        val gradleHome = File(root, "gradle-user-home")
        val buildTools = File(sdk, "build-tools/35.0.0")
        val checks = listOf(
            BuildRequirement("محیط اجرای Java مخصوص Android/ARM64", File(nativeLibraryDir, "libappstudio_java.so").absolutePath, File(nativeLibraryDir, "libappstudio_java.so").isFile, true),
            BuildRequirement("Gradle 8.9 محلی", File(root, "gradle/gradle-8.9/bin/gradle").absolutePath, File(root, "gradle/gradle-8.9/bin/gradle").isFile, true),
            BuildRequirement("Android SDK Platform 35", File(sdk, "platforms/android-35/android.jar").absolutePath, File(sdk, "platforms/android-35/android.jar").isFile),
            BuildRequirement("ابزار AAPT2", File(buildTools, "aapt2").absolutePath, File(buildTools, "aapt2").isFile, true),
            BuildRequirement("ابزار D8", File(buildTools, "d8").absolutePath, File(buildTools, "d8").isFile),
            BuildRequirement("ابزار امضای APK", File(buildTools, "apksigner").absolutePath, File(buildTools, "apksigner").isFile, true),
            BuildRequirement("ابزار ZIP alignment", File(buildTools, "zipalign").absolutePath, File(buildTools, "zipalign").isFile, true),
            BuildRequirement("Android Gradle Plugin 8.7.3 cache", File(gradleHome, "caches/modules-2/files-2.1/com.android.tools.build/gradle/8.7.3").absolutePath, File(gradleHome, "caches/modules-2/files-2.1/com.android.tools.build/gradle/8.7.3").isDirectory)
        )
        return BuildEnvironmentReport(checks, availableBytes)
    }
}
