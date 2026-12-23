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

    @Test
    fun buttonsWithSameMenuNameAreGroupedIntoOneIndependentList() {
        val html = buildHtmlFromBlocks(
            listOf(
                CanvasBlock(kind = "دکمه", text = "صفحه اول", menuGroup = "منوی اصلی"),
                CanvasBlock(kind = "دکمه", text = "صفحه دوم", menuGroup = "منوی اصلی"),
                CanvasBlock(kind = "دکمه", text = "پشتیبانی", menuGroup = "راهنما")
            ),
            "آزمایش گروه‌بندی"
        )

        val mainMenu = html.substringAfter("<h2>منوی اصلی</h2>").substringBefore("</section>")
        val helpMenu = html.substringAfter("<h2>راهنما</h2>").substringBefore("</section>")
        assertTrue(mainMenu.contains("صفحه اول"))
        assertTrue(mainMenu.contains("صفحه دوم"))
        assertFalse(mainMenu.contains("پشتیبانی"))
        assertTrue(helpMenu.contains("پشتیبانی"))
        assertTrue(html.contains("appstudio-menu-options"))
    }
}
