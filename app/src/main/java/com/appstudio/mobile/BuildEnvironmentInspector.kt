package com.appstudio.mobile

import java.io.File

/**
 * Reports local toolchain file availability and Unix executable permission.
 * This is a filesystem preflight only; it does not prove Android/ARM64 ABI compatibility.
 */
data class BuildRequirement(
    val label: String,
    val path: String,
    val present: Boolean,
    val requiresExecutable: Boolean = false,
    val executable: Boolean = true
) {
    val satisfied: Boolean
        get() = present && (!requiresExecutable || executable)
}

data class BuildEnvironmentReport(
    val requirements: List<BuildRequirement>,
    val availableBytes: Long
) {
    val readyByPresence: Boolean
        get() = requirements.all { it.satisfied } &&
            availableBytes >= BuildEnvironmentInspector.MIN_FREE_BYTES

    val missing: List<BuildRequirement>
        get() = requirements.filterNot { it.satisfied }

    val hasEnoughSpace: Boolean
        get() = availableBytes >= BuildEnvironmentInspector.MIN_FREE_BYTES

    fun toPersianSummary(): String = buildString {
        appendLine("بررسی فایل‌های ابزار ساخت آفلاین")
        requirements.forEach { requirement ->
            appendLine("${if (requirement.satisfied) "✓" else "✗"} ${requirement.label}")
            if (requirement.present && requirement.requiresExecutable && !requirement.executable) {
                appendLine("  مجوز اجرا وجود ندارد: ${requirement.path}")
            }
        }
        appendLine("فضای آزاد: ${availableBytes / (1024L * 1024L)} مگابایت")
        if (!hasEnoughSpace) {
            append("فضای آزاد کافی نیست؛ حداقل ۳ گیگابایت لازم است.")
        } else if (missing.isEmpty()) {
            append("فایل‌ها و مجوزهای پایه پیدا شدند؛ سازگاری ABI و اجرای واقعی ابزارها هنوز باید آزمایش شود.")
        } else {
            append("موتور ساخت آفلاین هنوز آماده نیست؛ اجزای علامت‌خورده باید در حافظه محلی فراهم شوند.")
        }
    }
}

object BuildEnvironmentInspector {
    const val MIN_FREE_BYTES = 3L * 1024L * 1024L * 1024L

    private fun requirement(label: String, file: File, requiresExecutable: Boolean = false) =
        BuildRequirement(
            label = label,
            path = file.absolutePath,
            present = file.isFile || file.isDirectory,
            requiresExecutable = requiresExecutable,
            executable = file.canExecute()
        )

    private fun moduleRequirement(label: String, releaseFile: File, moduleName: String): BuildRequirement {
        val modules = if (releaseFile.isFile) {
            val match = Regex("""(?m)^MODULES="([^"]*)"$""").find(releaseFile.readText())
            match?.groupValues?.getOrNull(1)?.split(Regex("\\s+"))?.toSet().orEmpty()
        } else {
            emptySet()
        }
        return BuildRequirement(
            label = label,
            path = releaseFile.absolutePath,
            present = moduleName in modules
        )
    }

    fun inspect(filesDir: File, nativeLibraryDir: File, availableBytes: Long): BuildEnvironmentReport {
        val root = File(filesDir, "toolchain")
        val sdk = File(root, "android-sdk")
        val gradleHome = File(root, "gradle-user-home")
        val buildTools = File(sdk, "build-tools/35.0.0")
        val javaRuntime = File(nativeLibraryDir, "libappstudio_java.so")
        val jdk = File(root, "jdk")
        val gradle = File(root, "gradle/gradle-8.9/bin/gradle")
        val checks = listOf(
            requirement("محیط اجرای Java مخصوص Android/ARM64", javaRuntime, requiresExecutable = true),
            requirement("فایل ماژول‌های Java محلی", File(jdk, "lib/modules")),
            moduleRequirement("ماژول کامپایلر Java (jdk.compiler)", File(jdk, "release"), "jdk.compiler"),
            requirement("فایل ماژول کامپایلر Java", File(jdk, "jmods/jdk.compiler.jmod")),
            requirement("Gradle 8.9 محلی", gradle, requiresExecutable = true),
            requirement("Android SDK Platform 35", File(sdk, "platforms/android-35/android.jar")),
            requirement("ابزار AAPT2", File(buildTools, "aapt2"), requiresExecutable = true),
            requirement("ابزار D8", File(buildTools, "d8"), requiresExecutable = true),
            requirement("ابزار امضای APK", File(buildTools, "apksigner"), requiresExecutable = true),
            requirement("ابزار ZIP alignment", File(buildTools, "zipalign"), requiresExecutable = true),
            requirement("Android Gradle Plugin 8.7.3 cache", File(gradleHome, "caches/modules-2/files-2.1/com.android.tools.build/gradle/8.7.3"))
        )
        return BuildEnvironmentReport(checks, availableBytes)
    }
}
