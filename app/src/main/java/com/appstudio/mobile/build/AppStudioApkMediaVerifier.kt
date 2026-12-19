package com.appstudio.mobile.build

import java.io.File
import java.util.zip.ZipFile

/**
 * Verifies that every project asset copied into the build workspace survives
 * AAPT2 linking and APK packaging. The check is intentionally performed on
 * the signed APK, not only on the intermediate assets directory.
 */
internal object AppStudioApkMediaVerifier {
    fun verify(apkFile: File, mediaPaths: List<String>) {
        check(apkFile.isFile && apkFile.length() > 0) {
            "فایل APK خروجی برای بررسی منابع موجود نیست."
        }
        ZipFile(apkFile).use { zip ->
            val missing = mediaPaths.distinct().filter { projectPath ->
                !projectPath.startsWith("assets/") ||
                    projectPath.removePrefix("assets/").isBlank() ||
                    zip.getEntry("assets/" + projectPath) == null
            }
            check(missing.isEmpty()) {
                "فایل‌های زیر داخل APK نهایی بسته‌بندی نشده‌اند: ${missing.joinToString()}"
            }
        }
    }
}
