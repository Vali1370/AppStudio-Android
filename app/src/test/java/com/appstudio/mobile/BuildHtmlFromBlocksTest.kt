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
    fun supportsExpandedButtonActionsInGeneratedHtml() {
        val html = buildHtmlFromBlocks(
            listOf(
                CanvasBlock(kind = "دکمه", text = "پیام", buttonAction = "alert", buttonTarget = "سلام"),
                CanvasBlock(kind = "دکمه", text = "کپی", buttonAction = "copy", buttonTarget = "متن نمونه"),
                CanvasBlock(kind = "دکمه", text = "اشتراک", buttonAction = "share", buttonTarget = "متن اشتراکی"),
                CanvasBlock(kind = "دکمه", text = "پیامک", buttonAction = "sms", buttonTarget = "+491234567"),
                CanvasBlock(kind = "دکمه", text = "نقشه", buttonAction = "map", buttonTarget = "Berlin"),
                CanvasBlock(kind = "دکمه", text = "نمایش بخش", buttonAction = "toggle", buttonTarget = "details")
            ),
            "آزمایش عملکرد دکمه‌ها"
        )

        assertTrue(html.contains("window.alert('سلام')"))
        assertTrue(html.contains("navigator.clipboard"))
        assertTrue(html.contains("navigator.share"))
        assertTrue(html.contains("location.href='sms:+491234567'"))
        assertTrue(html.contains("google.com/maps/search"))
        assertTrue(html.contains("e.hidden=!e.hidden"))
    }

    @Test
    fun buttonConfirmationIsIncludedOnlyWhenConfigured() {
        val confirmed = buildHtmlFromBlocks(
            listOf(CanvasBlock(kind = "دکمه", text = "حذف", buttonAction = "url", buttonTarget = "https://example.com", buttonConfirmation = "ادامه می‌دهید؟")),
            "تأیید"
        )
        val ordinary = buildHtmlFromBlocks(
            listOf(CanvasBlock(kind = "دکمه", text = "خانه", buttonAction = "back")),
            "بدون تأیید"
        )
        assertTrue(confirmed.contains("window.confirm('ادامه می‌دهید؟')"))
        assertTrue(confirmed.contains("window.open('https://example.com'"))
        assertFalse(ordinary.contains("window.confirm("))
    }

    @Test
    fun fileButtonConfirmationRunsOnlyWhenItsMenuIsOpened() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(kind = "دکمه", text = "نمایش فایل", buttonAction = "file", buttonTarget = "appstudio-asset:clip.mp4", buttonConfirmation = "فایل را باز می‌کنید؟")),
            "تأیید رسانه"
        )
        assertTrue(html.contains("return window.confirm('فایل را باز می‌کنید؟')"))
        assertTrue(html.contains("<summary"))
        assertTrue(html.contains("<video controls"))
    }

    @Test
    fun buttonRunsConfiguredActionsInOrder() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(kind = "دکمه", text = "شروع", buttonAction = "alert", buttonTarget = "مرحله اول", buttonActions = listOf(
                ButtonActionStep("alert", "مرحله دوم"), ButtonActionStep("url", "https://example.com")
            ))),
            "زنجیره عملکرد"
        )
        val first = html.indexOf("window.alert('مرحله اول')")
        val second = html.indexOf("window.alert('مرحله دوم')")
        val third = html.indexOf("window.open('https://example.com'")
        assertTrue(first >= 0)
        assertTrue(second > first)
        assertTrue(third > second)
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
