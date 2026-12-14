package com.appstudio.mobile

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProjectRepositoryTest {

    @Test
    fun defaultStarterPageIncludesResponsiveSectionsAndWorkingInteractionHooks() {
        val html = ProjectRepository.defaultHtml("نمونه تست")

        assertTrue(html.contains("<!doctype html>"))
        assertTrue(html.contains("name=\"viewport\""))
        assertTrue(html.contains("<nav aria-label=\"ناوبری اصلی\">"))
        assertTrue(html.contains("id=\"features\""))
        assertTrue(html.contains("id=\"contact\""))
        assertTrue(html.contains("@media(max-width:560px)"))
        assertTrue(html.contains("id=\"counterButton\""))
        assertTrue(html.contains("addEventListener('click'"))
        assertTrue(html.contains("addEventListener('input'"))
        assertTrue(html.contains("<title>نمونه تست</title>"))
    }

    @Test
    fun defaultStarterPageEscapesUserSuppliedTitle() {
        val html = ProjectRepository.defaultHtml("<script>alert('x')</script>")

        assertTrue(html.contains("&lt;script&gt;"))
        assertTrue(!html.contains("<title><script>"))
        assertTrue(!html.contains("<div class=\"brand\"><script>"))
    }
}
