package com.appstudio.mobile

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ProjectPackageExporterTest {

    /** Build a deterministic, standards-compliant RGBA PNG without Robolectric Bitmap encoding. */
    private fun createTestPng(width: Int, height: Int): ByteArray {
        fun chunk(type: String, data: ByteArray): ByteArray {
            val typeBytes = type.toByteArray(Charsets.US_ASCII)
            val crc = CRC32().apply {
                update(typeBytes)
                update(data)
            }.value.toInt()
            return ByteArrayOutputStream().use { buffer ->
                DataOutputStream(buffer).use { output ->
                    output.writeInt(data.size)
                    output.write(typeBytes)
                    output.write(data)
                    output.writeInt(crc)
                }
                buffer.toByteArray()
            }
        }

        val header = ByteArrayOutputStream().use { buffer ->
            DataOutputStream(buffer).use { output ->
                output.writeInt(width)
                output.writeInt(height)
                output.writeByte(8) // bit depth
                output.writeByte(6) // RGBA
                output.writeByte(0) // compression
                output.writeByte(0) // filter
                output.writeByte(0) // no interlace
            }
            buffer.toByteArray()
        }
        val rawPixels = ByteArrayOutputStream().use { pixels ->
            repeat(height) {
                pixels.write(0) // PNG filter: None
                repeat(width) {
                    pixels.write(byteArrayOf(0x31, 0x72, 0xC8.toByte(), 0xFF.toByte()))
                }
            }
            pixels.toByteArray()
        }
        val compressed = ByteArrayOutputStream().use { buffer ->
            DeflaterOutputStream(buffer).use { it.write(rawPixels) }
            buffer.toByteArray()
        }
        return ByteArrayOutputStream().use { buffer ->
            DataOutputStream(buffer).use { output ->
                output.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
                output.write(chunk("IHDR", header))
                output.write(chunk("IDAT", compressed))
                output.write(chunk("IEND", byteArrayOf()))
            }
            buffer.toByteArray()
        }
    }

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

        val settings = entries.getValue("settings.gradle")
        assertTrue(settings.contains("maven-central.storage-download.googleapis.com/maven2"))
        val manifest = entries.getValue("app/src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("android:label=\"CI &amp; &quot;Export&quot; &lt;Test&gt;\""))
        val projectManifest = entries.getValue("project.json")
        assertTrue(projectManifest.contains("\"applicationId\": \"com.appstudio.metadata\""))
        assertTrue(projectManifest.contains("\"versionName\": \"2.4.1-beta\""))
        assertTrue(projectManifest.contains("\"versionCode\": 24"))
        val appGradle = entries.getValue("app/build.gradle")
        assertTrue(appGradle.contains("versionName '2.4.1-beta'"))
        assertTrue(appGradle.contains("versionCode 24"))
        assertTrue(appGradle.contains("androidx.webkit:webkit:1.12.1"))
        val mainActivity = entries.getValue(
            "app/src/main/java/com/appstudio/metadata/MainActivity.java"
        )
        assertTrue(mainActivity.contains("WebViewAssetLoader"))
        assertTrue(mainActivity.contains("https://appassets.androidplatform.net/index.html"))
        assertTrue(mainActivity.contains("setAllowFileAccess(false)"))
        assertTrue(mainActivity.contains("shouldOverrideUrlLoading"))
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
        val iconBytes = createTestPng(128, 128)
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
    fun exporterRejectsTruncatedPngLauncherIcon() {
        val context = RuntimeEnvironment.getApplication()
        val project = StudioProject(
            id = "ci-invalid-icon",
            name = "Invalid Icon",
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
                packageIdInput = "com.appstudio.invalidicon",
                launcherIconPng = byteArrayOf(
                    0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
                )
            )
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue("A PNG signature without valid image data must be rejected", rejected)
    }

    @Test
    fun projectBinaryAssetsAreIncludedInOfflineAndroidAssetsDirectory() {
        val context = RuntimeEnvironment.getApplication()
        val projectId = "ci-binary-assets"
        val assetsDir = File(File(File(context.filesDir, "projects"), projectId), "assets")
        assetsDir.mkdirs()
        val audio = byteArrayOf(1, 2, 3, 4, 5)
        File(assetsDir, "sample-audio.mp3").writeBytes(audio)
        try {
            val project = StudioProject(
                id = projectId,
                name = "Binary Assets",
                createdAt = 1L,
                updatedAt = 1L,
                html = "<html><body>Offline assets</body></html>",
                blocks = emptyList()
            )
            val archive = ProjectPackageExporter.createZip(
                context = context,
                project = project,
                packageIdInput = "com.appstudio.assets"
            )
            val entries = mutableMapOf<String, ByteArray>()
            java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(archive)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entries[entry.name] = zip.readBytes()
                    zip.closeEntry()
                }
            }
            assertTrue(entries.getValue("app/src/main/assets/assets/sample-audio.mp3").contentEquals(audio))
        } finally {
            assetsDir.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun exportedProjectZipIsWrittenForGeneratedBuild() {
        val context = RuntimeEnvironment.getApplication()
        val project = StudioProject(
            id = "ci-export-validation",
            name = "CI Export Validation",
            createdAt = 1L,
            updatedAt = 1L,
            html = """<!doctype html>
<html lang="fa" dir="rtl" data-appstudio-ci-fixture="interactive-v1">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>نمونه تعاملی AppStudio</title>
  <style>
    :root { color-scheme: light; font-family: Tahoma, sans-serif; }
    body { margin: 0; padding: 24px; background: #f2f5fb; color: #172033; }
    main { max-width: 720px; margin: auto; padding: 24px; border-radius: 18px; background: white; }
    nav { display: flex; gap: 8px; flex-wrap: wrap; }
    button { padding: 10px 16px; border: 0; border-radius: 9px; background: #258DDF; color: white; }
    [hidden] { display: none !important; }
    .counter { font-size: 2rem; font-weight: bold; }
  </style>
</head>
<body>
  <main>
    <h1>پروژه آزمایشی AppStudio</h1>
    <p>این نمونه برای بررسی حفظ HTML، استایل و تعامل JavaScript در APK خروجی است.</p>
    <nav aria-label="ناوبری نمونه">
      <button type="button" data-page="home">خانه</button>
      <button type="button" data-page="tools">ابزارها</button>
    </nav>
    <section id="home">
      <h2>صفحه اصلی</h2>
      <p>محتوای واکنش‌گرا باید در فایل APK باقی بماند.</p>
      <label for="visitor">نام شما</label>
      <input id="visitor" autocomplete="name" placeholder="نام را وارد کنید">
      <p id="greeting" aria-live="polite">خوش آمدید</p>
    </section>
    <section id="tools" hidden>
      <h2>شمارنده تعاملی</h2>
      <p class="counter" id="count">0</p>
      <button type="button" id="increment">افزایش</button>
    </section>
  </main>
  <script>
    (() => {
      let count = 0;
      document.querySelectorAll('[data-page]').forEach(button => {
        button.addEventListener('click', () => {
          document.querySelectorAll('main > section').forEach(section => {
            section.hidden = section.id !== button.dataset.page;
          });
        });
      });
      document.getElementById('increment').addEventListener('click', () => {
        document.getElementById('count').textContent = String(++count);
      });
      document.getElementById('visitor').addEventListener('input', event => {
        document.getElementById('greeting').textContent =
          event.target.value ? 'سلام، ' + event.target.value : 'خوش آمدید';
      });
    })();
  </script>
</body>
</html>""",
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
