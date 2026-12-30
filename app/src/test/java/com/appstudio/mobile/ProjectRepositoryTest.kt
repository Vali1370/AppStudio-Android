package com.appstudio.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ProjectRepositoryTest {


    @Test
    fun importedProjectAssetIsCopiedAndIncludedInOfflineBundle() {
        val context = RuntimeEnvironment.getApplication()
        val projectId = java.util.UUID.randomUUID().toString()
        val payload = "offline-audio-fixture".toByteArray(Charsets.UTF_8)
        val reference = ProjectAssets.storeFile(
            context = context,
            projectId = projectId,
            displayName = "voice-sample.mp3",
            mimeType = "audio/mpeg",
            input = java.io.ByteArrayInputStream(payload)
        )
        try {
            assertTrue(ProjectAssets.isStoredAsset(reference))
            assertTrue(ProjectAssets.relativePath(reference).startsWith("assets/"))
            val exported = ProjectAssets.exportEntries(context, projectId)
            assertEquals(1, exported.size)
            assertTrue(exported.single().first.endsWith(".mp3"))
            assertTrue(exported.single().second.contentEquals(payload))
        } finally {
            ProjectAssets.deleteProject(context, projectId)
        }
    }

    @Test
    fun standaloneHtmlExportEmbedsReferencedAudioAndLeavesMissingAssetsUntouched() {
        val context = RuntimeEnvironment.getApplication()
        val projectId = java.util.UUID.randomUUID().toString()
        val payload = "offline-audio-export".toByteArray(Charsets.UTF_8)
        val reference = ProjectAssets.storeFile(
            context = context,
            projectId = projectId,
            displayName = "voice.mp3",
            mimeType = "audio/mpeg",
            input = java.io.ByteArrayInputStream(payload)
        )
        val fontPayload = "offline-font-export".toByteArray(Charsets.UTF_8)
        val fontReference = ProjectAssets.storeFile(
            context = context,
            projectId = projectId,
            displayName = "sample.woff2",
            mimeType = "font/woff2",
            input = java.io.ByteArrayInputStream(fontPayload)
        )
        try {
            val relativePath = ProjectAssets.relativePath(reference)
            val fontRelativePath = ProjectAssets.relativePath(fontReference)
            val html = """<html><head><style>@font-face{font-family:Sample;src:url('$fontRelativePath')}</style></head><body><audio controls src="$relativePath"></audio><img src="assets/missing.png"></body></html>"""
            val exported = ProjectAssets.exportHtml(context, projectId, html)
            val expected = android.util.Base64.encodeToString(payload, android.util.Base64.NO_WRAP)
            val expectedFont = android.util.Base64.encodeToString(fontPayload, android.util.Base64.NO_WRAP)
            assertTrue(exported.contains("src=\"data:audio/mpeg;base64,$expected\""))
            assertTrue(exported.contains("url(\"data:font/woff2;base64,$expectedFont\")"))
            assertTrue(exported.contains("src=\"assets/missing.png\""))
            assertTrue(!exported.contains(relativePath))
        } finally {
            ProjectAssets.deleteProject(context, projectId)
        }
    }

    @Test
    fun standaloneHtmlExportEmbedsBackgroundMusicConfiguredInRuntimeJson() {
        val context = RuntimeEnvironment.getApplication()
        val projectId = java.util.UUID.randomUUID().toString()
        val payload = "background-music-fixture".toByteArray(Charsets.UTF_8)
        val reference = ProjectAssets.storeFile(
            context = context,
            projectId = projectId,
            displayName = "ambient.mp3",
            mimeType = "audio/mpeg",
            input = java.io.ByteArrayInputStream(payload)
        )
        try {
            val settings = StudioAppSettings(backgroundMusicRef = reference, backgroundMusicEnabled = true)
            val html = AppStudioRuntimeSettings.inject("<html><body>hello</body></html>", settings, projectId)
            val exported = ProjectAssets.exportHtml(context, projectId, html)
            val expected = android.util.Base64.encodeToString(payload, android.util.Base64.NO_WRAP)
            assertTrue(exported.contains("data:audio/mpeg;base64,$expected"))
            assertTrue(!exported.contains("assets/ambient.mp3"))
        } finally {
            ProjectAssets.deleteProject(context, projectId)
        }
    }

    @Test
    fun appSettingsSurviveProjectSaveAndReload() {
        val context = RuntimeEnvironment.getApplication()
        val projectId = java.util.UUID.randomUUID().toString()
        val settings = StudioAppSettings(
            darkMode = true,
            fontScale = 1.25f,
            appSoundEnabled = false,
            backgroundMusicRef = "appstudio-asset:ambient.mp3",
            backgroundMusicEnabled = true,
            backgroundMusicLoop = false,
            backgroundMusicVolume = 0.35f,
            showSettingsButton = false,
            backgroundImageRef = "appstudio-asset:wallpaper.webp",
            backgroundImageFit = "contain",
            buttonShape = "pill",
            buttonEffect = "glossy",
            buttonRadius = 22,
            buttonDepth = 9,
            buttonShadowIntensity = 0.6f,
            buttonLightAngle = 210,
            buttonGradientEnabled = true,
            buttonBorderWidth = 2,
            buttonAnimationEnabled = false,
            reduceVisualEffects = true,
            buttonFillColor = "#123456",
            buttonTextColor = "#F0F0F0",
            buttonBorderColor = "#ABCDEF"
        )
        val project = StudioProject(
            id = projectId,
            name = "تنظیمات مستقل",
            createdAt = 1L,
            updatedAt = 1L,
            html = ProjectRepository.defaultHtml(),
            blocks = emptyList(),
            appSettings = settings
        )
        ProjectRepository.save(context, listOf(project))
        val restored = ProjectRepository.load(context).single { it.id == projectId }
        assertEquals(settings, restored.appSettings)
    }

    @Test
    fun runtimeSettingsApplyBackgroundAndRaisedButtonEffects() {
        val settings = StudioAppSettings(
            backgroundImageRef = "appstudio-asset:wallpaper.png",
            backgroundImageFit = "contain",
            buttonShape = "pill",
            buttonEffect = "neumorphic",
            buttonDepth = 8,
            buttonShadowIntensity = 0.5f,
            buttonFillColor = "#123456",
            buttonTextColor = "#F0F0F0",
            buttonBorderColor = "#ABCDEF"
        )
        val html = AppStudioRuntimeSettings.inject("<html><head></head><body><button>Go</button></body></html>", settings)
        assertTrue(html.contains("assets/wallpaper.png"))
        assertTrue(html.contains("backgroundSize = defaults.backgroundFit"))
        assertTrue(html.contains("buttonShape"))
        assertTrue(html.contains("neumorphic"))
        assertTrue(html.contains("button:active"))
        assertTrue(html.contains("inset 0 2px"))
        assertTrue(html.contains("Math.cos(angle * Math.PI / 180)"))
        assertTrue(html.contains("prefers-reduced-motion"))
        assertTrue(html.contains("#123456"))
        assertTrue(html.contains("#F0F0F0"))
        assertTrue(html.contains("#ABCDEF"))
    }

    @Test
    fun projectBlockIdsSurviveLocalSaveAndReload() {
        val context = RuntimeEnvironment.getApplication()
        val projectId = java.util.UUID.randomUUID().toString()
        val firstBlockId = java.util.UUID.randomUUID().toString()
        val secondBlockId = java.util.UUID.randomUUID().toString()
        val project = StudioProject(
            id = projectId,
            name = "شناسه‌های پایدار",
            createdAt = 1L,
            updatedAt = 1L,
            html = ProjectRepository.defaultHtml(),
            blocks = listOf(
                StudioBlock(firstBlockId, "text", "اول"),
                StudioBlock(secondBlockId, "button", "دوم")
            )
        )

        ProjectRepository.save(context, listOf(project))

        val restored = ProjectRepository.load(context).single { it.id == projectId }
        assertEquals(listOf(firstBlockId, secondBlockId), restored.blocks.map { it.id })
    }

    @Test
    fun namedButtonMenuGroupsSurviveProjectSaveAndReload() {
        val context = RuntimeEnvironment.getApplication()
        val projectId = java.util.UUID.randomUUID().toString()
        val project = StudioProject(
            id = projectId,
            name = "منوهای مستقل",
            createdAt = 1L,
            updatedAt = 1L,
            html = ProjectRepository.defaultHtml(),
            blocks = listOf(
                StudioBlock("button-1", "button", "خانه", menuGroup = "منوی اصلی", buttonBorderColor = "#E53935"),
                StudioBlock("button-2", "button", "تنظیمات", menuGroup = "منوی اصلی"),
                StudioBlock("button-3", "button", "پشتیبانی", menuGroup = "راهنما")
            )
        )

        ProjectRepository.save(context, listOf(project))

        val restored = ProjectRepository.load(context).single { it.id == projectId }
        assertEquals(
            listOf("منوی اصلی", "منوی اصلی", "راهنما"),
            restored.blocks.map { it.menuGroup }
        )
        assertEquals("#E53935", restored.blocks.first().buttonBorderColor)
    }

    @Test
    fun individualButtonShapeAndEffectSurviveProjectSaveAndReload() {
        val context = RuntimeEnvironment.getApplication()
        val projectId = java.util.UUID.randomUUID().toString()
        val project = StudioProject(
            id = projectId,
            name = "ظاهر اختصاصی دکمه‌ها",
            createdAt = 1L,
            updatedAt = 1L,
            html = ProjectRepository.defaultHtml(),
            blocks = listOf(
                StudioBlock(
                    "pill-button", "button", "ورود",
                    buttonShape = "pill", buttonEffect = "glossy", buttonRadius = 24
                ),
                StudioBlock(
                    "circle-button", "button", "＋",
                    buttonShape = "circle", buttonEffect = "neumorphic", buttonRadius = 48
                )
            )
        )

        ProjectRepository.save(context, listOf(project))

        val restored = ProjectRepository.load(context).single { it.id == projectId }
        assertEquals("pill", restored.blocks[0].buttonShape)
        assertEquals("glossy", restored.blocks[0].buttonEffect)
        assertEquals(24, restored.blocks[0].buttonRadius)
        assertEquals("circle", restored.blocks[1].buttonShape)
        assertEquals("neumorphic", restored.blocks[1].buttonEffect)
    }

    @Test
    fun conditionalButtonActionSettingsSurviveProjectSaveAndReload() {
        val context = RuntimeEnvironment.getApplication()
        val projectId = java.util.UUID.randomUUID().toString()
        val project = StudioProject(
            id = projectId,
            name = "شرط دکمه",
            createdAt = 1L,
            updatedAt = 1L,
            html = ProjectRepository.defaultHtml(),
            blocks = listOf(
                StudioBlock(
                    "conditional-button", "button", "ادامه",
                    buttonAction = "alert",
                    buttonTarget = "شروع",
                    buttonActions = listOf(
                        ButtonActionStep("url", "https://example.com", "confirm", "باز کردن پیوند؟")
                    )
                )
            )
        )

        ProjectRepository.save(context, listOf(project))

        val restored = ProjectRepository.load(context).single { it.id == projectId }
        val step = restored.blocks.single().buttonActions.single()
        assertEquals("confirm", step.condition)
        assertEquals("باز کردن پیوند؟", step.conditionMessage)
        assertEquals("https://example.com", step.target)
    }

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
