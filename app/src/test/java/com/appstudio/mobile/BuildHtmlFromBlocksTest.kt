package com.appstudio.mobile

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildHtmlFromBlocksTest {
    @Test
    fun unassignedImageVideoAndAudioAreNotRenderedOnThePage() {
        val html = buildHtmlFromBlocks(
            listOf(
                CanvasBlock(kind = "تصویر", text = "appstudio-asset:photo.png"),
                CanvasBlock(kind = "ویدیو", text = "appstudio-asset:clip.mp4"),
                CanvasBlock(kind = "صوت", text = "appstudio-asset:track.mp3")
            ),
            "آزمایش رسانه"
        )

        assertFalse(html.contains("<img"))
        assertFalse(html.contains("<video"))
        assertFalse(html.contains("<audio"))
    }

    @Test
    fun selectedMediaAppearsOnlyInsideItsCollapsedButtonSubmenu() {
        val html = buildHtmlFromBlocks(
            listOf(
                CanvasBlock(
                    kind = "دکمه",
                    text = "نمایش ویدیو",
                    buttonAction = "file",
                    buttonTarget = "appstudio-asset:clip.mp4"
                ),
                CanvasBlock(kind = "ویدیو", text = "appstudio-asset:clip.mp4")
            ),
            "آزمایش منو"
        )

        val menu = html.substringAfter("<details", "").substringBefore("</details>", "")
        assertTrue(menu.contains("<summary"))
        assertTrue(menu.contains("نمایش ویدیو"))
        assertTrue(menu.contains("<video controls"))
        assertFalse(html.substringBefore("<details").contains("<video"))
    }

    @Test
    fun menuButtonsUseSeparateFullWidthRowsWithVisibleSpacing() {
        val html = buildHtmlFromBlocks(
            listOf(
                CanvasBlock(kind = "دکمه", text = "گزینه اول"),
                CanvasBlock(kind = "دکمه", text = "گزینه دوم")
            ),
            "فهرست دکمه‌ای"
        )

        assertTrue(html.contains("main>button{display:block;width:100%"))
        assertTrue(html.contains("margin:0 0 14px"))
        assertTrue(html.contains("min-height:50px"))
    }
}
