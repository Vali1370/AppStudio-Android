package com.appstudio.mobile

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry

@RunWith(RobolectricTestRunner::class)
class BaseApkAssetInjectorTest {
    private fun validConfig(entryPoint: String = "index.html") = """
        {
          "format": "appstudio-base-shell-config",
          "formatVersion": 1,
          "appLabel": "نمونه برنامه",
          "applicationId": "com.example.project",
          "versionCode": 1,
          "versionName": "1.0.0",
          "entryPoint": "$entryPoint"
        }
    """.trimIndent()

    @Test
    fun replacesAssetsPreservesDexAndRemovesOldSignatures() {
        val dir = createTempDir(prefix = "appstudio-overlay-")
        try {
            val base = File(dir, "base.apk")
            ZipOutputStream(base.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("classes.dex")); zip.write(byteArrayOf(1, 2, 3)); zip.closeEntry()
                zip.putNextEntry(ZipEntry("assets/index.html")); zip.write("old".toByteArray()); zip.closeEntry()
                zip.putNextEntry(ZipEntry("assets/old.png")); zip.write(byteArrayOf(9)); zip.closeEntry()
                zip.putNextEntry(ZipEntry("META-INF/CERT.RSA")); zip.write(byteArrayOf(8)); zip.closeEntry()
                zip.putNextEntry(ZipEntry("META-INF/MANIFEST.MF")); zip.write("old signature".toByteArray()); zip.closeEntry()
            }
            val output = File(dir, "unsigned.apk")
            val config = validConfig().toByteArray()
            val html = "<html>new page</html>".toByteArray()
            val css = "body{margin:0}".toByteArray()

            BaseApkAssetInjector.createUnsignedOverlay(
                base, output, config, html, mapOf("css/site.css" to css)
            )

            ZipFile(output).use { zip ->
                assertArrayEquals(byteArrayOf(1, 2, 3), zip.getInputStream(zip.getEntry("classes.dex")).readBytes())
                assertArrayEquals(html, zip.getInputStream(zip.getEntry("assets/index.html")).readBytes())
                assertArrayEquals(config, zip.getInputStream(zip.getEntry("assets/appstudio-project.json")).readBytes())
                assertArrayEquals(css, zip.getInputStream(zip.getEntry("assets/css/site.css")).readBytes())
                assertTrue(zip.getEntry("assets/old.png") == null)
                assertTrue(zip.getEntry("META-INF/CERT.RSA") == null)
                assertTrue(zip.getEntry("META-INF/MANIFEST.MF") == null)
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun refusesToOverwriteExistingOutput() {
        val dir = createTempDir(prefix = "appstudio-overlay-existing-")
        try {
            val base = File(dir, "base.apk")
            ZipOutputStream(base.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("classes.dex")); zip.write(byteArrayOf(1)); zip.closeEntry()
            }
            val output = File(dir, "existing.apk")
            val original = "keep this file".toByteArray()
            output.writeBytes(original)

            val rejected = runCatching {
                BaseApkAssetInjector.createUnsignedOverlay(
                    base, output, validConfig().toByteArray(), byteArrayOf(2), emptyMap()
                )
            }.isFailure

            assertTrue(rejected)
            assertArrayEquals(original, output.readBytes())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun preservesExistingSiblingTempLikeUserFile() {
        val dir = createTempDir(prefix = "appstudio-overlay-temp-")
        try {
            val base = File(dir, "base.apk")
            ZipOutputStream(base.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("classes.dex")); zip.write(byteArrayOf(1)); zip.closeEntry()
            }
            val output = File(dir, "result.apk")
            val sibling = File(dir, "result.apk.tmp")
            val original = "user data that must not be deleted".toByteArray()
            sibling.writeBytes(original)

            BaseApkAssetInjector.createUnsignedOverlay(
                base, output, validConfig().toByteArray(), byteArrayOf(2), emptyMap()
            )

            assertTrue(output.isFile)
            assertArrayEquals(original, sibling.readBytes())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun rejectsTraversalAndReservedAssetOverrides() {
        val dir = createTempDir(prefix = "appstudio-overlay-invalid-")
        try {
            val base = File(dir, "base.apk")
            ZipOutputStream(base.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("classes.dex")); zip.write(byteArrayOf(1)); zip.closeEntry()
            }
            val config = validConfig().toByteArray()
            val html = byteArrayOf(2)
            val output = File(dir, "out.apk")

            val traversalRejected = runCatching {
                BaseApkAssetInjector.createUnsignedOverlay(base, output, config, html, mapOf("../escape" to byteArrayOf(3)))
            }.isFailure
            assertTrue(traversalRejected)

            val reservedRejected = runCatching {
                BaseApkAssetInjector.createUnsignedOverlay(base, output, config, html, mapOf("index.html" to byteArrayOf(3)))
            }.isFailure
            assertTrue(reservedRejected)
            assertFalse(output.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
    @Test
    fun storesEntryHtmlAtConfiguredNestedPath() {
        val dir = createTempDir(prefix = "appstudio-overlay-entry-")
        try {
            val base = File(dir, "base.apk")
            ZipOutputStream(base.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("classes.dex")); zip.write(byteArrayOf(1)); zip.closeEntry()
            }
            val output = File(dir, "nested.apk")
            val html = "<html>nested</html>".toByteArray()
            BaseApkAssetInjector.createUnsignedOverlay(
                base, output, validConfig("pages/home.html").toByteArray(), html, emptyMap()
            )
            ZipFile(output).use { zip ->
                assertArrayEquals(html, zip.getInputStream(zip.getEntry("assets/pages/home.html")).readBytes())
                assertTrue(zip.getEntry("assets/index.html") == null)
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun rejectsMalformedShellConfiguration() {
        val dir = createTempDir(prefix = "appstudio-overlay-config-")
        try {
            val base = File(dir, "base.apk")
            ZipOutputStream(base.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("classes.dex")); zip.write(byteArrayOf(1)); zip.closeEntry()
            }
            val output = File(dir, "invalid.apk")
            val rejected = runCatching {
                BaseApkAssetInjector.createUnsignedOverlay(
                    base, output, """{"format":"wrong"}""".toByteArray(), byteArrayOf(1), emptyMap()
                )
            }.isFailure
            assertTrue(rejected)
            assertFalse(output.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun rejectsBaseArchiveWithTooManyEntries() {
        val dir = createTempDir(prefix = "appstudio-overlay-entry-limit-")
        try {
            val base = File(dir, "base.apk")
            ZipOutputStream(base.outputStream()).use { zip ->
                repeat(20_001) { index ->
                    zip.putNextEntry(ZipEntry("res/raw/entry_$index.bin"))
                    zip.closeEntry()
                }
            }

            val output = File(dir, "out.apk")
            val result = runCatching {
                BaseApkAssetInjector.createUnsignedOverlay(
                    base, output, validConfig().toByteArray(), byteArrayOf(2), emptyMap()
                )
            }

            assertTrue("Base ZIP entry-count limit should reject the archive", result.isFailure)
            assertFalse(output.exists())
            assertTrue(dir.listFiles().orEmpty().none { it.name.startsWith("out.apk.") && it.name.endsWith(".tmp") })
        } finally {
            dir.deleteRecursively()
        }
    }

}
