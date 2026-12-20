package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

private val Context.zappDataStore by preferencesDataStore(name = "zapp_prefs")

class LocalPrefsRepository(private val context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    }

    val themeMode: Flow<String> = appContext.zappDataStore.data.map { prefs ->
        prefs[Keys.THEME_MODE] ?: "system"
    }

    val onboardingDone: Flow<Boolean> = appContext.zappDataStore.data.map { prefs ->
        prefs[Keys.ONBOARDING_DONE] ?: false
    }

    suspend fun setThemeMode(mode: String) {
        appContext.zappDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode
        }
    }

    suspend fun setOnboardingDone(done: Boolean) {
        appContext.zappDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_DONE] = done
        }
    }

    fun calculateCacheSizeBytes(): Long {
        return folderSize(appContext.cacheDir)
    }

    fun clearLocalCache(): Long {
        appContext.cacheDir.listFiles()?.forEach { child ->
            child.deleteRecursively()
        }
        return calculateCacheSizeBytes()
    }

    private fun folderSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { folderSize(it) } ?: 0L
    }
}
