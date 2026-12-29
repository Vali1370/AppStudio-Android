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


    fun storeFile(context: Context, projectId: String, displayName: String, mimeType: String?, input: java.io.InputStream): String {
        val extension = displayName.substringAfterLast('.', "").lowercase()
        val allowed = setOf("jpg", "jpeg", "png", "webp", "gif", "mp3", "m4a", "wav", "ogg", "mp4", "webm", "pdf", "ttf", "otf", "woff", "woff2", "txt", "css", "js")
        val normalized = when (extension) { "jpeg" -> "jpg"; else -> extension }
        require(normalized in allowed) { "پسوند این فایل پشتیبانی نمی‌شود." }
        val mime = mimeType?.lowercase().orEmpty()
        if (mime.isNotBlank() && mime != "application/octet-stream") {
            val compatible = when (normalized) {
                "jpg" -> mime in setOf("image/jpeg", "image/jpg")
                "png" -> mime == "image/png"
                "webp" -> mime == "image/webp"
                "gif" -> mime == "image/gif"
                "mp3" -> mime in setOf("audio/mpeg", "audio/mp3")
                "m4a" -> mime in setOf("audio/mp4", "audio/x-m4a")
                "wav" -> mime in setOf("audio/wav", "audio/x-wav")
                "ogg" -> mime in setOf("audio/ogg", "application/ogg")
                "mp4" -> mime == "video/mp4"
                "webm" -> mime in setOf("video/webm", "audio/webm")
                "pdf" -> mime == "application/pdf"
                "ttf" -> mime in setOf("font/ttf", "application/x-font-ttf", "application/octet-stream")
                "otf" -> mime in setOf("font/otf", "application/x-font-opentype", "application/octet-stream")
                "woff" -> mime in setOf("font/woff", "application/font-woff", "application/octet-stream")
                "woff2" -> mime in setOf("font/woff2", "application/font-woff2", "application/octet-stream")
                "txt" -> mime.startsWith("text/") || mime == "application/octet-stream"
                "css" -> mime in setOf("text/css", "application/octet-stream")
                "js" -> mime in setOf("text/javascript", "application/javascript", "application/x-javascript", "text/plain", "application/octet-stream")
                else -> false
            }
            require(compatible) { "نوع فایل با پسوند آن سازگار نیست." }
        }
        val name = "${UUID.randomUUID()}.$normalized"
        val directory = File(projectDir(context, projectId), "assets").apply { mkdirs() }
        val target = File(directory, name)
        var total = 0L
        try {
            input.use { source -> target.outputStream().buffered().use { output ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= 50L * 1024 * 1024) { "حجم فایل باید حداکثر ۵۰ مگابایت باشد." }
                    output.write(buffer, 0, count)
                }
            } }
            require(total > 0) { "فایل انتخاب‌شده خالی است." }
            return PREFIX + name
        } catch (error: Exception) {
            target.delete()
            throw error
        }
    }

    fun isStoredAsset(value: String): Boolean = value.startsWith(PREFIX)

    fun relativePath(value: String): String {
        val name = value.removePrefix(PREFIX)
        require(name.matches(Regex("[A-Za-z0-9-]+\\.(jpg|png|webp|gif|mp3|m4a|wav|ogg|mp4|webm|pdf|ttf|otf|woff|woff2|txt|css|js)"))) { "مسیر فایل پروژه نامعتبر است." }
        return "assets/$name"
    }

    fun deleteAsset(context: Context, projectId: String, reference: String) {
        if (!isStoredAsset(reference)) return
        val name = reference.removePrefix(PREFIX)
        if (!name.matches(Regex("[A-Za-z0-9-]+\\.(jpg|png|webp|gif|mp3|m4a|wav|ogg|mp4|webm|pdf|ttf|otf|woff|woff2|txt|css|js)"))) return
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

    /**
     * Returns validated project-local files for inclusion in an offline Android assets bundle.
     * Paths are generated by AppStudio and never taken from user-controlled archive entries.
     */
    fun exportEntries(context: Context, projectId: String): List<Pair<String, ByteArray>> {
        val assetsDir = File(projectDir(context, projectId), "assets")
        if (!assetsDir.exists()) return emptyList()
        require(assetsDir.isDirectory) { "مسیر منابع پروژه پوشه معتبر نیست." }
        val allowed = Regex("[A-Za-z0-9-]+\\.(jpg|png|webp|gif|mp3|m4a|wav|ogg|mp4|webm|pdf|ttf|otf|woff|woff2|txt|css|js)")
        val files = assetsDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name }
            ?: throw IllegalStateException("خواندن فهرست منابع پروژه ممکن نشد.")
        var totalBytes = 0L
        return files.map { file ->
            require(allowed.matches(file.name)) { "نام فایل منبع پروژه پشتیبانی نمی‌شود: ${file.name}" }
            val canonicalRoot = assetsDir.canonicalFile
            require(file.canonicalFile.parentFile == canonicalRoot) { "مسیر منبع پروژه خارج از پوشه مجاز است." }
            require(file.length() in 1..(50L * 1024 * 1024)) { "هر منبع باید بین ۱ بایت تا ۵۰ مگابایت باشد: ${file.name}" }
            totalBytes += file.length()
            require(totalBytes <= 200L * 1024 * 1024) { "حجم کل منابع پروژه از ۲۰۰ مگابایت بیشتر است." }
            "app/src/main/assets/assets/${file.name}" to file.readBytes()
        }
    }

    /** Returns project-owned binary assets for the on-device APK builder. */
    fun listBuildMedia(context: Context, projectId: String): List<Pair<String, File>> {
        val assetsDir = File(projectDir(context, projectId), "assets")
        if (!assetsDir.exists()) return emptyList()
        require(assetsDir.isDirectory) { "مسیر منابع پروژه پوشه معتبر نیست." }
        val allowed = Regex("[A-Za-z0-9-]+\\.(jpg|png|webp|gif|mp3|m4a|wav|ogg|mp4|webm|pdf|ttf|otf|woff|woff2|txt|css|js)")
        val files = assetsDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name }
            ?: throw IllegalStateException("خواندن فهرست منابع پروژه ممکن نشد.")
        var totalBytes = 0L
        return files.map { file ->
            require(allowed.matches(file.name)) { "نام فایل منبع پروژه پشتیبانی نمی‌شود: ${file.name}" }
            require(file.canonicalFile.parentFile == assetsDir.canonicalFile) { "مسیر منبع پروژه خارج از پوشه مجاز است." }
            require(file.length() in 1..(50L * 1024 * 1024)) { "هر منبع باید بین ۱ بایت تا ۵۰ مگابایت باشد: ${file.name}" }
            totalBytes += file.length()
            require(totalBytes <= 200L * 1024 * 1024) { "حجم کل منابع پروژه از ۲۰۰ مگابایت بیشتر است." }
            "assets/${file.name}" to file
        }
    }

    /** Returns file references selected by file buttons that are absent from the project's build media list. */
    fun missingButtonMediaReferences(references: List<String>, availableRelativePaths: Set<String>): List<String> =
        references.distinct().filter { reference ->
            val path = if (isStoredAsset(reference)) runCatching { relativePath(reference) }.getOrNull() else null
            path == null || path !in availableRelativePaths
        }

    fun exportHtml(context: Context, projectId: String, html: String): String {
        val assetsDir = File(projectDir(context, projectId), "assets")
        val allowedExtensions = "jpg|jpeg|png|webp|gif|mp3|m4a|wav|ogg|mp4|webm|pdf|ttf|otf|woff|woff2"
        val attributePattern = Regex(
            """(?i)(src|href)\s*=\s*(['"])assets/([A-Za-z0-9-]+\.(?:$allowedExtensions))\2"""
        )
        val cssUrlPattern = Regex(
            """(?i)url\(\s*(['"]?)assets/([A-Za-z0-9-]+\.(?:$allowedExtensions))\1\s*\)"""
        )
        val inlined = attributePattern.replace(html) { match ->
            val dataUri = assetDataUri(assetsDir, match.groupValues[3])
            if (dataUri == null) match.value else "${match.groupValues[1]}=\"$dataUri\""
        }
        val inlinedCss = cssUrlPattern.replace(inlined) { match ->
            val dataUri = assetDataUri(assetsDir, match.groupValues[2])
            if (dataUri == null) match.value else "url(\"$dataUri\")"
        }
        // Background music is configured in the generated runtime's JSON object,
        // not an HTML src attribute; inline it as well for standalone HTML exports.
        val scriptAssetPattern = Regex(
            """(?i)(["']musicSrc["']\s*:\s*["'])assets/([A-Za-z0-9-]+\.(?:$allowedExtensions))(["'])"""
        )
        return scriptAssetPattern.replace(inlinedCss) { match ->
            val dataUri = assetDataUri(assetsDir, match.groupValues[2])
            if (dataUri == null) match.value else match.groupValues[1] + dataUri + match.groupValues[3]
        }
    }

    private fun assetDataUri(assetsDir: File, fileName: String): String? {
        if (!fileName.matches(Regex("""[A-Za-z0-9-]+\.(?:jpg|jpeg|png|webp|gif|mp3|m4a|wav|ogg|mp4|webm|pdf|ttf|otf|woff|woff2)""", RegexOption.IGNORE_CASE))) {
            return null
        }
        val file = File(assetsDir, fileName)
        if (!file.isFile || file.length() !in 1..(50L * 1024 * 1024)) return null
        val mime = when (file.extension.lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "wav" -> "audio/wav"
            "ogg" -> "audio/ogg"
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "pdf" -> "application/pdf"
            "ttf" -> "font/ttf"
            "otf" -> "font/otf"
            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            else -> "application/octet-stream"
        }
        val encoded = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
        return "data:$mime;base64,$encoded"
    }
}
