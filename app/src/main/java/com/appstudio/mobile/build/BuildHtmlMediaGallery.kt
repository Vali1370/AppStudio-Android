package com.appstudio.mobile.build

/**
 * Applies safe responsive video defaults without auto-rendering every project asset.
 * Assets are packaged independently and appear only when their assigned button is expanded.
 */
internal object BuildHtmlMediaGallery {
    fun append(html: String, @Suppress("UNUSED_PARAMETER") mediaPaths: List<String>): String {
        if (html.contains("appstudio-video-defaults")) return html
        val responsiveVideoStyle = """
            <style id="appstudio-video-defaults">
              video,.appstudio-video{display:block !important;width:min(100%,420px) !important;max-width:420px !important;max-height:65vh !important;height:auto !important;object-fit:contain !important;margin:16px auto !important;background:#000;border-radius:12px}
              @media(min-width:700px){video,.appstudio-video{width:min(100%,560px) !important;max-width:560px !important;max-height:72vh !important}}
            </style>
        """.trimIndent()
        val headClose = Regex("""</head\\s*>""", RegexOption.IGNORE_CASE).find(html)
        return if (headClose != null) {
            html.substring(0, headClose.range.first) + responsiveVideoStyle + "\\n" + html.substring(headClose.range.first)
        } else {
            responsiveVideoStyle + "\\n" + html
        }
    }
}
