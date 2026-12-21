package com.appstudio.mobile.build

internal object BuildHtmlMediaGallery {
    fun append(html: String, mediaPaths: List<String>): String {
        val cards = mediaPaths.distinct().sorted().mapNotNull { path ->
            val name = path.removePrefix("assets/")
            if (path != "assets/$name" || !name.matches(Regex("""[A-Za-z0-9-]+\.(jpg|jpeg|png|webp|gif|mp4|webm|mp3|m4a|wav|ogg|pdf)"""))) return@mapNotNull null
            val isPdf = name.substringAfterLast('.').equals("pdf", ignoreCase = true)
            val escapedName = Regex.escape(name)
            val referencedByMarkup = Regex(
                """(?is)(?:src|href)\s*=\s*(['"])(?:\./)?assets/$escapedName\1"""
            ).containsMatchIn(html)
            val referencedByCss = Regex(
                """(?is)url\(\s*(['"]?)(?:\./)?assets/$escapedName\1\s*\)"""
            ).containsMatchIn(html)
            val hasNativePdfLink = html.contains("appstudio-pdf://open/assets/$name", ignoreCase = true)
            if ((referencedByMarkup || referencedByCss) &&
                (!isPdf || hasNativePdfLink)
            ) return@mapNotNull null
            val safeName = name.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
            val content = when (name.substringAfterLast('.').lowercase()) {
                "jpg", "jpeg", "png", "webp", "gif" -> """<img src="assets/$safeName" alt="$safeName" loading="lazy">"""
                "mp4", "webm" -> """<video controls playsinline preload="metadata"><source src="assets/$safeName"></video>"""
                "mp3", "m4a", "wav", "ogg" -> """<audio controls preload="metadata"><source src="assets/$safeName"></audio>"""
                "pdf" -> """<a class="appstudio-pdf-link" href="appstudio-pdf://open/assets/$safeName">📄 مشاهده فایل PDF: $safeName</a>"""
                else -> return@mapNotNull null
            }
            """<article class="appstudio-media-card"><h3>$safeName</h3>$content</article>"""
        }
        // !important prevents user-authored full-screen rules from making videos
        // overflow the mobile viewport. Intrinsic aspect ratio is preserved.
        val responsiveVideoStyle = """
            <style id="appstudio-video-defaults">
              video,.appstudio-video{display:block !important;width:min(100%,420px) !important;max-width:420px !important;max-height:65vh !important;height:auto !important;object-fit:contain !important;margin:16px auto !important;background:#000;border-radius:12px}
              @media(min-width:700px){video,.appstudio-video{width:min(100%,560px) !important;max-width:560px !important;max-height:72vh !important}}
            </style>
        """.trimIndent()
        val styledHtml = if (html.contains("appstudio-video-defaults")) html else {
            val headClose = Regex("""</head\s*>""", RegexOption.IGNORE_CASE).find(html)
            if (headClose != null) html.substring(0, headClose.range.first) + responsiveVideoStyle + "\n" + html.substring(headClose.range.first)
            else responsiveVideoStyle + "\n" + html
        }
        if (cards.isEmpty()) return styledHtml
        val section = """
            <section class="appstudio-media-library" aria-label="رسانه‌های پروژه">
              <h2>تصاویر، ویدیوها، صوت‌ها و اسناد</h2>
              <div class="appstudio-media-grid">%%CARDS%%</div>
            </section>
            <style>
              .appstudio-media-library{margin:28px auto;max-width:900px}
              .appstudio-media-grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(220px,1fr));gap:16px}
              .appstudio-media-card{min-width:0;padding:14px;border:1px solid #dbe3ee;border-radius:14px;background:#fff;overflow:hidden}
              .appstudio-media-card h3{font-size:14px;overflow-wrap:anywhere}
              .appstudio-media-card img,.appstudio-media-card object{display:block;width:100%;max-height:420px;object-fit:contain;border-radius:10px}
              .appstudio-media-card video{display:block;width:min(100%,420px) !important;max-width:420px !important;max-height:65vh !important;height:auto !important;object-fit:contain !important;margin:12px auto;border-radius:10px;background:#000}
              .appstudio-media-card audio{width:100%}
              .appstudio-pdf-link{display:block;padding:18px;border-radius:10px;background:#eef4ff;color:#174b91;text-decoration:none;font-weight:600}
            </style>
        """.trimIndent().replace("%%CARDS%%", cards.joinToString("\n"))
        val bodyClose = Regex("""</body\s*>""", RegexOption.IGNORE_CASE).find(styledHtml)
        return if (bodyClose != null) styledHtml.substring(0, bodyClose.range.first) + section + "\n" + styledHtml.substring(bodyClose.range.first) else styledHtml + "\n" + section
    }
}