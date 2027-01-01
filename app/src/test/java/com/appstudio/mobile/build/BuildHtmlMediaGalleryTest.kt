package com.appstudio.mobile.build

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildHtmlMediaGalleryTest {
    @Test
    fun doesNotAutomaticallyRenderUnassignedProjectMedia() {
        val html = "<html><head></head><body><h1>درس</h1></body></html>"
        val generated = BuildHtmlMediaGallery.append(
            html,
            listOf("assets/cover.png", "assets/lesson.mp4", "assets/voice.mp3", "assets/manual.pdf"),
        )

        assertFalse(generated.contains("appstudio-media-library"))
        assertFalse(generated.contains("<img"))
        assertFalse(generated.contains("<video"))
        assertFalse(generated.contains("<audio"))
        assertFalse(generated.contains("appstudio-pdf://open/"))
        assertTrue(generated.contains("appstudio-video-defaults"))
        assertTrue(generated.contains("<h1>درس</h1>"))
    }

    @Test
    fun preservesMediaExplicitlyPlacedInUserHtml() {
        val html = """<html><head></head><body><img src="assets/cover.png"><video controls src="assets/lesson.mp4"></video></body></html>"""
        val generated = BuildHtmlMediaGallery.append(html, listOf("assets/cover.png", "assets/lesson.mp4"))

        assertTrue(generated.contains("""<img src="assets/cover.png">"""))
        assertTrue(generated.contains("""<video controls src="assets/lesson.mp4">"""))
        assertFalse(generated.contains("appstudio-media-library"))
    }

    @Test
    fun doesNotDuplicateResponsiveStyle() {
        val html = """<html><head><style id="appstudio-video-defaults"></style></head><body></body></html>"""
        val generated = BuildHtmlMediaGallery.append(html, listOf("assets/video.mp4"))
        assertTrue(generated.indexOf("appstudio-video-defaults") == generated.lastIndexOf("appstudio-video-defaults"))
    }
}
