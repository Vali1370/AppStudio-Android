package com.appstudio.mobile

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ProjectPackageExporterTest {
    @Test
    fun exportedProjectZipIsWrittenForGeneratedBuild() {
        val context = RuntimeEnvironment.getApplication()
        val project = StudioProject(
            id = "ci-export-validation",
            name = "CI Export Validation",
            createdAt = 1L,
            updatedAt = 1L,
            html = """<!doctype html><html lang="fa"><head><meta charset="utf-8"></head><body><h1>CI export test</h1></body></html>""",
            blocks = emptyList()
        )

        val archive = ProjectPackageExporter.createZip(
            context = context,
            project = project,
            appLabelInput = """CI & "Export" Test""",
            packageIdInput = "com.appstudio.ci.exporttest",
            versionNameInput = "1.2.3",
            versionCodeInput = 7
        )

        val output = File("build/outputs/generated-project.zip")
        output.parentFile?.mkdirs()
        output.writeBytes(archive)
        assertTrue("Generated project ZIP must not be empty", output.isFile && output.length() > 0L)
    }
}
