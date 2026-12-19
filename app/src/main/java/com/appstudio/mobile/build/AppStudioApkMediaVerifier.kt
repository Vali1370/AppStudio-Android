package com.appstudio.mobile.build

import java.io.File
import java.util.zip.ZipFile

/**
 * Verifies project-relative asset paths against their APK ZIP entries.
 *
 * Project paths include the APK's top-level "assets/" prefix. AAPT2's -A
 * option adds that prefix to paths relative to its input directory, so
 * compare the resulting ZIP entry directly with the project path.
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
                .filter { zip.getEntry(it) == null }
            check(missing.isEmpty()) {
                "فایل‌های زیر داخل APK نهایی بسته‌بندی نشده‌اند: ${missing.joinToString()}"
            }
        }
    }
}
