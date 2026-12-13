package com.appstudio.mobile

import android.content.Context
import android.util.Base64
import java.io.File
import java.util.UUID

/**
 * Project-owned binary assets. Project JSON stores short relative references,
 * never large Base64 payloads.
 */
object ProjectAssets {
    private const val PREFIX = "appstudio-asset:"

    private fun projectDir(context: Context, projectId: String): File =
        File(File(context.filesDir, "projects"), projectId).apply { mkdirs() }

    fun storeDataUri(context: Context, projectId: String, dataUri: String): String {
        require(dataUri.startsWith("data:image/")) { "داده تصویر معتبر نیست." }
        val comma = dataUri.indexOf(',')
        require(comma > 0) { "ساختار تصویر معتبر نیست." }
        val header = dataUri.substring(0, comma)
        val mime = header.substringAfter("data:").substringBefore(';').lowercase()
        require(mime in setOf("image/jpeg", "image/png", "image/webp", "image/gif")) {
            "فرمت تصویر پشتیبانی نمی‌شود."
        }
        val bytes = Base64.decode(dataUri.substring(comma + 1), Base64.DEFAULT)
        require(bytes.isNotEmpty() && bytes.size <= 5 * 1024 * 1024) { "حجم تصویر باید حداکثر ۵ مگابایت باشد." }
        val ext = when (mime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            else -> "jpg"
        }
        val name = "${UUID.randomUUID()}.$ext"
        File(File(projectDir(context, projectId), "assets").apply { mkdirs() }, name).writeBytes(bytes)
        return PREFIX + name
    }

    fun isStoredAsset(value: String): Boolean = value.startsWith(PREFIX)

    fun relativePath(value: String): String {
        val name = value.removePrefix(PREFIX)
        require(name.matches(Regex("[A-Za-z0-9-]+\\.(jpg|png|webp|gif)"))) { "مسیر تصویر نامعتبر است." }
        return "assets/$name"
    }

    fun deleteAsset(context: Context, projectId: String, reference: String) {
        if (!isStoredAsset(reference)) return
        val name = reference.removePrefix(PREFIX)
        if (!name.matches(Regex("[A-Za-z0-9-]+\\.(jpg|png|webp|gif)"))) return
        File(File(File(projectDir(context, projectId), "assets"), name).absolutePath).delete()
    }

    fun deleteProject(context: Context, projectId: String) {
        File(File(context.filesDir, "projects"), projectId).deleteRecursively()
    }

    fun preparePreview(context: Context, projectId: String) {
        val assets = File(projectDir(context, projectId), "assets")
        assets.mkdirs()
    }

    fun previewBaseUrl(context: Context, projectId: String): String {
        val root = projectDir(context, projectId)
        File(root, "assets").mkdirs()
        return "file://${root.absolutePath}/"
    }

    fun exportHtml(context: Context, projectId: String, html: String): String {
        val root = projectDir(context, projectId)
        val pattern = Regex("""src=['"]assets/([A-Za-z0-9-]+\.(?:jpg|png|webp|gif))['"]""")
        return pattern.replace(html) { match ->
            val file = File(File(root, "assets"), match.groupValues[1])
            if (!file.isFile) match.value else {
                val ext = file.extension.lowercase()
                val mime = when (ext) {
                    "png" -> "image/png"
                    "webp" -> "image/webp"
                    "gif" -> "image/gif"
                    else -> "image/jpeg"
                }
                val encoded = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                "src=\"data:$mime;base64,$encoded\""
            }
        }
    }
}
