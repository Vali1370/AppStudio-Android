package com.appstudio.mobile

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildEnvironmentInspectorTest {
    private fun createCompleteToolchain(
        files: File,
        libs: File,
        includeCompilerModule: Boolean = true,
        includeCompilerJmod: Boolean = true
    ) {
        val sdk = File(files, "toolchain/android-sdk")
        val executablePaths = listOf(
            File(libs, "libappstudio_java.so"),
            File(libs, "libappstudio_aapt2.so"),
            File(libs, "libappstudio_zipalign.so")
        )
        executablePaths.forEach { file ->
            file.parentFile?.mkdirs()
            file.writeText("test")
            file.setExecutable(true)
        }
        File(files, "toolchain/gradle/gradle-8.9/lib/gradle-launcher-8.9.jar").apply {
            parentFile?.mkdirs()
            writeText("test")
        }
        File(sdk, "build-tools/35.0.0/lib/d8.jar").apply {
            parentFile?.mkdirs()
            writeText("test")
        }
        File(sdk, "build-tools/35.0.0/lib/apksigner.jar").apply {
            parentFile?.mkdirs()
            writeText("test")
        }
        File(sdk, "platforms/android-35/android.jar").apply {
            parentFile?.mkdirs()
            writeText("test")
        }
        File(files, "toolchain/gradle-user-home/caches/modules-2/files-2.1/com.android.tools.build/gradle/8.7.3").mkdirs()

        val jdk = File(files, "toolchain/jdk")
        File(jdk, "lib/modules").apply {
            parentFile?.mkdirs()
            writeText("test")
        }
        val modules = if (includeCompilerModule) {
            "java.base java.compiler jdk.compiler"
        } else {
            "java.base java.compiler"
        }
        File(jdk, "release").writeText("JAVA_VERSION=\"17\"\nMODULES=\"$modules\"\n")
        if (includeCompilerJmod) {
            File(jdk, "jmods/jdk.compiler.jmod").apply {
                parentFile?.mkdirs()
                writeText("test")
            }
        }
    }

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
            assertEquals(10, report.missing.size)
            assertTrue(report.toPersianSummary().contains("آفلاین"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun detectsRequiredToolchainFilesAndExecutablePermissionsWhenPresent() {
        val root = createTempDir(prefix = "appstudio-toolchain-present")
        try {
            val files = File(root, "files")
            val libs = File(root, "lib")
            createCompleteToolchain(files, libs)

            val report = BuildEnvironmentInspector.inspect(
                files,
                libs,
                BuildEnvironmentInspector.MIN_FREE_BYTES
            )
            assertTrue(report.toPersianSummary(), report.readyByPresence)
            assertTrue(report.missing.isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsRuntimeWithoutJdkCompilerModule() {
        val root = createTempDir(prefix = "appstudio-toolchain-no-compiler")
        try {
            val files = File(root, "files")
            val libs = File(root, "lib")
            createCompleteToolchain(files, libs, includeCompilerModule = false)

            val report = BuildEnvironmentInspector.inspect(
                files,
                libs,
                BuildEnvironmentInspector.MIN_FREE_BYTES
            )
            assertFalse(report.readyByPresence)
            assertEquals(listOf("ماژول کامپایلر Java (jdk.compiler)"), report.missing.map { it.label })
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsRuntimeWhenCompilerModuleArchiveIsMissing() {
        val root = createTempDir(prefix = "appstudio-toolchain-no-compiler-jmod")
        try {
            val files = File(root, "files")
            val libs = File(root, "lib")
            createCompleteToolchain(files, libs, includeCompilerJmod = false)

            val report = BuildEnvironmentInspector.inspect(
                files,
                libs,
                BuildEnvironmentInspector.MIN_FREE_BYTES
            )
            assertFalse(report.readyByPresence)
            assertEquals(listOf("فایل ماژول کامپایلر Java"), report.missing.map { it.label })
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsToolchainWhenExecutablePermissionIsMissing() {
        val root = createTempDir(prefix = "appstudio-toolchain-noexec")
        try {
            val files = File(root, "files")
            val libs = File(root, "lib")
            createCompleteToolchain(files, libs)
            File(libs, "libappstudio_aapt2.so").setExecutable(false)

            val report = BuildEnvironmentInspector.inspect(files, libs, BuildEnvironmentInspector.MIN_FREE_BYTES)
            assertFalse(report.readyByPresence)
            assertEquals(listOf("ابزار بومی AAPT2 در مسیر nativeLibraryDir"), report.missing.map { it.label })
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun treatsHostOrientedApkSignerJarAsNonBlockingUntilDeviceSupportIsProven() {
        val root = createTempDir(prefix = "appstudio-toolchain-no-apksigner-")
        try {
            val files = File(root, "files")
            val libs = File(root, "lib")
            createCompleteToolchain(files, libs)
            File(files, "toolchain/android-sdk/build-tools/35.0.0/lib/apksigner.jar").delete()

            val report = BuildEnvironmentInspector.inspect(
                files,
                libs,
                BuildEnvironmentInspector.MIN_FREE_BYTES
            )

            assertTrue(report.readyByPresence)
            assertTrue(report.missing.isEmpty())
            assertTrue(report.toPersianSummary().contains("اجرای آن روی Android هنوز تأیید نشده"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsInsufficientFreeStorageEvenWhenToolchainFilesExist() {
        val report = BuildEnvironmentReport(emptyList(), BuildEnvironmentInspector.MIN_FREE_BYTES - 1)
        assertFalse(report.readyByPresence)
        assertFalse(report.hasEnoughSpace)
    }
}
