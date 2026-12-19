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
                    <activity android:name=".PdfViewerActivity" android:exported="false" />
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
            import android.content.Intent;
            import android.net.Uri;
            import android.webkit.WebResourceRequest;
            import android.webkit.WebView;
            import android.webkit.WebViewClient;

            public final class MainActivity extends Activity {
                @Override
                protected void onCreate(Bundle savedInstanceState) {
                    super.onCreate(savedInstanceState);
                    WebView webView = new WebView(this);
                    webView.getSettings().setJavaScriptEnabled(true);
                    webView.getSettings().setDomStorageEnabled(true);
                    webView.getSettings().setAllowFileAccess(true);
                    webView.getSettings().setAllowFileAccessFromFileURLs(true);
                    webView.getSettings().setAllowUniversalAccessFromFileURLs(false);
                    webView.getSettings().setMediaPlaybackRequiresUserGesture(false);
                    webView.setWebViewClient(new WebViewClient() {
                        private boolean openPdf(String url) {
                            if (url == null || !url.startsWith("appstudio-pdf://open/")) return false;
                            String path = Uri.decode(url.substring("appstudio-pdf://open/".length()));
                            if (!path.startsWith("assets/") || path.contains("..") || path.contains("\\\\")) return true;
                            Intent intent = new Intent(MainActivity.this, PdfViewerActivity.class);
                            intent.putExtra("asset_path", path);
                            startActivity(intent);
                            return true;
                        }
                        @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                            return openPdf(url) || super.shouldOverrideUrlLoading(view, url);
                        }
                        @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                            return openPdf(request.getUrl().toString()) || super.shouldOverrideUrlLoading(view, request);
                        }
                    });
                    setContentView(webView);
                    webView.loadUrl("file:///android_asset/index.html");
                }
            }
        """.trimIndent()

        val pdfViewerSource = """
            package $packageName;

            import android.app.Activity;
            import android.graphics.Bitmap;
            import android.graphics.Canvas;
            import android.graphics.Color;
            import android.graphics.Paint;
            import android.graphics.pdf.PdfRenderer;
            import android.os.Bundle;
            import android.os.ParcelFileDescriptor;
            import android.view.View;
            import android.widget.LinearLayout;
            import android.widget.ScrollView;
            import android.widget.TextView;
            import java.io.File;
            import java.io.FileOutputStream;
            import java.io.InputStream;

            public final class PdfViewerActivity extends Activity {
                private ParcelFileDescriptor descriptor;
                private PdfRenderer renderer;

                @Override protected void onCreate(Bundle state) {
                    super.onCreate(state);
                    String path = getIntent().getStringExtra("asset_path");
                    if (path == null || !path.startsWith("assets/") || path.contains("..") || path.contains("\\\\")) {
                        finish();
                        return;
                    }
                    try {
                        File cached = new File(getCacheDir(), "appstudio-document.pdf");
                        try (InputStream input = getAssets().open(path);
                             FileOutputStream output = new FileOutputStream(cached)) {
                            byte[] buffer = new byte[8192];
                            int count;
                            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                        }
                        descriptor = ParcelFileDescriptor.open(cached, ParcelFileDescriptor.MODE_READ_ONLY);
                        renderer = new PdfRenderer(descriptor);
                        LinearLayout root = new LinearLayout(this);
                        root.setOrientation(LinearLayout.VERTICAL);
                        root.setBackgroundColor(Color.rgb(242, 245, 250));
                        TextView heading = new TextView(this);
                        heading.setText("نمایش سند PDF  •  " + renderer.getPageCount() + " صفحه");
                        heading.setTextColor(Color.rgb(25, 45, 75));
                        heading.setTextSize(16);
                        heading.setPadding(16, 16, 16, 16);
                        root.addView(heading);
                        ScrollView scroll = new ScrollView(this);
                        LinearLayout pages = new LinearLayout(this);
                        pages.setOrientation(LinearLayout.VERTICAL);
                        int gap = (int)(12 * getResources().getDisplayMetrics().density);
                        for (int i = 0; i < renderer.getPageCount(); i++) {
                            PdfPageView page = new PdfPageView(i);
                            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                            params.setMargins(gap, gap / 2, gap, gap / 2);
                            pages.addView(page, params);
                        }
                        scroll.addView(pages);
                        root.addView(scroll, new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
                        setContentView(root);
                    } catch (Exception error) {
                        TextView message = new TextView(this);
                        message.setText("باز کردن فایل PDF ناموفق بود: " + error.getMessage());
                        message.setPadding(24, 24, 24, 24);
                        setContentView(message);
                    }
                }

                private final class PdfPageView extends View {
                    private final int pageIndex;
                    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                    PdfPageView(int index) { super(PdfViewerActivity.this); pageIndex = index; setBackgroundColor(Color.WHITE); }
                    @Override protected void onMeasure(int widthSpec, int heightSpec) {
                        int width = MeasureSpec.getSize(widthSpec);
                        int height = width;
                        if (renderer != null && pageIndex < renderer.getPageCount()) {
                            PdfRenderer.Page page = renderer.openPage(pageIndex);
                            height = Math.max(1, (int)((float)(width - getPaddingLeft() - getPaddingRight()) *
                                page.getHeight() / page.getWidth())) + getPaddingTop() + getPaddingBottom();
                            page.close();
                        }
                        setMeasuredDimension(width, resolveSize(height, heightSpec));
                    }
                    @Override protected void onDraw(Canvas canvas) {
                        super.onDraw(canvas);
                        if (renderer == null || pageIndex >= renderer.getPageCount()) return;
                        PdfRenderer.Page page = renderer.openPage(pageIndex);
                        int available = Math.max(1, getWidth() - getPaddingLeft() - getPaddingRight());
                        float scale = Math.min(1.5f, (float)available / page.getWidth());
                        int bitmapWidth = Math.max(1, (int)(page.getWidth() * scale));
                        int bitmapHeight = Math.max(1, (int)(page.getHeight() * scale));
                        Bitmap bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888);
                        bitmap.eraseColor(Color.WHITE);
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                        canvas.drawBitmap(bitmap, getPaddingLeft(), getPaddingTop(), paint);
                        bitmap.recycle();
                        page.close();
                    }
                }

                @Override protected void onDestroy() {
                    if (renderer != null) renderer.close();
                    if (descriptor != null) try { descriptor.close(); } catch (Exception ignored) {}
                    super.onDestroy();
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
                sourceFiles = mapOf(
                    "MainActivity.java" to javaSource,
                    "PdfViewerActivity.java" to pdfViewerSource,
                ),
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