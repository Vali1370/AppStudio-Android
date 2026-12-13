package com.appstudio.mobile

import android.content.Context

/** Stores Android export form values locally on this device. */
data class ExportSettings(
    val appLabel: String = "",
    val packageId: String = "com.appstudio.generated",
    val versionName: String = "1.0.0",
    val versionCode: String = "1"
)

class ExportSettingsStore(context: Context) {
    private val preferences = context.getSharedPreferences("appstudio_data", Context.MODE_PRIVATE)

    fun load(): ExportSettings = ExportSettings(
        appLabel = preferences.getString(KEY_APP_LABEL, "") ?: "",
        packageId = preferences.getString(KEY_PACKAGE_ID, "com.appstudio.generated") ?: "com.appstudio.generated",
        versionName = preferences.getString(KEY_VERSION_NAME, "1.0.0") ?: "1.0.0",
        versionCode = preferences.getString(KEY_VERSION_CODE, "1") ?: "1"
    )

    fun saveAppLabel(value: String) {
        preferences.edit().putString(KEY_APP_LABEL, value).apply()
    }

    fun savePackageId(value: String) {
        preferences.edit().putString(KEY_PACKAGE_ID, value).apply()
    }

    fun saveVersionName(value: String) {
        preferences.edit().putString(KEY_VERSION_NAME, value).apply()
    }

    fun saveVersionCode(value: String) {
        preferences.edit().putString(KEY_VERSION_CODE, value).apply()
    }

    private companion object {
        const val KEY_APP_LABEL = "export_app_label"
        const val KEY_PACKAGE_ID = "export_package_id"
        const val KEY_VERSION_NAME = "export_version_name"
        const val KEY_VERSION_CODE = "export_version_code"
    }
}
