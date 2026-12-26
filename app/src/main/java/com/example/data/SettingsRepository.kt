package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AudioOutputDevice
import com.example.model.ClassicDeck
import com.example.model.MicMode
import com.example.model.SettingsState
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "who_settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val SOUND_EFFECTS = booleanPreferencesKey("sound_effects")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val DEFAULT_GRID_COLUMNS = intPreferencesKey("default_grid_columns")
        val START_MATCHES_MUTED = booleanPreferencesKey("start_matches_muted")
        val MIC_MODE = stringPreferencesKey("mic_mode")
        val AUDIO_OUTPUT = stringPreferencesKey("audio_output")
        val SELECTED_DECK_ID = stringPreferencesKey("selected_deck_id")
        val GUEST_SESSION_ID = stringPreferencesKey("guest_session_id")
    }

    val settingsFlow: Flow<SettingsState> = context.settingsDataStore.data.map { prefs ->
        SettingsState(
            soundEffects = prefs[Keys.SOUND_EFFECTS] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            defaultGridColumns = prefs[Keys.DEFAULT_GRID_COLUMNS] ?: 3,
            startMatchesMuted = prefs[Keys.START_MATCHES_MUTED] ?: false,
            micMode = MicMode.fromName(prefs[Keys.MIC_MODE]),
            audioOutput = AudioOutputDevice.fromName(prefs[Keys.AUDIO_OUTPUT]),
            selectedDeckId = prefs[Keys.SELECTED_DECK_ID] ?: ClassicDeck.ID,
        )
    }

    suspend fun getOrCreateGuestId(): String {
        val existing = context.settingsDataStore.data.first()[Keys.GUEST_SESSION_ID]
        if (!existing.isNullOrBlank() && existing.startsWith("guest_")) {
            return existing
        }
        val created = generateGuestId()
        context.settingsDataStore.edit { it[Keys.GUEST_SESSION_ID] = created }
        return created
    }

    suspend fun setSoundEffects(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SOUND_EFFECTS] = enabled }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setDefaultGridColumns(cols: Int) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_GRID_COLUMNS] = if (cols == 4) 4 else 3 }
    }

    suspend fun setStartMatchesMuted(muted: Boolean) {
        context.settingsDataStore.edit { it[Keys.START_MATCHES_MUTED] = muted }
    }

    suspend fun setMicMode(mode: MicMode) {
        context.settingsDataStore.edit { it[Keys.MIC_MODE] = mode.name }
    }

    suspend fun setAudioOutput(output: AudioOutputDevice) {
        context.settingsDataStore.edit { it[Keys.AUDIO_OUTPUT] = output.name }
    }

    suspend fun setSelectedDeckId(deckId: String) {
        context.settingsDataStore.edit { it[Keys.SELECTED_DECK_ID] = deckId }
    }

    suspend fun resetAll() {
        val currentGuest = context.settingsDataStore.data.first()[Keys.GUEST_SESSION_ID]
        context.settingsDataStore.edit { prefs ->
            prefs.clear()
            if (!currentGuest.isNullOrBlank()) {
                prefs[Keys.GUEST_SESSION_ID] = currentGuest
            }
        }
    }

    companion object {
        fun generateGuestId(): String =
            "guest_${UUID.randomUUID().toString().replace("-", "").take(16)}"
    }
}
