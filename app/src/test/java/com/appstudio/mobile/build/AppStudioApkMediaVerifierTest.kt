package com.appstudio.mobile.build

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStudioApkMediaVerifierTest {
    @Test
    fun acceptsApkWhenEveryProjectAssetMatchesItsHtmlRelativePath() {
        val apk = createApk(
            "assets/assets/photo.png",
            "assets/assets/lesson.mp4",
            "assets/assets/manual.pdf",
        )
        try {
            AppStudioApkMediaVerifier.verify(
                apk,
                listOf("assets/photo.png", "assets/lesson.mp4", "assets/manual.pdf"),
            )
        } finally {
            apk.delete()
        }
    }

    @Test
    fun rejectsAssetsFlattenedAwayFromTheirHtmlRelativeDirectory() {
        val apk = createApk("assets/photo.png")
        try {
            val error = try {
                AppStudioApkMediaVerifier.verify(apk, listOf("assets/photo.png"))
                throw AssertionError("Expected flattened asset path to be rejected")
            } catch (expected: IllegalStateException) {
                expected
            }
            assertTrue(error.message.orEmpty().contains("assets/photo.png"))
        } finally {
            apk.delete()
        }
    }

    @Test
    fun reportsEveryMissingProjectAsset() {
        val apk = createApk("assets/assets/photo.png")
        try {
            val error = try {
                AppStudioApkMediaVerifier.verify(
                    apk,
                    listOf("assets/photo.png", "assets/lesson.mp4", "assets/manual.pdf"),
                )
                throw AssertionError("Expected missing-asset verification to fail")
            } catch (expected: IllegalStateException) {
                expected
            }

            assertTrue(error.message.orEmpty().contains("assets/lesson.mp4"))
            assertTrue(error.message.orEmpty().contains("assets/manual.pdf"))
        } finally {
            apk.delete()
        }
    }

    private fun createApk(vararg entries: String): File {
        val apk = File.createTempFile("appstudio-media-", ".apk")
        ZipOutputStream(apk.outputStream()).use { zip ->
            entries.forEach { name ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(byteArrayOf(1, 2, 3))
                zip.closeEntry()
            }
        }
        return apk
    }
}
