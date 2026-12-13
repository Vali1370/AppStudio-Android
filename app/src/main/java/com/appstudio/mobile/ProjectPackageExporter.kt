package com.appstudio.mobile

import android.content.Context
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Builds a portable offline web-project archive. */
object ProjectPackageExporter {
    fun createZip(context: Context, project: StudioProject): ByteArray {
        val html = ProjectAssets.exportHtml(context, project.id, project.html)
        val manifest = JSONObject()
            .put("format", "appstudio-web-project")
            .put("formatVersion", 1)
            .put("projectName", project.name)
            .put("createdAt", project.createdAt)
            .put("exportedAt", System.currentTimeMillis())
            .put("entryPoint", "index.html")
            .put("offlineReady", true)
            .toString(2)
        val guide = """
            بسته پروژه ${project.name}

            شروع سریع:
            1. فایل ZIP را از حالت فشرده خارج کنید.
            2. فایل index.html را با مرورگر باز کنید.
            3. برای انتشار روی هاست، تمام محتویات پوشه را منتقل کنید.

            این خروجی یک بسته وب آفلاین است و APK اندروید نیست.
            برای ساخت APK مستقل، پروژه باید در یک محیط Android SDK/Gradle
            با کلید امضای متعلق به سازنده Build و امضا شود.
        """.trimIndent()

        return ByteArrayOutputStream().use { buffer ->
            ZipOutputStream(buffer).use { zip ->
                zip.putNextEntry(ZipEntry("index.html"))
                zip.write(html.toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                zip.putNextEntry(ZipEntry("project.json"))
                zip.write(manifest.toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                zip.putNextEntry(ZipEntry("README_FA.txt"))
                zip.write(guide.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            buffer.toByteArray()
        }
    }

    fun safeFileName(name: String): String {
        val cleaned = name.trim()
            .replace(Regex("[^A-Za-z0-9\\u0600-\\u06FF_-]+"), "-")
            .trim('-', '_')
            .take(48)
        return cleaned.ifBlank { "appstudio-project" }
    }
}
