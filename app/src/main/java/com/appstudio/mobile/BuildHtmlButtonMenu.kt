package com.appstudio.mobile

/**
 * Renders a project file only after the user expands its assigned button.
 * The actual file remains packaged in the APK under assets/.
 */
internal object BuildHtmlButtonMenu {
    fun render(id: String, buttonText: String, style: String, storedReference: String, confirmation: String = ""): String {
        val path = ProjectAssets.relativePath(storedReference)
        val safePath = path.escapeMenuHtml()
        val safeName = path.substringAfterLast('/').escapeMenuHtml()
        val safeId = id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.ifBlank { "media-button" }
        val extension = safeName.substringAfterLast('.', "").lowercase()
        val confirmHandler = confirmation.trim().takeIf { it.isNotEmpty() }?.let {
            " onclick=\"" + "return window.confirm('" + it.replace("\\", "\\\\").replace("'", "\\'").replace("\r", "").replace("\n", "").escapeMenuHtml() + "')" + "\""
        } ?: ""
        val viewer = when (extension) {
            "jpg", "jpeg", "png", "webp", "gif" ->
                """<img src="$safePath" alt="$safeName" loading="lazy" style="display:block;max-width:100%;max-height:65vh;height:auto;object-fit:contain;margin:12px auto;border-radius:10px">"""
            "mp4", "webm" ->
                """<video controls playsinline preload="metadata" style="display:block;width:100%;max-width:100%;max-height:65vh;height:auto;object-fit:contain;margin:12px auto;border-radius:10px;background:#101827"><source src="$safePath"></video>"""
            "mp3", "m4a", "wav", "ogg" ->
                """<audio controls preload="none" style="display:block;width:100%;max-width:560px;margin:12px auto"><source src="$safePath"></audio>"""
            "pdf" ->
                """<a class="appstudio-pdf-link" href="appstudio-pdf://open/$safePath">📄 مشاهده فایل PDF: $safeName</a>"""
            else ->
                """<a href="$safePath" download="$safeName" rel="noopener">دریافت فایل: $safeName</a>"""
        }
        return """
            <details class="appstudio-button-menu" id="media-menu-$safeId" style="margin:10px 0">
              <summary$confirmHandler style="$style;border:0;cursor:pointer;list-style:none;display:block">
                $buttonText
              </summary>
              <div class="appstudio-button-submenu" style="margin-top:8px;padding:12px;border:1px solid #dbe3ee;border-radius:12px;background:#fff;overflow:hidden">
                $viewer
              </div>
            </details>
        """.trimIndent()
    }

    private fun String.escapeMenuHtml(): String = replace("&", "&amp;")
        .replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&#39;")
}
