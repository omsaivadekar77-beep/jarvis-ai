package com.jarvis.ai.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore by preferencesDataStore(name = "jarvis_settings")

/** Stores settings in app-private DataStore. Nothing is written into the APK. */
class SettingsRepository(context: Context) {

    private val store = context.applicationContext.jarvisDataStore

    val geminiKey: Flow<String> = store.data.map { it[KEY_GEMINI] ?: "" }
    val geminiModel: Flow<String> = store.data.map { it[KEY_MODEL] ?: DEFAULT_MODEL }

    suspend fun saveKey(key: String) {
        store.edit { it[KEY_GEMINI] = key.trim() }
    }

    suspend fun saveModel(model: String) {
        store.edit { it[KEY_MODEL] = model.trim().ifBlank { DEFAULT_MODEL } }
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-2.5-flash"
        private val KEY_GEMINI = stringPreferencesKey("gemini_api_key")
        private val KEY_MODEL = stringPreferencesKey("gemini_model")
    }
}
