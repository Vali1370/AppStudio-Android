package com.appstudio.mobile.build

import java.io.File
import java.util.zip.ZipFile

/**
 * Verifies project-relative asset paths against their APK ZIP entries.
 *
 * The HTML document is stored at the APK assets root and refers to media as
 * "assets/name.ext". Therefore the corresponding APK ZIP entry is
 * "assets/assets/name.ext".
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
                .filter { path -> zip.getEntry("assets/$path") == null }
            check(missing.isEmpty()) {
                "فایل‌های زیر داخل APK نهایی بسته‌بندی نشده‌اند: ${missing.joinToString()}"
            }
        }
    }
}
