package com.appstudio.mobile

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ProjectAssetsBuildMediaTest {
    @Test
    fun listsProjectMediaWithSafeRelativeAssetPaths() {
        val context = RuntimeEnvironment.getApplication()
        val projectId = "ci-build-media"
        val projectDir = File(File(context.filesDir, "projects"), projectId)
        val assetsDir = File(projectDir, "assets")
        assetsDir.mkdirs()
        val mediaFile = File(assetsDir, "lesson-video.mp4")
        val bytes = byteArrayOf(1, 2, 3, 4)
        mediaFile.writeBytes(bytes)

        try {
            val media = ProjectAssets.listBuildMedia(context, projectId)

            assertEquals(1, media.size)
            assertEquals("assets/lesson-video.mp4", media.single().first)
            assertEquals(mediaFile.canonicalFile, media.single().second.canonicalFile)
            assertTrue(media.single().second.readBytes().contentEquals(bytes))
        } finally {
            projectDir.deleteRecursively()
        }
    }


    @Test
    fun includesWebAssetsAndFontsInBuildMediaList() {
        val context = RuntimeEnvironment.getApplication()
        val projectId = "ci-build-web-assets"
        val projectDir = File(File(context.filesDir, "projects"), projectId)
        val assetsDir = File(projectDir, "assets")
        assetsDir.mkdirs()
        val expectedNames = listOf("theme.css", "app.js", "regular.ttf", "display.woff2", "notes.txt")
        expectedNames.forEach { File(assetsDir, it).writeBytes(byteArrayOf(1, 2, 3)) }

        try {
            val media = ProjectAssets.listBuildMedia(context, projectId)
            assertEquals(expectedNames.sorted().map { "assets/$it" }, media.map { it.first })
            assertEquals(expectedNames.sorted(), media.map { it.second.name })
        } finally {
            projectDir.deleteRecursively()
        }
    }

    @Test
    fun detectsFileButtonReferencesMissingFromProjectMediaBundle() {
        val available = setOf("assets/present.mp4", "assets/manual.pdf")
        val missing = ProjectAssets.missingButtonMediaReferences(
            listOf("appstudio-asset:present.mp4", "appstudio-asset:missing.mp4", "invalid-reference"),
            available
        )
        assertEquals(listOf("appstudio-asset:missing.mp4", "invalid-reference"), missing)
    }

    @Test
    fun rejectsUnsupportedFilesBeforeBuild() {
        val context = RuntimeEnvironment.getApplication()
        val projectId = "ci-build-media-invalid"
        val projectDir = File(File(context.filesDir, "projects"), projectId)
        val assetsDir = File(projectDir, "assets")
        assetsDir.mkdirs()
        File(assetsDir, "payload.exe").writeBytes(byteArrayOf(1))

        var rejected = false
        try {
            ProjectAssets.listBuildMedia(context, projectId)
        } catch (_: IllegalArgumentException) {
            rejected = true
        } finally {
            projectDir.deleteRecursively()
        }

        assertTrue("Unsupported project files must not be copied into generated APKs", rejected)
    }
}
