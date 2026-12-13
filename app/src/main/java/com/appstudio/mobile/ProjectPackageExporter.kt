package com.appstudio.mobile

import android.content.Context
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Exports a ready-to-open Android Studio project containing the offline web app. */
object ProjectPackageExporter {
    fun createZip(
        context: Context,
        project: StudioProject,
        appLabelInput: String = project.name,
        packageIdInput: String = "com.appstudio.generated",
        launcherIconPng: ByteArray? = null,
        versionNameInput: String = "1.0.0",
        versionCodeInput: Int = 1
    ): ByteArray {
        val packageId = packageIdInput.trim()
        require(isValidPackageId(packageId)) { "شناسه بسته معتبر نیست؛ نمونه: com.example.myapp" }
        val versionName = versionNameInput.trim()
        require(isValidVersionName(versionName)) { "نام نسخه فقط می‌تواند شامل حروف لاتین، عدد، نقطه، خط تیره و + باشد (حداکثر ۳۲ نویسه)." }
        require(versionCodeInput > 0) { "کد نسخه باید عدد صحیح مثبت باشد." }
        val safeLabel = appLabelInput.trim().ifBlank { project.name }.take(40)
        val html = ProjectAssets.exportHtml(context, project.id, project.html)
        val manifest = JSONObject()
            .put("format", "appstudio-android-project")
            .put("formatVersion", 1)
            .put("projectName", project.name)
            .put("appLabel", safeLabel)
            .put("applicationId", packageId)
            .put("versionName", versionName)
            .put("versionCode", versionCodeInput)
            .put("createdAt", project.createdAt)
            .put("exportedAt", System.currentTimeMillis())
            .put("entryPoint", "app/src/main/assets/index.html")
            .put("offlineReady", true)
            .toString(2)
        val appLabel = safeLabel
            .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&#39;")
        val guide = """
            پروژه اندروید ${project.name}

            ساخت APK:
            1. ZIP را از حالت فشرده خارج کنید.
            2. پوشه را در Android Studio باز کنید.
            3. Gradle Sync را انجام دهید.
            4. از منوی Build گزینه Build APK(s) را اجرا کنید.
            5. برای انتشار، APK را با کلید امضای شخصی خود امضا کنید.

            نام نسخه: ${versionName}
            کد نسخه: ${versionCodeInput}
            برای هر به‌روزرسانی منتشرشده، versionCode را افزایش دهید.

            این بسته سورس پروژه Android است، نه فایل APK آماده.
            برنامه با پوسته Android و WebView آفلاین اجرا می‌شود.
            کلید امضا یا اطلاعات محرمانه در این بسته قرار ندارد.
        """.trimIndent()

        return ByteArrayOutputStream().use { buffer ->
            ZipOutputStream(buffer).use { zip ->
                addText(zip, "index.html", html)
                addText(zip, "project.json", manifest)
                addText(zip, "README_FA.txt", guide)
                addText(zip, "settings.gradle", """
                    pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
                    dependencyResolutionManagement {
                        repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
                        repositories { google(); mavenCentral() }
                    }
                    rootProject.name = "${safeFileName(safeLabel)}"
                    include(":app")
                """.trimIndent())
                addText(zip, "build.gradle", """
                    plugins {
                        id 'com.android.application' version '8.7.3' apply false
                    }
                """.trimIndent())
                addText(zip, "gradle.properties", """
                    org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
                    android.useAndroidX=true
                """.trimIndent())
                addText(zip, "app/build.gradle", """
                    plugins { id 'com.android.application' }
                    android {
                        namespace '$packageId'
                        compileSdk 35
                        defaultConfig {
                            applicationId '$packageId'
                            minSdk 24
                            targetSdk 35
                            versionCode ${versionCodeInput}
                            versionName '$versionName'
                        }
                    }
                """.trimIndent())
                addText(zip, "app/src/main/AndroidManifest.xml", """
                    <?xml version="1.0" encoding="utf-8"?>
                    <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                        <application
                            android:label="$appLabel"
                            android:icon="@drawable/ic_launcher"
                            android:theme="@android:style/Theme.Material.Light.NoActionBar"
                            android:usesCleartextTraffic="false">
                            <activity android:name=".MainActivity" android:exported="true">
                                <intent-filter>
                                    <action android:name="android.intent.action.MAIN" />
                                    <category android:name="android.intent.category.LAUNCHER" />
                                </intent-filter>
                            </activity>
                        </application>
                    </manifest>
                """.trimIndent())
                val javaPath = "app/src/main/java/${packageId.replace('.', '/')}/MainActivity.java"
                addText(zip, javaPath, """
                    package $packageId;
                    import android.app.Activity;
                    import android.os.Bundle;
                    import android.webkit.WebSettings;
                    import android.webkit.WebView;
                    import android.webkit.WebViewClient;

                    public class MainActivity extends Activity {
                        @Override
                        protected void onCreate(Bundle state) {
                            super.onCreate(state);
                            WebView webView = new WebView(this);
                            WebSettings settings = webView.getSettings();
                            settings.setJavaScriptEnabled(true);
                            settings.setDomStorageEnabled(true);
                            settings.setAllowFileAccess(true);
                            settings.setAllowContentAccess(false);
                            settings.setAllowFileAccessFromFileURLs(false);
                            settings.setAllowUniversalAccessFromFileURLs(false);
                            webView.setWebViewClient(new WebViewClient());
                            setContentView(webView);
                            webView.loadUrl("file:///android_asset/index.html");
                        }
                    }
                """.trimIndent())
                if (launcherIconPng != null) {
                    addBytes(zip, "app/src/main/res/drawable-nodpi/ic_launcher.png", launcherIconPng)
                } else {
                    addText(zip, "app/src/main/res/drawable/ic_launcher.xml", """
                        <?xml version="1.0" encoding="utf-8"?>
                        <vector xmlns:android="http://schemas.android.com/apk/res/android"
                            android:width="48dp" android:height="48dp"
                            android:viewportWidth="48" android:viewportHeight="48">
                            <path android:fillColor="#258DDF" android:pathData="M0,0h48v48h-48z"/>
                            <path android:fillColor="#FFFFFF" android:pathData="M24,7L6,40h8l10,-19 10,19h8z"/>
                            <path android:fillColor="#FFFFFF" android:pathData="M18,31h12v5h-12z"/>
                        </vector>
                    """.trimIndent())
                }
                addText(zip, "app/src/main/assets/index.html", html)
            }
            buffer.toByteArray()
        }
    }

    fun isValidVersionName(value: String): Boolean =
        value.matches(Regex("[A-Za-z0-9][A-Za-z0-9._+-]{0,31}"))

    fun isValidPackageId(value: String): Boolean {
        val parts = value.split('.')
        return parts.size >= 2 && parts.all { it.matches(Regex("[A-Za-z][A-Za-z0-9_]*")) }
    }

    private fun addBytes(zip: ZipOutputStream, path: String, content: ByteArray) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(content)
        zip.closeEntry()
    }

    private fun addText(zip: ZipOutputStream, path: String, content: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    fun safeFileName(name: String): String {
        val cleaned = name.trim()
            .replace(Regex("[^A-Za-z0-9\\u0600-\\u06FF_-]+"), "-")
            .trim('-', '_')
            .take(48)
        return cleaned.ifBlank { "appstudio-project" }
    }
}
