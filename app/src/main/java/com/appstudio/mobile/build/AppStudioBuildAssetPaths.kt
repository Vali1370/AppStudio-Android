package com.appstudio.mobile.build

internal object AppStudioBuildAssetPaths {
    private val projectAssetPath = Regex(
        """assets/[A-Za-z0-9-]+\\.(jpg|png|webp|gif|mp3|m4a|wav|ogg|mp4|webm|pdf|ttf|otf|woff|woff2|txt|css|js)"""
    )

    /** Validates a project path and returns its filename relative to the APK assets root. */
    fun toAssetsDirectoryPath(projectPath: String): String {
        require(projectAssetPath.matches(projectPath)) {
            "مسیر رسانه پروژه معتبر نیست: $projectPath"
        }
        return projectPath.removePrefix("assets/")
    }
}
