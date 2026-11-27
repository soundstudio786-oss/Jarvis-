package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.WorkspaceDepartment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore by preferencesDataStore(name = "jarvis_local_prefs")

data class LocalVoicePrefs(
    val voicePitch: Float = 1.05f,
    val voiceRate: Float = 1.0f,
    val preferredVoiceName: String = "",
    val foregroundWakeWordEnabled: Boolean = false,
    val activeDepartmentName: String = WorkspaceDepartment.PERSONAL.name,
    val scopeByDepartment: Boolean = true
)

class LocalPrefsRepository(private val context: Context) {
    private object Keys {
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val VOICE_RATE = floatPreferencesKey("voice_rate")
        val PREFERRED_VOICE_NAME = stringPreferencesKey("preferred_voice_name")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val ACTIVE_DEPARTMENT = stringPreferencesKey("active_department")
        val SCOPE_BY_DEPARTMENT = booleanPreferencesKey("scope_by_department")
    }

    val voicePrefs: Flow<LocalVoicePrefs> = context.jarvisDataStore.data.map { prefs ->
        LocalVoicePrefs(
            voicePitch = prefs[Keys.VOICE_PITCH] ?: 1.05f,
            voiceRate = prefs[Keys.VOICE_RATE] ?: 1.0f,
            preferredVoiceName = prefs[Keys.PREFERRED_VOICE_NAME] ?: "",
            foregroundWakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            activeDepartmentName = prefs[Keys.ACTIVE_DEPARTMENT] ?: WorkspaceDepartment.PERSONAL.name,
            scopeByDepartment = prefs[Keys.SCOPE_BY_DEPARTMENT] ?: true
        )
    }

    suspend fun updateVoicePitch(pitch: Float) {
        context.jarvisDataStore.edit { it[Keys.VOICE_PITCH] = pitch.coerceIn(0.6f, 1.5f) }
    }

    suspend fun updateVoiceRate(rate: Float) {
        context.jarvisDataStore.edit { it[Keys.VOICE_RATE] = rate.coerceIn(0.6f, 1.6f) }
    }

    suspend fun updatePreferredVoice(name: String) {
        context.jarvisDataStore.edit { it[Keys.PREFERRED_VOICE_NAME] = name }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setActiveDepartment(department: WorkspaceDepartment) {
        context.jarvisDataStore.edit { it[Keys.ACTIVE_DEPARTMENT] = department.name }
    }

    suspend fun setScopeByDepartment(scoped: Boolean) {
        context.jarvisDataStore.edit { it[Keys.SCOPE_BY_DEPARTMENT] = scoped }
    }
}
