package com.jarvis.ai.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import com.jarvis.ai.security.SecureKeyStore

private val Context.jarvisDataStore by preferencesDataStore(name = "jarvis_settings")

/** App-private settings storage. Nothing here is written into the APK. */
class SettingsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val store = appContext.jarvisDataStore

    val geminiKey: Flow<String> = store.data.map { SecureKeyStore.load(appContext) ?: "" }
    val geminiModel: Flow<String> = store.data.map { it[KEY_MODEL] ?: DEFAULT_MODEL }
    val voiceName: Flow<String> = store.data.map { it[KEY_VOICE] ?: "" }
    val speechRate: Flow<Float> = store.data.map { it[KEY_RATE] ?: DEFAULT_RATE }
    val sttLanguage: Flow<String> = store.data.map { it[KEY_STT] ?: DEFAULT_STT }
    val continuous: Flow<Boolean> = store.data.map { it[KEY_CONTINUOUS] ?: false }
    val rememberConversation: Flow<Boolean> = store.data.map { it[KEY_REMEMBER] ?: true }
    val useNotes: Flow<Boolean> = store.data.map { it[KEY_USE_NOTES] ?: true }

    /** The key is encrypted in Android Keystore; an empty value removes it. */
    suspend fun saveKey(key: String) {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) {
            SecureKeyStore.clear(appContext)
        } else {
            SecureKeyStore.save(appContext, trimmed)
        }
        store.edit { it[KEY_GEMINI_TOUCH] = System.currentTimeMillis() }
    }

    suspend fun saveModel(model: String) {
        store.edit { it[KEY_MODEL] = model.trim().ifBlank { DEFAULT_MODEL } }
    }

    suspend fun saveVoice(name: String) {
        store.edit { it[KEY_VOICE] = name }
    }

    suspend fun saveRate(rate: Float) {
        store.edit { it[KEY_RATE] = rate }
    }

    suspend fun saveSttLanguage(tag: String) {
        store.edit { it[KEY_STT] = tag }
    }

    suspend fun saveContinuous(on: Boolean) {
        store.edit { it[KEY_CONTINUOUS] = on }
    }

    suspend fun saveRememberConversation(on: Boolean) {
        store.edit { it[KEY_REMEMBER] = on }
    }

    suspend fun saveUseNotes(on: Boolean) {
        store.edit { it[KEY_USE_NOTES] = on }
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-2.5-flash"
        const val DEFAULT_RATE = 1.0f
        const val DEFAULT_STT = "en-IN"
        private val KEY_GEMINI_TOUCH = longPreferencesKey("gemini_key_touch")
        private val KEY_MODEL = stringPreferencesKey("gemini_model")
        private val KEY_VOICE = stringPreferencesKey("tts_voice")
        private val KEY_RATE = floatPreferencesKey("tts_rate")
        private val KEY_STT = stringPreferencesKey("stt_language")
        private val KEY_CONTINUOUS = booleanPreferencesKey("continuous_mode")
        private val KEY_REMEMBER = booleanPreferencesKey("remember_conversation")
        private val KEY_USE_NOTES = booleanPreferencesKey("use_notes")
    }
}
