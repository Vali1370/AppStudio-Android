package com.appstudio.mobile.build

import java.io.File
import java.util.zip.ZipFile

/**
 * Verifies project-relative asset paths against their APK ZIP entries.
 *
 * Project paths include an "assets/" subdirectory for HTML and PDF loading.
 * AAPT2 adds its own top-level "assets/" prefix to the archive entry.
 */
internal object AppStudioApkMediaVerifier {
    fun verify(apkFile: File, mediaPaths: List<String>) {
        check(apkFile.isFile && apkFile.length() > 0) {
            "فایل APK خروجی برای بررسی منابع موجود نیست."
        }
        val invalidPaths = mediaPaths.distinct().filter { path ->
            runCatching { AppStudioBuildAssetPaths.toAssetsDirectoryPath(path) }.isFailure
        }
        check(invalidPaths.isEmpty()) {
            "مسیر رسانه برای بررسی APK معتبر نیست: ${invalidPaths.joinToString()}"
        }
        ZipFile(apkFile).use { zip ->
            val missing = mediaPaths.distinct()
                .map { "assets/$it" }
                .filter { zip.getEntry(it) == null }
            check(missing.isEmpty()) {
                "فایل‌های زیر داخل APK نهایی بسته‌بندی نشده‌اند: ${missing.joinToString()}"
            }
        }
    }
}
