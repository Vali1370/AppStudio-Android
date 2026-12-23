package com.appstudio.mobile

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildHtmlButtonMenuTest {
    @Test
    fun rendersImageOnlyInsideCollapsedButtonSubmenu() {
        val html = BuildHtmlButtonMenu.render("button-1", "نمایش عکس", "color:#fff", "appstudio-asset:photo.png")
        assertTrue(html.contains("<details"))
        assertTrue(html.contains("<summary"))
        assertTrue(html.contains("نمایش عکس"))
        assertTrue(html.contains("""<img src="assets/photo.png""""))
        assertFalse(html.contains("window.open"))
    }

    @Test
    fun rendersVideoAndAudioControlsInsideSubmenu() {
        val video = BuildHtmlButtonMenu.render("v1", "ویدیو", "", "appstudio-asset:clip.mp4")
        val audio = BuildHtmlButtonMenu.render("a1", "موسیقی", "", "appstudio-asset:track.mp3")
        assertTrue(video.contains("<video controls"))
        assertTrue(audio.contains("<audio controls"))
        assertTrue(video.contains("<details"))
        assertTrue(audio.contains("<details"))
    }

    @Test
    fun rendersPdfUsingNativeViewerRoute() {
        val html = BuildHtmlButtonMenu.render("pdf1", "جزوه", "", "appstudio-asset:manual.pdf")
        assertTrue(html.contains("appstudio-pdf://open/assets/manual.pdf"))
        assertTrue(html.contains("<details"))
    }
}
