package com.appstudio.mobile.build

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AppStudioBuildAssetPathsTest {
    @Test
    fun preservesProjectAssetsSubdirectoryForWebViewAndPdfViewer() {
        assertEquals(
            "assets/lesson.pdf",
            AppStudioBuildAssetPaths.toAssetsDirectoryPath("assets/lesson.pdf"),
        )
    }

    @Test
    fun rejectsTraversalAndNestedUnapprovedPaths() {
        assertThrows(IllegalArgumentException::class.java) {
            AppStudioBuildAssetPaths.toAssetsDirectoryPath("assets/../secret.pdf")
        }
        assertThrows(IllegalArgumentException::class.java) {
            AppStudioBuildAssetPaths.toAssetsDirectoryPath("assets/subfolder/lesson.pdf")
        }
    }
}
