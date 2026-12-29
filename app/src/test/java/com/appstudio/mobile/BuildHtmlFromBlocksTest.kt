package com.appstudio.mobile

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildHtmlFromBlocksTest {
    @Test
    fun rendersStoredImageVideoAndAudioBlocksOnThePreviewPage() {
        val html = buildHtmlFromBlocks(
            listOf(
                CanvasBlock(kind = "تصویر", text = "appstudio-asset:photo.png"),
                CanvasBlock(kind = "ویدیو", text = "appstudio-asset:clip.mp4"),
                CanvasBlock(kind = "صوت", text = "appstudio-asset:track.mp3")
            ),
            "آزمایش رسانه"
        )

        assertTrue(html.contains("<img src=\"assets/photo.png\""))
        assertTrue(html.contains("<video controls"))
        assertTrue(html.contains("src=\"assets/clip.mp4\""))
        assertTrue(html.contains("<audio controls"))
        assertTrue(html.contains("src=\"assets/track.mp3\""))
    }

    @Test
    fun generatedPageIncludesProjectScopedSettingsAndBackgroundMusicRuntime() {
        val html = buildHtmlFromBlocks(
            emptyList(),
            "تنظیمات آزمایش",
            StudioAppSettings(
                backgroundMusicRef = "appstudio-asset:ambient.mp3",
                backgroundMusicEnabled = true,
                backgroundMusicLoop = true,
                backgroundMusicVolume = 0.4f
            ),
            "project-settings-test"
        )

        assertTrue(html.contains("assets/ambient.mp3"))
        assertTrue(html.contains("musicEnabled"))
        assertTrue(html.contains("musicLoop"))
        assertTrue(html.contains("appstudio-user-settings-v1:"))
        assertTrue(html.contains("project-settings-test"))
        assertTrue(html.contains("appstudio-settings-panel"))
        assertTrue(html.contains("appstudio:media-open"))
        assertTrue(html.contains("appstudio:media-closed"))
    }

    @Test
    fun fileButtonAndVisualVideoBlockBothAppearInTheGeneratedPage() {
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

        assertTrue(html.contains("appstudio-video-page-trigger"))
        assertTrue(html.contains("data-media-src=" + '"' + "assets/clip.mp4" + '"'))
        assertTrue(html.contains("نمایش ویدیو"))
        assertTrue(html.contains("appStudioOpenVideo"))
        assertTrue(html.contains("<video controls"))
        assertTrue(html.contains("src=\"assets/clip.mp4\""))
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

        assertTrue(html.contains("main>button,.appstudio-menu-options>button{display:block;width:100%"))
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
        assertTrue(confirmed.contains("__appstudioNav.location.href='https://example.com'"))
        assertFalse(ordinary.contains("window.confirm("))
    }

    @Test
    fun fileButtonConfirmationRunsOnlyWhenItsMenuIsOpened() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(kind = "دکمه", text = "نمایش فایل", buttonAction = "file", buttonTarget = "appstudio-asset:clip.mp4", buttonConfirmation = "فایل را باز می‌کنید؟")),
            "تأیید رسانه"
        )
        assertTrue(html.contains("if(window.confirm('فایل را باز می‌کنید؟')){window.appStudioOpenVideo(this)}"))
        assertTrue(html.contains("appstudio-video-page-trigger"))
        assertTrue(html.contains("data-media-src=" + '"' + "assets/clip.mp4" + '"'))
        assertFalse(html.contains("<video controls"))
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
        val third = html.indexOf("__appstudioNav.location.href='https://example.com'")
        assertTrue(first >= 0)
        assertTrue(second > first)
        assertTrue(third > second)
    }

    @Test
    fun asyncButtonStepsWaitForPreviousStepAndDelayIsBounded() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(
                kind = "دکمه",
                text = "اجرای مراحل",
                buttonAction = "copy",
                buttonTarget = "متن",
                buttonActions = listOf(
                    ButtonActionStep("delay", "1500"),
                    ButtonActionStep("alert", "پایان")
                )
            )),
            "مراحل غیرهمزمان"
        )
        val copy = html.indexOf("await navigator.clipboard.writeText('متن')")
        val delay = html.indexOf("await new Promise(resolve=>setTimeout(resolve,1500))")
        val alert = html.indexOf("window.alert('پایان')")
        assertTrue(html.contains("(async()=>{"))
        assertTrue(copy >= 0)
        assertTrue(delay > copy)
        assertTrue(alert > delay)
    }

    @Test
    fun chainedNavigationReservesItsTabBeforeAsyncStepsCanTriggerPopupBlocking() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(
                kind = "دکمه",
                text = "کپی و بازکردن",
                buttonAction = "copy",
                buttonTarget = "متن",
                buttonActions = listOf(ButtonActionStep("url", "https://example.com"))
            )),
            "ناوبری پس از عملیات غیرهمزمان"
        )
        val reserve = html.indexOf("const __appstudioNav=window.open('about:blank','_blank')")
        val clipboard = html.indexOf("await navigator.clipboard.writeText('متن')")
        val navigate = html.indexOf("__appstudioNav.location.href='https://example.com'")
        assertTrue(reserve >= 0)
        assertTrue(clipboard > reserve)
        assertTrue(navigate > clipboard)
        assertTrue(html.contains("if(__appstudioNav)__appstudioNav.opener=null"))
    }

    @Test
    fun conditionalNavigationUsesTheReservedTabAndClosesItWhenUnused() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(
                kind = "دکمه",
                text = "ادامه",
                buttonAction = "copy",
                buttonTarget = "متن",
                buttonActions = listOf(
                    ButtonActionStep("url", "https://example.com", "confirm", "اجازه می‌دهید؟")
                )
            )),
            "بستن پنجره خالی"
        )
        assertTrue(html.contains("const __appstudioStop=()=>{if(__appstudioNav&&!__appstudioNav.closed)__appstudioNav.close()}"))
        assertTrue(html.contains("if(window.confirm('اجازه می‌دهید؟')){if(__appstudioNav){__appstudioNav.location.href='https://example.com'}else{window.open('https://example.com','_blank','noopener')}}"))
        assertTrue(html.contains("__appstudioNav.location.href==='about:blank'"))
    }

    @Test
    fun conditionalButtonStepStopsTheRemainingChainWhenUserDeclines() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(
                kind = "دکمه",
                text = "شروع",
                buttonAction = "alert",
                buttonTarget = "مرحله اول",
                buttonActions = listOf(
                    ButtonActionStep("alert", "مرحله مشروط", "confirm", "این مرحله اجرا شود؟"),
                    ButtonActionStep("alert", "مرحله پایانی")
                )
            )),
            "شرط مرحله"
        )
        val guard = html.indexOf("if(window.confirm('این مرحله اجرا شود؟')){window.alert('مرحله مشروط')}")
        val conditionalAction = html.indexOf("window.alert('مرحله مشروط')")
        val finalAction = html.indexOf("window.alert('مرحله پایانی')")
        assertTrue(guard >= 0)
        assertTrue(conditionalAction > guard)
        assertTrue(finalAction > conditionalAction)
    }

    @Test
    fun inputEqualsConditionPromptsAndStopsWhenValueDoesNotMatch() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(kind = "دکمه", text = "ادامه", buttonAction = "alert", buttonTarget = "شروع", buttonActions = listOf(
                ButtonActionStep("alert", "مرحله محرمانه", "input_equals", "کد را وارد کنید", "2468"),
                ButtonActionStep("alert", "پایان")
            ))),
            "شرط ورودی"
        )
        assertTrue(html.contains("const v=window.prompt('کد را وارد کنید');return v!==null&&v==='2468'"))
        assertTrue(html.indexOf("window.alert('مرحله محرمانه')") > html.indexOf("window.prompt("))
        assertTrue(html.indexOf("window.alert('پایان')") > html.indexOf("window.alert('مرحله محرمانه')"))
    }

    @Test
    fun elementExistsConditionChecksTheConfiguredPageElementId() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(
                kind = "دکمه",
                text = "ادامه",
                buttonAction = "alert",
                buttonTarget = "شروع",
                buttonActions = listOf(
                    ButtonActionStep("alert", "مرحله مشروط", "element_exists", conditionValue = "payment-panel"),
                    ButtonActionStep("alert", "پایان")
                )
            )),
            "شرط وجود بخش"
        )
        assertTrue(html.contains("if(!!document.getElementById('payment-panel')){window.alert('مرحله مشروط')}"))
        assertTrue(html.indexOf("window.alert('مرحله مشروط')") > html.indexOf("getElementById('payment-panel')"))
        assertTrue(html.indexOf("window.alert('پایان')") > html.indexOf("window.alert('مرحله مشروط')"))
    }

    @Test
    fun elementVisibleConditionChecksVisibilityAndConfiguredPageElementId() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(
                kind = "دکمه",
                text = "ادامه",
                buttonAction = "alert",
                buttonTarget = "شروع",
                buttonActions = listOf(
                    ButtonActionStep("alert", "مرحله مشروط", "element_visible", conditionValue = "details-panel"),
                    ButtonActionStep("alert", "پایان")
                )
            )),
            "شرط قابل مشاهده بودن"
        )
        assertTrue(html.contains("const e=document.getElementById('details-panel');if(!e||e.hidden)return false"))
        assertTrue(html.contains("s.display!=='none'&&s.visibility!=='hidden'"))
        assertTrue(html.indexOf("window.alert('مرحله مشروط')") > html.indexOf("getComputedStyle(e)"))
        assertTrue(html.indexOf("window.alert('پایان')") > html.indexOf("window.alert('مرحله مشروط')"))
    }

    @Test
    fun inputNotEmptyConditionStopsWhenUserCancelsOrEntersBlankValue() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(
                kind = "دکمه",
                text = "ادامه",
                buttonAction = "alert",
                buttonTarget = "شروع",
                buttonActions = listOf(
                    ButtonActionStep("alert", "مرحله مشروط", "input_not_empty", "نام را وارد کنید"),
                    ButtonActionStep("alert", "پایان")
                )
            )),
            "شرط ورودی غیرخالی"
        )
        assertTrue(html.contains("const v=window.prompt('نام را وارد کنید');return v!==null&&v.trim().length>0"))
        assertTrue(html.indexOf("window.alert('مرحله مشروط')") > html.indexOf("window.prompt("))
        assertTrue(html.indexOf("window.alert('پایان')") > html.indexOf("window.alert('مرحله مشروط')"))
    }

    @Test
    fun conditionalStepRunsAlternativeActionAndContinuesTheFollowingChain() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(
                kind = "دکمه",
                text = "شاخه",
                buttonAction = "alert",
                buttonTarget = "شروع",
                buttonActions = listOf(
                    ButtonActionStep(
                        action = "alert",
                        target = "مسیر بله",
                        condition = "confirm",
                        conditionMessage = "ادامه؟",
                        conditionFalseAction = "alert",
                        conditionFalseTarget = "مسیر خیر"
                    ),
                    ButtonActionStep("alert", "مرحله بعدی")
                )
            )),
            "شاخه شرطی"
        )
        assertTrue(html.contains("if(window.confirm('ادامه؟')){window.alert('مسیر بله')}else{window.alert('مسیر خیر')}"))
        assertTrue(html.indexOf("window.alert('مرحله بعدی')") > html.indexOf("window.alert('مسیر خیر')"))
        assertFalse(html.contains("__appstudioStop();return"))
    }

    @Test
    fun falseBranchNavigationIsIncludedWhenReservingTheDestinationTab() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(
                kind = "دکمه",
                text = "شاخه",
                buttonAction = "alert",
                buttonTarget = "شروع",
                buttonActions = listOf(
                    ButtonActionStep(
                        action = "alert",
                        target = "بله",
                        condition = "confirm",
                        conditionMessage = "ادامه؟",
                        conditionFalseAction = "url",
                        conditionFalseTarget = "https://example.com/no"
                    )
                )
            )),
            "ناوبری شاخه جایگزین"
        )
        assertTrue(html.contains("const __appstudioNav=window.open('about:blank','_blank')"))
        assertTrue(html.contains("else{if(__appstudioNav){__appstudioNav.location.href='https://example.com/no'}"))
    }

    @Test
    fun eachConditionalBranchCanRunMultipleActionsBeforeTheNextStep() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(
                kind = "دکمه",
                text = "شاخه چندمرحله‌ای",
                buttonAction = "alert",
                buttonTarget = "شروع",
                buttonActions = listOf(
                    ButtonActionStep(
                        action = "alert",
                        target = "بله ۱",
                        condition = "confirm",
                        conditionMessage = "ادامه؟",
                        conditionFalseAction = "alert",
                        conditionFalseTarget = "خیر ۱",
                        conditionTrueActions = listOf(ButtonBranchAction("alert", "بله ۲")),
                        conditionFalseActions = listOf(ButtonBranchAction("alert", "خیر ۲"))
                    ),
                    ButtonActionStep("alert", "پس از شاخه")
                )
            )),
            "شاخه چندمرحله‌ای"
        )
        assertTrue(html.contains("if(window.confirm('ادامه؟')){window.alert('بله ۱');window.alert('بله ۲')}else{window.alert('خیر ۱');window.alert('خیر ۲')}"))
        assertTrue(html.indexOf("window.alert('پس از شاخه')") > html.indexOf("window.alert('خیر ۲')"))
    }

    @Test
    fun branchCanBeginWithAdditionalActionsWhenItsPrimaryActionIsEmpty() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(
                kind = "دکمه",
                text = "شاخه",
                buttonAction = "alert",
                buttonTarget = "شروع",
                buttonActions = listOf(
                    ButtonActionStep(
                        action = "none",
                        condition = "confirm",
                        conditionMessage = "ادامه؟",
                        conditionTrueActions = listOf(ButtonBranchAction("alert", "فقط مسیر بله")),
                        conditionFalseActions = listOf(ButtonBranchAction("alert", "فقط مسیر خیر"))
                    )
                )
            )),
            "شاخه بدون عملکرد اصلی"
        )
        assertTrue(html.contains("if(window.confirm('ادامه؟')){window.alert('فقط مسیر بله')}else{window.alert('فقط مسیر خیر')}"))
    }

    @Test
    fun nestedBranchNavigationReservesTheNavigationWindow() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(
                kind = "دکمه",
                text = "ناوبری شاخه",
                buttonAction = "alert",
                buttonTarget = "شروع",
                buttonActions = listOf(
                    ButtonActionStep(
                        action = "alert",
                        target = "بله",
                        condition = "confirm",
                        conditionMessage = "ادامه؟",
                        conditionFalseActions = listOf(ButtonBranchAction("url", "https://example.com/branch"))
                    )
                )
            )),
            "ناوبری مسیر شرطی"
        )
        assertTrue(html.contains("const __appstudioNav=window.open('about:blank','_blank')"))
        assertTrue(html.contains("else{if(__appstudioNav){__appstudioNav.location.href='https://example.com/branch'}"))
    }

    @Test
    fun unconditionalButtonStepsDoNotAddConfirmationPrompts() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(
                kind = "دکمه",
                text = "ادامه",
                buttonAction = "alert",
                buttonTarget = "اول",
                buttonActions = listOf(ButtonActionStep("alert", "دوم"))
            )),
            "بدون شرط"
        )
        assertFalse(html.contains("if(!window.confirm("))
    }

    @Test
    fun delayStepClampsInvalidAndExcessiveValues() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(
                kind = "دکمه",
                text = "مکث",
                buttonAction = "delay",
                buttonTarget = "999999"
            )),
            "مکث امن"
        )
        assertTrue(html.contains("setTimeout(resolve,30000)"))
        assertFalse(html.contains("setTimeout(resolve,999999)"))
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


    @Test
    fun inputNotEqualsConditionStopsWhenValueMatchesOrPromptIsCancelled() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(kind = "دکمه", text = "ادامه", buttonAction = "alert", buttonTarget = "شروع", buttonActions = listOf(
                ButtonActionStep("alert", "مرحله مشروط", "input_not_equals", "کد را وارد کنید", "2468")
            ))),
            "شرط عدم تطبیق"
        )
        assertTrue(html.contains("return v!==null&&v!=='2468'"))
        assertTrue(html.contains("if((()=>{const v=window.prompt('کد را وارد کنید')"))
    }

    @Test
    fun inputContainsConditionRequiresTheEnteredTextToContainConfiguredPhrase() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(kind = "دکمه", text = "ادامه", buttonAction = "alert", buttonTarget = "شروع", buttonActions = listOf(
                ButtonActionStep("alert", "مرحله مشروط", "input_contains", "متن را وارد کنید", "تأیید")
            ))),
            "شرط شامل عبارت"
        )
        assertTrue(html.contains("return v!==null&&v.includes('تأیید')"))
        assertTrue(html.contains("window.prompt('متن را وارد کنید')"))
    }

    @Test
    fun nestedConditionalBranchRendersBothPathsAndKeepsNavigationReserved() {
        val html = buildHtmlFromBlocks(
            listOf(CanvasBlock(
                kind = "دکمه",
                text = "شروع",
                buttonAction = "alert",
                buttonTarget = "آغاز",
                buttonActions = listOf(
                    ButtonActionStep(
                        action = "none",
                        condition = "confirm",
                        conditionMessage = "شرط اصلی؟",
                        conditionTrueActions = listOf(
                            ButtonBranchAction(
                                action = "none",
                                condition = "confirm",
                                conditionMessage = "شرط داخلی؟",
                                conditionTrueActions = listOf(ButtonBranchAction("alert", "نتیجه داخلی بله")),
                                conditionFalseActions = listOf(ButtonBranchAction("url", "https://example.com/nested-no"))
                            )
                        )
                    )
                )
            )),
            "شرط تودرتو"
        )
        assertTrue(html.contains("if(window.confirm('شرط اصلی؟'))"))
        assertTrue(html.contains("if(window.confirm('شرط داخلی؟'))"))
        assertTrue(html.contains("window.alert('نتیجه داخلی بله')"))
        assertTrue(html.contains("__appstudioNav.location.href='https://example.com/nested-no'"))
        assertTrue(html.contains("const __appstudioNav=window.open('about:blank','_blank')"))
    }

}