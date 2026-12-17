package com.appstudio.mobile.build

import android.content.Context
import android.os.Build
import com.tyron.common.ApplicationProvider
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
        require(versionCode > 0) { "کد نسخه باید مثبت باشد." }

        val appContext = context.applicationContext
        ApplicationProvider.initialize(appContext)

        val workspace = File(appContext.filesDir, "appstudio-builds/$projectId")
        val assetsDir = File(workspace, "src/main/assets")
        assetsDir.mkdirs()

        val canonicalAssets = assetsDir.canonicalFile.toPath()
        media.forEach { item ->
            require(item.relativePath.isNotBlank()) { "مسیر رسانه خالی است." }
            val target = File(assetsDir, item.relativePath).canonicalFile
            require(target.toPath().startsWith(canonicalAssets)) {
                "مسیر رسانه خارج از پوشه پروژه است."
            }
            require(item.source.isFile) { "فایل رسانه پیدا نشد: ${item.relativePath}" }
            target.parentFile?.mkdirs()
            item.source.copyTo(target, overwrite = true)
        }

        val safeLabel = appLabel
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

        val manifest = """
            <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                package="$packageName">
                <uses-sdk android:minSdkVersion="29" android:targetSdkVersion="35" />
                <uses-permission android:name="android.permission.INTERNET" />
                <application android:label="$safeLabel"
                    android:allowBackup="false"
                    android:usesCleartextTraffic="true"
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
        pipeline.run(
            CompileInput(
                projectId = projectId,
                projectName = appLabel,
                packageName = packageName,
                workingDirectory = workspace.absolutePath,
                sourceFiles = mapOf("MainActivity.java" to javaSource),
                assetFiles = mapOf("index.html" to html),
                manifestContents = manifest,
                minSdk = 29,
                targetSdk = 35,
                versionCode = versionCode,
                versionName = versionName,
            ),
        )
    }
}
