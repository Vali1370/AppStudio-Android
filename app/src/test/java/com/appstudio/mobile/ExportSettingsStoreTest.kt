package com.appstudio.mobile

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ExportSettingsStoreTest {
    @Test
    fun savedExportSettingsAreRestoredByANewStoreInstance() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("appstudio_data", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()

        val store = ExportSettingsStore(context)
        store.saveAppLabel("My Offline App")
        store.savePackageId("org.example.offlineapp")
        store.saveVersionName("2.4.1")
        store.saveVersionCode("24")

        val restored = ExportSettingsStore(context).load()

        assertEquals("My Offline App", restored.appLabel)
        assertEquals("org.example.offlineapp", restored.packageId)
        assertEquals("2.4.1", restored.versionName)
        assertEquals("24", restored.versionCode)
    }

    @Test
    fun missingValuesUseSafeDefaults() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("appstudio_data", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()

        val restored = ExportSettingsStore(context).load()

        assertEquals(ExportSettings(), restored)
    }
}
