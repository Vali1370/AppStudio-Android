package com.appstudio.mobile

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildEnvironmentInspectorTest {
    @Test
    fun reportsMissingToolchainWithoutClaimingReadiness() {
        val root = createTempDir(prefix = "appstudio-toolchain-missing")
        try {
            val report = BuildEnvironmentInspector.inspect(
                File(root, "files"),
                File(root, "lib"),
                5L * 1024L * 1024L * 1024L
            )
            assertFalse(report.readyByPresence)
            assertEquals(8, report.missing.size)
            assertTrue(report.toPersianSummary().contains("آفلاین"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun detectsRequiredToolchainFilesWhenPresent() {
        val root = createTempDir(prefix = "appstudio-toolchain-present")
        try {
            val files = File(root, "files")
            val libs = File(root, "lib")
            val sdk = File(files, "toolchain/android-sdk")
            val gradleHome = File(files, "toolchain/gradle-user-home")
            val paths = listOf(
                File(libs, "libappstudio_java.so"),
                File(files, "toolchain/gradle/gradle-8.9/bin/gradle"),
                File(sdk, "platforms/android-35/android.jar"),
                File(sdk, "build-tools/35.0.0/aapt2"),
                File(sdk, "build-tools/35.0.0/d8"),
                File(sdk, "build-tools/35.0.0/apksigner"),
                File(sdk, "build-tools/35.0.0/zipalign")
            )
            paths.forEach { file ->
                file.parentFile?.mkdirs()
                file.writeText("test")
            }
            File(gradleHome, "caches/modules-2/files-2.1/com.android.tools.build/gradle/8.7.3").mkdirs()

            val report = BuildEnvironmentInspector.inspect(
                files,
                libs,
                BuildEnvironmentInspector.MIN_FREE_BYTES
            )
            assertTrue(report.readyByPresence)
            assertTrue(report.missing.isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }
}
