package com.appstudio.mobile

import android.content.Context
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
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
        launcherIconPng?.let(::validateLauncherIconPng)
        val packageId = packageIdInput.trim()
        require(isValidPackageId(packageId)) { "شناسه بسته معتبر نیست؛ نمونه: com.example.myapp" }
        val versionName = versionNameInput.trim()
        require(isValidVersionName(versionName)) { "نام نسخه فقط می‌تواند شامل حروف لاتین، عدد، نقطه، خط تیره و + باشد (حداکثر ۳۲ نویسه)." }
        require(versionCodeInput > 0) { "کد نسخه باید عدد صحیح مثبت باشد." }
        val safeLabel = appLabelInput.trim().ifBlank { project.name }.take(40)
        val configuredHtml = AppStudioRuntimeSettings.inject(project.html, project.appSettings, project.id)
        val html = ProjectAssets.exportHtml(context, project.id, configuredHtml)
        val assetEntries = ProjectAssets.exportEntries(context, project.id)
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

            ساخت APK با Gradle Wrapper:
            1. ZIP را از حالت فشرده خارج کنید.
            2. JDK 17 و Android SDK (API 35) را نصب کنید.
            3. در Linux/macOS دستور chmod +x gradlew و سپس ./gradlew assembleDebug را اجرا کنید.
            4. در Windows دستور gradlew.bat assembleDebug را اجرا کنید.
            5. فایل APK در app/build/outputs/apk/debug/ ساخته می‌شود.
            6. یا پوشه را در Android Studio باز کنید؛ Gradle Wrapper به‌صورت خودکار استفاده می‌شود.
            7. برای ساخت نسخه انتشار، از Build > Generate Signed Bundle / APK استفاده کنید.
            8. بین Android App Bundle (AAB) و APK انتخاب کنید و کلید امضای خود را در Android Studio بسازید یا انتخاب کنید.
            9. فایل کلید و رمز آن را در محل امن و خارج از مخزن نگهداری و پشتیبان‌گیری کنید.
            10. برای انتشار به‌روزرسانی همان برنامه، از همان کلید قبلی استفاده و versionCode را افزایش دهید.

            نکته: دریافت اولیه Gradle 8.9 و وابستگی‌های Android Gradle Plugin به اینترنت نیاز دارد. پس از cache شدن، ساخت‌های بعدی می‌توانند آفلاین انجام شوند (با --offline).

            نام نسخه: ${versionName}
            کد نسخه: ${versionCodeInput}

            این بسته سورس پروژه Android به‌همراه Gradle Wrapper کامل است، نه فایل APK آماده.
            برنامه با پوسته Android و WebView آفلاین اجرا می‌شود.
            هیچ کلید امضا یا رمز عبوری در این بسته قرار ندارد.
            پیکربندی Release آماده است؛ امضای نهایی از طریق Android Studio انجام می‌شود.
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
                        repositories {
                            maven { url = uri('https://maven-central.storage-download.googleapis.com/maven2') }
                            google()
                            mavenCentral()
                        }
                    }
                    rootProject.name = "${safeFileName(safeLabel)}"
                    include(":app")
                """.trimIndent())
                addText(zip, "gradlew", readAssetText(context, "gradle-wrapper/gradlew"))
                addText(zip, "gradlew.bat", readAssetText(context, "gradle-wrapper/gradlew.bat"))
                addText(zip, "gradle/wrapper/gradle-wrapper.properties", readAssetText(context, "gradle-wrapper/gradle-wrapper.properties"))
                context.assets.open("gradle-wrapper/gradle-wrapper.jar").use {
                    addBytes(zip, "gradle/wrapper/gradle-wrapper.jar", it.readBytes())
                }
                addText(zip, "build.gradle", """
                    plugins {
                        id 'com.android.application' version '8.7.3' apply false
                    }
                """.trimIndent())
                addText(zip, "gradle.properties", """
                    org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
                    android.useAndroidX=true
                """.trimIndent())
                addText(zip, ".gitignore", """
                    .gradle/
                    **/build/
                    local.properties
                    *.jks
                    *.keystore
                    signing.properties
                    **/secrets.properties
                """.trimIndent())
                addText(zip, "app/proguard-rules.pro", """
                    # Add project-specific ProGuard/R8 rules here.
                    # Release minification is disabled by default for this generated WebView app.
                """.trimIndent())
                addText(zip, "README_RELEASE_FA.md", """
                    راهنمای ساخت و امضای نسخه انتشار

                    ۱) پروژه را در Android Studio باز و Gradle Sync را کامل کنید.
                    ۲) از منوی Build گزینه Generate Signed Bundle / APK را انتخاب کنید.
                    ۳) برای انتشار در فروشگاه، معمولاً Android App Bundle (AAB) را انتخاب کنید؛ برای نصب مستقیم می‌توانید APK بسازید.
                    ۴) در پنجره امضا، یک keystore جدید بسازید یا keystore قبلی همین برنامه را انتخاب کنید.
                    ۵) رمزها و فایل keystore را خارج از پروژه و مخزن Git نگهداری کنید و چند نسخه پشتیبان امن داشته باشید.
                    ۶) برای به‌روزرسانی همین برنامه، applicationId و کلید امضا باید ثابت بمانند و versionCode افزایش یابد.

                    هشدار: فایل keystore و رمزهای آن را برای دیگران ارسال نکنید و در Git commit نکنید.
                    پیکربندی Release در app/build.gradle حاضر است؛ امضای نهایی عمداً به‌صورت محلی و در Android Studio انجام می‌شود.
                """.trimIndent())
                addText(zip, "app/build.gradle", """
                    plugins { id 'com.android.application' }
                    android {
                        namespace '$packageId'
                        compileSdk 35
                        defaultConfig {
                            applicationId '$packageId'
                            minSdk 29
                            targetSdk 35
                            versionCode ${versionCodeInput}
                            versionName '$versionName'
                        }
                        buildTypes {
                            debug {
                                applicationIdSuffix ".debug"
                                versionNameSuffix "-debug"
                            }
                            release {
                                minifyEnabled false
                                proguardFiles getDefaultProguardFile('proguard-android-optimize.txt'), 'proguard-rules.pro'
                            }
                        }
                    }
                    dependencies {
                        implementation 'androidx.webkit:webkit:1.12.1'
                    }
                """.trimIndent())
                addText(zip, "app/src/main/AndroidManifest.xml", """
                    <?xml version="1.0" encoding="utf-8"?>
                    <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                        <uses-permission android:name="android.permission.INTERNET" />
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
                    import android.webkit.WebResourceRequest;
                    import android.webkit.WebSettings;
                    import android.webkit.WebView;
                    import android.webkit.WebViewClient;
                    import androidx.webkit.WebViewAssetLoader;

                    public class MainActivity extends Activity {
                        @Override
                        protected void onCreate(Bundle state) {
                            super.onCreate(state);
                            WebView webView = new WebView(this);
                            WebSettings settings = webView.getSettings();
                            settings.setJavaScriptEnabled(true);
                            settings.setDomStorageEnabled(true);
                            settings.setAllowFileAccess(false);
                            settings.setAllowContentAccess(false);
                            settings.setAllowFileAccessFromFileURLs(false);
                            settings.setAllowUniversalAccessFromFileURLs(false);

                            WebViewAssetLoader assetLoader = new WebViewAssetLoader.Builder()
                                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                                .build();
                            webView.setWebViewClient(new WebViewClient() {
                                @Override
                                public android.webkit.WebResourceResponse shouldInterceptRequest(
                                        WebView view, WebResourceRequest request) {
                                    return assetLoader.shouldInterceptRequest(request.getUrl());
                                }

                                @Override
                                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                                    return !"appassets.androidplatform.net".equals(request.getUrl().getHost());
                                }
                            });
                            setContentView(webView);
                            webView.loadUrl("https://appassets.androidplatform.net/index.html");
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
                assetEntries.forEach { (path, bytes) -> addBytes(zip, path, bytes) }
            }
            buffer.toByteArray().also { archive ->
                validateArchive(archive, packageId, appLabel, versionName, versionCodeInput)
            }
        }
    }

    /**
     * Re-opens the generated archive before returning it so missing or malformed
     * critical project files are caught at export time, not after sharing the ZIP.
     */
    private fun validateArchive(
        archive: ByteArray,
        packageId: String,
        appLabel: String,
        versionName: String,
        versionCode: Int
    ) {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(archive)).use { input ->
            while (true) {
                val entry = input.nextEntry ?: break
                require(!entry.isDirectory) { "پوشه غیرمنتظره در بسته خروجی: ${entry.name}" }
                require(!entries.containsKey(entry.name)) { "فایل تکراری در بسته خروجی: ${entry.name}" }
                entries[entry.name] = input.readBytes()
                input.closeEntry()
            }
        }

        val requiredEntries = setOf(
            "index.html",
            "project.json",
            "README_FA.txt",
            "settings.gradle",
            "build.gradle",
            "gradle.properties",
            "gradlew",
            "gradlew.bat",
            "gradle/wrapper/gradle-wrapper.jar",
            "gradle/wrapper/gradle-wrapper.properties",
            "app/build.gradle",
            "app/proguard-rules.pro",
            "app/src/main/AndroidManifest.xml",
            "app/src/main/assets/index.html",
            "app/src/main/java/${packageId.replace('.', '/')}/MainActivity.java"
        )
        val missing = requiredEntries - entries.keys
        require(missing.isEmpty()) { "فایل‌های ضروری در بسته خروجی وجود ندارند: ${missing.joinToString()}" }

        val wrapperProperties = entries.getValue("gradle/wrapper/gradle-wrapper.properties")
            .toString(Charsets.UTF_8)
        require(
            wrapperProperties.lineSequence().any {
                it.trim() == "distributionUrl=https\\://services.gradle.org/distributions/gradle-8.9-bin.zip"
            }
        ) { "نشانی Gradle Wrapper در بسته خروجی معتبر نیست." }

        val manifest = JSONObject(entries.getValue("project.json").toString(Charsets.UTF_8))
        require(manifest.optString("applicationId") == packageId) {
            "شناسه بسته در manifest خروجی با تنظیمات برنامه مطابقت ندارد."
        }
        require(manifest.optString("versionName") == versionName) {
            "نام نسخه در manifest خروجی با تنظیمات برنامه مطابقت ندارد."
        }
        require(manifest.optInt("versionCode") == versionCode) {
            "کد نسخه در manifest خروجی با تنظیمات برنامه مطابقت ندارد."
        }

        val appGradle = entries.getValue("app/build.gradle").toString(Charsets.UTF_8)
        require(appGradle.contains("applicationId '$packageId'")) {
            "شناسه بسته در فایل Gradle خروجی ثبت نشده است."
        }
        require(appGradle.contains("versionName '$versionName'") &&
            appGradle.contains("versionCode $versionCode")
        ) { "اطلاعات نسخه در فایل Gradle خروجی ثبت نشده است." }

        require(entries.getValue("gradle/wrapper/gradle-wrapper.jar").isNotEmpty()) {
            "فایل اجرایی Gradle Wrapper خالی است."
        }
        require(entries.getValue("app/src/main/assets/index.html").isNotEmpty()) {
            "فایل HTML برنامه در بسته خروجی خالی است."
        }

        val rootHtml = entries.getValue("index.html")
        val appHtml = entries.getValue("app/src/main/assets/index.html")
        require(rootHtml.contentEquals(appHtml)) {
            "فایل HTML اصلی و نسخه داخل assets با هم مطابقت ندارند."
        }

        val mainActivity = entries.getValue(
            "app/src/main/java/${packageId.replace('.', '/')}/MainActivity.java"
        ).toString(Charsets.UTF_8)
        require(mainActivity.startsWith("package $packageId;")) {
            "package در MainActivity با شناسه بسته مطابقت ندارد."
        }
        require(mainActivity.contains("https://appassets.androidplatform.net/index.html") &&
            mainActivity.contains("WebViewAssetLoader") &&
            mainActivity.contains("setAllowFileAccess(false)")
        ) {
            "پوسته WebView باید از WebViewAssetLoader و مبدأ محلی امن استفاده کند."
        }

        val androidManifest = entries.getValue("app/src/main/AndroidManifest.xml")
            .toString(Charsets.UTF_8)
        require(androidManifest.contains("android:label=\"$appLabel\"")) {
            "نام برنامه در AndroidManifest ثبت نشده است."
        }
        require(androidManifest.contains("android:name=\".MainActivity\"") &&
            androidManifest.contains("android.intent.action.MAIN") &&
            androidManifest.contains("android.intent.category.LAUNCHER")
        ) { "تنظیمات Activity اصلی در AndroidManifest ناقص است." }

        val hasCustomIcon = entries.containsKey("app/src/main/res/drawable-nodpi/ic_launcher.png")
        val hasDefaultIcon = entries.containsKey("app/src/main/res/drawable/ic_launcher.xml")
        require(hasCustomIcon.xor(hasDefaultIcon)) {
            "بسته خروجی باید دقیقاً یک آیکون پیش‌فرض یا سفارشی داشته باشد."
        }
        require(androidManifest.contains("android:icon=\"@drawable/ic_launcher\"")) {
            "مسیر آیکون در AndroidManifest معتبر نیست."
        }

        require(appGradle.contains("compileSdk 35") &&
            appGradle.contains("minSdk 29") &&
            appGradle.contains("targetSdk 35")
        ) { "تنظیمات SDK در فایل Gradle خروجی معتبر نیست." }
    }

    /** Reject malformed, oversized, or implausibly small custom launcher icons before ZIP export. */
    private fun validateLauncherIconPng(bytes: ByteArray) {
        require(bytes.isNotEmpty() && bytes.size <= 4 * 1024 * 1024) {
            "آیکون PNG باید حداکثر ۴ مگابایت باشد."
        }
        try {
            val pngSignature = byteArrayOf(
                0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
            )
            require(bytes.size >= pngSignature.size &&
                bytes.copyOfRange(0, pngSignature.size).contentEquals(pngSignature)
            ) { "فایل آیکون باید امضای استاندارد PNG داشته باشد." }

            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            require(options.outWidth in 48..1024 && options.outHeight in 48..1024) {
                "ابعاد PNG آیکون باید بین ۴۸ تا ۱۰۲۴ پیکسل باشد."
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            require(decoded != null) { "داده‌های تصویر PNG ناقص یا خراب هستند." }
            decoded.recycle()
        } catch (error: IllegalArgumentException) {
            throw error
        } catch (error: Exception) {
            throw IllegalArgumentException("داده‌های تصویر PNG ناقص یا خراب هستند.", error)
        }
    }

    fun isValidVersionName(value: String): Boolean =
        value.matches(Regex("[A-Za-z0-9][A-Za-z0-9._+-]{0,31}"))

    fun isValidPackageId(value: String): Boolean {
        val parts = value.split('.')
        return parts.size >= 2 && parts.all { it.matches(Regex("[A-Za-z][A-Za-z0-9_]*")) }
    }

    private fun readAssetText(context: Context, path: String): String =
        context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }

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
