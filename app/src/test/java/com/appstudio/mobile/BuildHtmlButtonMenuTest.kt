package com.appstudio.mobile

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildHtmlButtonMenuTest {
    @Test
    fun rendersImageAsDedicatedPageTrigger() {
        val html = BuildHtmlButtonMenu.render("button-1", "نمایش عکس", "color:#fff", "appstudio-asset:photo.png")
        assertTrue(html.contains("appstudio-image-page-trigger"))
        assertTrue(html.contains("data-media-src=\"assets/photo.png\""))
        assertTrue(html.contains("data-media-title=\"photo.png\""))
        assertTrue(html.contains("window.appStudioOpenImage(this)"))
        assertFalse(html.contains("<details"))
        assertFalse(html.contains("<img"))
        assertFalse(html.contains("window.open"))
    }

    @Test
    fun imageConfirmationIsPreservedOnDedicatedPageTrigger() {
        val html = BuildHtmlButtonMenu.render(
            "button-confirmed", "نمایش عکس", "color:#fff", "appstudio-asset:photo.png",
            confirmation = "آیا مطمئن هستید؟"
        )
        assertTrue(html.contains("if(window.confirm('آیا مطمئن هستید؟')){window.appStudioOpenImage(this)}"))
        assertTrue(html.contains("data-media-src=\"assets/photo.png\""))
        assertFalse(html.contains("<details"))
    }

    @Test
    fun rendersVideoAsDedicatedPageTriggerInsteadOfInlinePlayer() {
        val video = BuildHtmlButtonMenu.render("v1", "ویدیو", "color:#fff", "appstudio-asset:clip.mp4")
        assertTrue(video.contains("appstudio-video-page-trigger"))
        assertTrue(video.contains("data-media-src=\"assets/clip.mp4\""))
        assertTrue(video.contains("window.appStudioOpenVideo(this)"))
        assertFalse(video.contains("<video"))
        assertFalse(video.contains("<details"))
    }

    @Test
    fun runtimeOpensFullScreenVideoPageAndSupportsBackNavigation() {
        val script = BuildHtmlButtonMenu.runtimeScript()
        assertTrue(script.contains("position:fixed;inset:0"))
        assertTrue(script.contains("video.controls = true"))
        assertTrue(script.contains("video.play()"))
        assertTrue(script.contains("new URL(src, document.baseURI)"))
        assertTrue(script.contains("video.src = resolvedSource"))
        assertTrue(script.contains("history.pushState"))
        assertTrue(script.contains("addEventListener('popstate'"))
        assertTrue(script.contains("closeMediaPage(false)"))
    }

    @Test
    fun generatedPreviewIncludesDedicatedVideoPageRuntime() {
        val html = buildHtmlFromBlocks(
            listOf(
                CanvasBlock(
                    kind = "دکمه",
                    text = "ویدیو",
                    buttonAction = "file",
                    buttonTarget = "appstudio-asset:clip.mp4"
                )
            ),
            "آزمایش"
        )
        assertTrue(html.contains("appStudioOpenVideo"))
        assertTrue(html.contains("history.pushState"))
        assertTrue(html.contains("data-media-src=" + '"' + "assets/clip.mp4" + '"'))
    }

    @Test
    fun rendersAudioAsDedicatedPageTrigger() {
        val audio = BuildHtmlButtonMenu.render("a1", "موسیقی", "", "appstudio-asset:track.mp3")
        assertTrue(audio.contains("appstudio-audio-page-trigger"))
        assertTrue(audio.contains("data-media-src=\"assets/track.mp3\""))
        assertTrue(audio.contains("window.appStudioOpenAudio(this)"))
        assertFalse(audio.contains("<audio"))
        assertFalse(audio.contains("<details"))
    }

    @Test
    fun runtimeOpensDedicatedImageAndAudioPagesAndCleansUpPlayback() {
        val script = BuildHtmlButtonMenu.runtimeScript()
        assertTrue(script.contains("window.appStudioOpenImage"))
        assertTrue(script.contains("window.appStudioOpenAudio"))
        assertTrue(script.contains("object-fit:contain"))
        assertTrue(script.contains("audio.controls = true"))
        assertTrue(script.contains("audio.play()"))
        assertTrue(script.contains("activeAudio.pause()"))
        assertTrue(script.contains("activeImage.removeAttribute('src')"))
        assertTrue(script.contains("history.pushState"))
        assertTrue(script.contains("addEventListener('popstate'"))
    }

    @Test
    fun rendersPdfUsingNativeViewerRoute() {
        val html = BuildHtmlButtonMenu.render("pdf1", "جزوه", "", "appstudio-asset:manual.pdf")
        assertTrue(html.contains("appstudio-pdf://open/assets/manual.pdf"))
        assertTrue(html.contains("class=" + '"' + "appstudio-pdf-button" + '"'))
        assertTrue(html.contains("window.location.href"))
        assertTrue(html.contains("data-appstudio-pdf=" + '"' + "assets/manual.pdf" + '"'))
        assertFalse(html.contains("<details"))
        assertFalse(html.contains("<a class=" + '"' + "appstudio-pdf-link" + '"'))
    }

    @Test
    fun previewImageOpensDedicatedPageWithoutChangingExportedMenuMarkup() {
        val previewScript = previewImagePageScript()
        assertTrue(previewScript.contains("details.appstudio-button-menu > summary"))
        assertTrue(previewScript.contains("appStudioPreviewImagePage"))
        assertTrue(previewScript.contains("new URL(src, document.baseURI)"))
        assertTrue(previewScript.contains("history.pushState"))
        assertTrue(previewScript.contains("addEventListener('popstate'"))
        assertTrue(previewScript.contains("closeImagePage(false)"))
        assertTrue(previewScript.contains("object-fit:contain"))
        val exportedImage = BuildHtmlButtonMenu.render("img1", "عکس", "", "appstudio-asset:photo.png")
        assertTrue(exportedImage.contains("appstudio-image-page-trigger"))
        assertFalse(exportedImage.contains("appStudioPreviewImagePage"))
    }
}
