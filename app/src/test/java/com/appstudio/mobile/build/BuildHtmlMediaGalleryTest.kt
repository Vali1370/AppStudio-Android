package com.appstudio.mobile.build

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildHtmlMediaGalleryTest {
    @Test
    fun addsOfflineViewersForImagesVideoAudioAndPdf() {
        val html = "<html><body><h1>درس</h1></body></html>"
        val generated = BuildHtmlMediaGallery.append(
            html,
            listOf(
                "assets/cover.png",
                "assets/lesson.mp4",
                "assets/voice.mp3",
                "assets/manual.pdf",
            ),
        )

        assertTrue(generated.contains("<img src=\"assets/cover.png\""))
        assertTrue(generated.contains("<video controls"))
        assertTrue(generated.contains("max-height:65vh !important"))
        assertTrue(generated.contains("width:min(100%,420px) !important"))
        assertTrue(generated.contains("object-fit:contain !important"))
        assertTrue(generated.contains("<audio controls"))
        assertTrue(generated.contains("appstudio-pdf://open/assets/manual.pdf"))
        assertTrue(generated.contains("مشاهده فایل PDF"))
        assertTrue(generated.contains("appstudio-media-library"))
        assertTrue(generated.indexOf("appstudio-media-library") < generated.indexOf("</body>"))
    }

    @Test
    fun addsNativePdfViewerLinkWhenUserHtmlContainsUnsupportedIframe() {
        val html = """<html><body><iframe src="assets/manual.pdf"></iframe></body></html>"""
        val generated = BuildHtmlMediaGallery.append(html, listOf("assets/manual.pdf"))

        assertTrue(generated.contains("appstudio-pdf://open/assets/manual.pdf"))
    }

    @Test
    fun doesNotDuplicateMediaAlreadyReferencedByUserHtml() {
        val html = """<html><body><img src="assets/cover.png"></body></html>"""
        val generated = BuildHtmlMediaGallery.append(html, listOf("assets/cover.png"))

        assertFalse(generated.contains("appstudio-media-library"))
        assertTrue(generated.contains("<img src=\"assets/cover.png\">"))
        assertTrue(generated.contains("max-height:65vh !important"))
    }

    @Test
    fun doesNotTreatPlainTextFilenameAsAnExistingMediaReference() {
        val html = "<html><body><p>نام فایل cover.png در این درس آمده است.</p></body></html>"
        val generated = BuildHtmlMediaGallery.append(html, listOf("assets/cover.png"))

        assertTrue(generated.contains("<img src=\"assets/cover.png\""))
        assertTrue(generated.contains("appstudio-media-library"))
    }

    @Test
    fun recognizesMediaReferencedByCssUrl() {
        val html = """<html><head><style>.hero{background-image:url('assets/cover.png')}</style></head><body></body></html>"""
        val generated = BuildHtmlMediaGallery.append(html, listOf("assets/cover.png"))

        assertTrue(generated.contains("background-image:url('assets/cover.png')"))
        assertFalse(generated.contains("appstudio-media-library"))
    }

    @Test
    fun ignoresUnsafeAndUnsupportedPaths() {
        val generated = BuildHtmlMediaGallery.append(
            "<html><body>صفحه</body></html>",
            listOf("../secret.png", "assets/file.exe", "assets/subfolder/video.mp4"),
        )

        assertFalse(generated.contains("appstudio-media-library"))
    }
}