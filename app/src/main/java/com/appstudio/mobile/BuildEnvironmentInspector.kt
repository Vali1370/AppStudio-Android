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
    val executable: Boolean = true,
    val blocking: Boolean = true
) {
    val satisfied: Boolean
        get() = present && (!requiresExecutable || executable)
}

data class BuildEnvironmentReport(
    val requirements: List<BuildRequirement>,
    val availableBytes: Long
) {
    val readyByPresence: Boolean
        get() = requirements.filter { it.blocking }.all { it.satisfied } &&
            availableBytes >= BuildEnvironmentInspector.MIN_FREE_BYTES

    val missing: List<BuildRequirement>
        get() = requirements.filter { it.blocking && !it.satisfied }

    val hasEnoughSpace: Boolean
        get() = availableBytes >= BuildEnvironmentInspector.MIN_FREE_BYTES

    fun toPersianSummary(): String = buildString {
        appendLine("بررسی فایل‌های ابزار ساخت آفلاین")
        requirements.forEach { requirement ->
            appendLine("${if (requirement.satisfied) "✓" else if (!requirement.blocking) "?" else "✗"} ${requirement.label}")
            if (!requirement.blocking && !requirement.present) {
                appendLine("  نامزد اختیاری است؛ اجرای آن روی Android هنوز تأیید نشده.")
            }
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
            executable = file.canExecute(),
            blocking = true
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
        val aapt2 = File(nativeLibraryDir, "libappstudio_aapt2.so")
        val zipalign = File(nativeLibraryDir, "libappstudio_zipalign.so")
        val jdk = File(root, "jdk")
        // Invoke Gradle's launcher through the Android/ARM64 JVM. Do not execute
        // the Gradle shell script from app-private storage on Android 14.
        val gradleLauncher = File(root, "gradle/gradle-8.9/lib/gradle-launcher-8.9.jar")
        val d8 = File(buildTools, "lib/d8.jar")
        val apksigner = File(buildTools, "lib/apksigner.jar")
        val checks = listOf(
            requirement("محیط اجرای Java مخصوص Android/ARM64", javaRuntime, requiresExecutable = true),
            requirement("فایل ماژول‌های Java محلی", File(jdk, "lib/modules")),
            moduleRequirement("ماژول کامپایلر Java (jdk.compiler)", File(jdk, "release"), "jdk.compiler"),
            requirement("فایل ماژول کامپایلر Java", File(jdk, "jmods/jdk.compiler.jmod")),
            requirement("راه‌انداز Gradle 8.9 برای اجرای JVM", gradleLauncher),
            requirement("Android SDK Platform 35", File(sdk, "platforms/android-35/android.jar")),
            requirement("ابزار بومی AAPT2 در مسیر nativeLibraryDir", aapt2, requiresExecutable = true),
            requirement("کتابخانه D8 برای اجرای JVM", d8),
            requirement("کتابخانه apksigner (نامزد؛ اجرای روی Android تأیید نشده)", apksigner).copy(blocking = false),
            requirement("ابزار بومی ZIP alignment در مسیر nativeLibraryDir", zipalign, requiresExecutable = true),
            requirement("Android Gradle Plugin 8.7.3 cache", File(gradleHome, "caches/modules-2/files-2.1/com.android.tools.build/gradle/8.7.3"))
        )
        return BuildEnvironmentReport(checks, availableBytes)
    }
}
