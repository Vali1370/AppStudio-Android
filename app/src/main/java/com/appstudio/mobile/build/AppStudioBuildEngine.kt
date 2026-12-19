package com.appstudio.mobile.build

import android.content.Context
import android.os.Build
import com.vibe.build.engine.apk.AndroidApkBuilder
import com.vibe.build.engine.compiler.JavacCompiler
import com.vibe.build.engine.dex.D8DexConverter
import com.vibe.build.engine.model.BuildResult
import com.vibe.build.engine.model.CompileInput
import com.vibe.build.engine.pipeline.DefaultBuildPipeline
import com.vibe.build.engine.resource.Aapt2ResourceCompiler
import com.vibe.build.engine.sign.DebugApkSigner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

data class AppStudioBuildMedia(
    val relativePath: String,
    val source: File,
)

object AppStudioBuildEngine {
    suspend fun buildHtmlProject(
        context: Context,
        projectId: String,
        appLabel: String,
        packageName: String,
        html: String,
        media: List<AppStudioBuildMedia> = emptyList(),
        launcherIconPng: ByteArray? = null,
        versionCode: Int = 1,
        versionName: String = "1.0",
    ): BuildResult = withContext(Dispatchers.IO) {
        check(Build.VERSION.SDK_INT >= 29) {
            "ساخت APK با موتور فعلی به اندروید ۱۰ یا بالاتر نیاز دارد."
        }
        require(packageName.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+"))) {
            "شناسه بسته معتبر نیست."
        }
        require(projectId.matches(Regex("[A-Za-z0-9_-]{1,80}"))) {
            "شناسه پروژه نامعتبر است."
        }
        require(appLabel.isNotBlank() && appLabel.length <= 40) { "نام برنامه باید بین ۱ تا ۴۰ نویسه باشد." }
        require(versionCode > 0) { "کد نسخه باید مثبت باشد." }
        require(versionName.matches(Regex("[A-Za-z0-9.+-]{1,32}"))) { "نام نسخه معتبر نیست." }

        val appContext = context.applicationContext
        val workspace = File(appContext.filesDir, "appstudio-builds/$projectId")
        val assetsDir = File(workspace, "src/main/assets")
        val resourcesDir = File(workspace, "src/main/res")
        assetsDir.deleteRecursively()
        resourcesDir.deleteRecursively()
        assetsDir.mkdirs()
        resourcesDir.mkdirs()

        val canonicalAssets = assetsDir.canonicalFile.toPath()
        val seenPaths = mutableSetOf<String>()
        var totalMediaBytes = 0L
        media.forEach { item ->
            require(item.relativePath.startsWith("assets/")) { "رسانه باید داخل پوشه assets باشد." }
            require(seenPaths.add(item.relativePath)) { "مسیر رسانه تکراری است: ${item.relativePath}" }
            val target = File(assetsDir, item.relativePath.removePrefix("assets/")).canonicalFile
            require(target.toPath().startsWith(canonicalAssets)) { "مسیر رسانه خارج از پوشه پروژه است." }
            require(item.source.isFile) { "فایل رسانه پیدا نشد: ${item.relativePath}" }
            require(item.source.length() in 1..(50L * 1024 * 1024)) { "هر فایل رسانه باید حداکثر ۵۰ مگابایت باشد." }
            totalMediaBytes += item.source.length()
            require(totalMediaBytes <= 200L * 1024 * 1024) { "حجم کل رسانه‌ها از ۲۰۰ مگابایت بیشتر است." }
            target.parentFile?.mkdirs()
            item.source.copyTo(target, overwrite = true)
        }

        if (launcherIconPng != null) {
            require(launcherIconPng.isNotEmpty() && launcherIconPng.size <= 2 * 1024 * 1024) {
                "فایل آیکون خالی یا بزرگ‌تر از ۲ مگابایت است."
            }
            val iconDir = File(resourcesDir, "mipmap-mdpi").apply { mkdirs() }
            File(iconDir, "ic_launcher.png").writeBytes(launcherIconPng)
        }

        val safeLabel = appLabel
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
        val iconAttribute = if (launcherIconPng != null) "android:icon=\"@mipmap/ic_launcher\"" else ""

        val manifest = """
            <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                package="$packageName"
                android:versionCode="$versionCode"
                android:versionName="$versionName">
                <uses-permission android:name="android.permission.INTERNET" />
                <uses-sdk android:minSdkVersion="29" android:targetSdkVersion="35" />
                <application android:label="$safeLabel"
                    $iconAttribute
                    android:allowBackup="false"
                    android:usesCleartextTraffic="false"
                    android:theme="@android:style/Theme.Material.Light.NoActionBar">
                    <activity android:name=".MainActivity" android:exported="true">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
        """.trimIndent()

        val javaSource = """
            package $packageName;

            import android.app.Activity;
            import android.os.Bundle;
            import android.webkit.WebView;
            import android.webkit.WebViewClient;

            public final class MainActivity extends Activity {
                @Override
                protected void onCreate(Bundle savedInstanceState) {
                    super.onCreate(savedInstanceState);
                    WebView webView = new WebView(this);
                    webView.getSettings().setJavaScriptEnabled(true);
                    webView.getSettings().setDomStorageEnabled(true);
                    // The generated page and its bundled media share the app's local asset origin.
                    webView.getSettings().setAllowFileAccess(true);
                    webView.getSettings().setAllowFileAccessFromFileURLs(true);
                    webView.getSettings().setAllowUniversalAccessFromFileURLs(false);
                    webView.getSettings().setMediaPlaybackRequiresUserGesture(false);
                    webView.setWebViewClient(new WebViewClient());
                    setContentView(webView);
                    webView.loadUrl("file:///android_asset/index.html");
                }
            }
        """.trimIndent()

        val pipeline = DefaultBuildPipeline(
            appContext,
            Aapt2ResourceCompiler(appContext),
            JavacCompiler(appContext),
            D8DexConverter(appContext),
            AndroidApkBuilder(appContext),
            DebugApkSigner(appContext),
        )
        val generatedHtml = BuildHtmlMediaGallery.append(html, media.map { it.relativePath })
        val result = pipeline.run(
            CompileInput(
                projectId = projectId,
                projectName = appLabel,
                packageName = packageName,
                workingDirectory = workspace.absolutePath,
                sourceFiles = mapOf("MainActivity.java" to javaSource),
                assetFiles = mapOf("index.html" to generatedHtml),
                manifestContents = manifest,
                minSdk = 29,
                targetSdk = 35,
                versionCode = versionCode,
                versionName = versionName,
            ),
        )

        if (result.status == com.vibe.build.engine.model.BuildStatus.SUCCESS && media.isNotEmpty()) {
            val signedApk = result.artifacts.firstOrNull { it.stage == com.vibe.build.engine.model.BuildStage.SIGN }
                ?: throw IllegalStateException("APK امضاشده برای بررسی منابع پیدا نشد.")
            val apkFile = File(signedApk.path)
            check(apkFile.isFile && apkFile.length() > 0) { "فایل APK خروجی برای بررسی منابع موجود نیست." }
            ZipFile(apkFile).use { zip ->
                val missing = media.map { it.relativePath }.filter { zip.getEntry(it) == null }
                check(missing.isEmpty()) {
                    "فایل‌های زیر داخل APK نهایی بسته‌بندی نشده‌اند: ${missing.joinToString()}"
                }
            }
        }
        result
    }
}