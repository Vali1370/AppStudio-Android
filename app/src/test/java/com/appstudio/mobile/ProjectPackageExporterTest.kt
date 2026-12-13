package com.appstudio.mobile

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ProjectPackageExporterTest {

    @Test
    fun packageIdValidationAcceptsAndroidStyleIdentifiersAndRejectsInvalidSegments() {
        assertTrue(ProjectPackageExporter.isValidPackageId("com.example.my_app2"))
        assertTrue(!ProjectPackageExporter.isValidPackageId("com.2example.app"))
        assertTrue(!ProjectPackageExporter.isValidPackageId("example"))
        assertTrue(!ProjectPackageExporter.isValidPackageId("com.exämple.app"))
    }

    @Test
    fun versionNameValidationEnforcesAllowedCharactersAndLength() {
        assertTrue(ProjectPackageExporter.isValidVersionName("1.2.3-beta+4"))
        assertTrue(!ProjectPackageExporter.isValidVersionName(""))
        assertTrue(!ProjectPackageExporter.isValidVersionName("1.0 beta"))
        assertTrue(!ProjectPackageExporter.isValidVersionName("1.0/2"))
        assertTrue(!ProjectPackageExporter.isValidVersionName("a".repeat(33)))
    }

    @Test
    fun safeFileNameRemovesUnsupportedCharactersAndProvidesFallback() {
        assertTrue(ProjectPackageExporter.safeFileName("  برنامه من / تست  ").matches(Regex("[A-Za-z0-9\\u0600-\\u06FF_-]+")))
        assertTrue(ProjectPackageExporter.safeFileName("   ") == "appstudio-project")
    }

    @Test
    fun exportedProjectContainsEscapedLabelAndMatchingVersionMetadata() {
        val context = RuntimeEnvironment.getApplication()
        val project = StudioProject(
            id = "ci-export-metadata",
            name = "Metadata Test",
            createdAt = 1L,
            updatedAt = 1L,
            html = "<html><body>Metadata</body></html>",
            blocks = emptyList()
        )
        val archive = ProjectPackageExporter.createZip(
            context = context,
            project = project,
            appLabelInput = """CI & "Export" <Test>""",
            packageIdInput = "com.appstudio.metadata",
            versionNameInput = "2.4.1-beta",
            versionCodeInput = 24
        )

        val entries = mutableMapOf<String, String>()
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(archive)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
            }
        }

        val manifest = entries.getValue("app/src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("android:label=\"CI &amp; &quot;Export&quot; &lt;Test&gt;\""))
        val projectManifest = entries.getValue("project.json")
        assertTrue(projectManifest.contains("\"applicationId\": \"com.appstudio.metadata\""))
        assertTrue(projectManifest.contains("\"versionName\": \"2.4.1-beta\""))
        assertTrue(projectManifest.contains("\"versionCode\": 24"))
        val appGradle = entries.getValue("app/build.gradle")
        assertTrue(appGradle.contains("versionName '2.4.1-beta'"))
        assertTrue(appGradle.contains("versionCode 24"))
    }

    @Test
    fun exporterRejectsNonPositiveVersionCode() {
        val context = RuntimeEnvironment.getApplication()
        val project = StudioProject(
            id = "ci-invalid-version-code",
            name = "Invalid Version Code",
            createdAt = 1L,
            updatedAt = 1L,
            html = "<html></html>",
            blocks = emptyList()
        )

        var rejected = false
        try {
            ProjectPackageExporter.createZip(
                context = context,
                project = project,
                packageIdInput = "com.appstudio.invalid",
                versionCodeInput = 0
            )
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue("A zero version code must be rejected", rejected)
    }

    @Test
    fun customLauncherIconReplacesDefaultVectorIcon() {
        val context = RuntimeEnvironment.getApplication()
        val project = StudioProject(
            id = "ci-custom-icon",
            name = "Custom Icon Test",
            createdAt = 1L,
            updatedAt = 1L,
            html = "<html><body>Icon</body></html>",
            blocks = emptyList()
        )
        val iconBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val archive = ProjectPackageExporter.createZip(
            context = context,
            project = project,
            packageIdInput = "com.appstudio.customicon",
            launcherIconPng = iconBytes
        )

        val entries = mutableMapOf<String, ByteArray>()
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(archive)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes()
                zip.closeEntry()
            }
        }

        assertTrue(entries.getValue("app/src/main/res/drawable-nodpi/ic_launcher.png")
            .contentEquals(iconBytes))
        assertTrue(!entries.containsKey("app/src/main/res/drawable/ic_launcher.xml"))
        assertTrue(entries.getValue("app/src/main/AndroidManifest.xml")
            .toString(Charsets.UTF_8).contains("android:icon=\"@drawable/ic_launcher\""))
    }

    @Test
    fun exportedProjectZipIsWrittenForGeneratedBuild() {
        val context = RuntimeEnvironment.getApplication()
        val project = StudioProject(
            id = "ci-export-validation",
            name = "CI Export Validation",
            createdAt = 1L,
            updatedAt = 1L,
            html = """<!doctype html><html lang="fa"><head><meta charset="utf-8"></head><body><h1>CI export test</h1></body></html>""",
            blocks = emptyList()
        )

        val archive = ProjectPackageExporter.createZip(
            context = context,
            project = project,
            appLabelInput = """CI & "Export" Test""",
            packageIdInput = "com.appstudio.ci.exporttest",
            versionNameInput = "1.2.3",
            versionCodeInput = 7
        )

        val output = File("build/outputs/generated-project.zip")
        output.parentFile?.mkdirs()
        output.writeBytes(archive)
        assertTrue("Generated project ZIP must not be empty", output.isFile && output.length() > 0L)
    }
}
