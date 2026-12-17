package com.appstudio.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlEditorSupportTest {
    @Test
    fun blankDocumentGetsACompleteHtmlShell() {
        val result = appendHtmlSnippet("", "<h1>Welcome</h1>")

        assertTrue(result.startsWith("<!doctype html>"))
        assertTrue(result.contains("<body>\n<h1>Welcome</h1>\n</body>"))
        assertTrue(result.endsWith("</html>"))
    }

    @Test
    fun snippetIsInsertedBeforeClosingBodyTag() {
        val document = "<html><body><p>Existing</p></body></html>"

        val result = appendHtmlSnippet(document, "<button>Next</button>")

        assertEquals(
            "<html><body><p>Existing</p><button>Next</button>\n</body></html>",
            result
        )
    }

    @Test
    fun snippetIsAppendedWhenBodyTagIsMissing() {
        val result = appendHtmlSnippet("<main>Content</main>", "<p>Added</p>")

        assertEquals("<main>Content</main>\n<p>Added</p>", result)
    }

    @Test
    fun builtInTemplatesContainAccessibleFormTableAndNavigation() {
        val templates = htmlSnippetTemplates().toMap()

        assertTrue(templates.containsKey("فرم"))
        assertTrue(templates.getValue("فرم").contains("type=\"email\""))
        assertTrue(templates.getValue("فرم").contains("for=\"full-name\""))
        assertTrue(templates.containsKey("جدول"))
        assertTrue(templates.getValue("جدول").contains("<thead>"))
        assertTrue(templates.getValue("جدول").contains("overflow-x:auto"))
        assertTrue(templates.containsKey("منو"))
        assertTrue(templates.getValue("منو").contains("aria-label=\"منوی اصلی\""))
        assertEquals(7, templates.size)
    }
}
