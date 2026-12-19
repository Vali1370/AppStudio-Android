package com.appstudio.mobile.build

import java.io.File
import java.util.zip.ZipFile

/**
 * Verifies project-relative asset paths against their APK ZIP entries.
 *
 * Project paths include their own "assets/" subdirectory. AAPT2's -A option
 * adds the APK's top-level "assets/" directory, so ZIP entries are
 * "assets/assets/<filename>".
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
