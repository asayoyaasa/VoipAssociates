package com.voipassociates.sip.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppSettings @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    val dtmfEnabled: Flow<Boolean> = dataStore.data.map { it[Keys.DTMF_ENABLED] ?: true }
    val vibrationEnabled: Flow<Boolean> = dataStore.data.map { it[Keys.VIBRATION_ENABLED] ?: true }
    val enabledCodecs: Flow<Set<String>> = dataStore.data.map {
        it[Keys.ENABLED_CODECS] ?: emptySet()
    }
    val codecOrder: Flow<List<String>> = dataStore.data.map { prefs ->
        prefs[Keys.CODEC_ORDER]
            ?.split(",")
            ?.filter { it.isNotBlank() }
            ?: emptyList()
    }

    suspend fun setDtmfEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.DTMF_ENABLED] = enabled }
    }

    suspend fun setVibrationEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.VIBRATION_ENABLED] = enabled }
    }

    suspend fun setEnabledCodecs(codecs: Set<String>) {
        dataStore.edit { it[Keys.ENABLED_CODECS] = codecs }
    }

    suspend fun setCodecOrder(order: List<String>) {
        dataStore.edit { it[Keys.CODEC_ORDER] = order.joinToString(",") }
    }

    private object Keys {
        val DTMF_ENABLED = booleanPreferencesKey("dtmf_enabled")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val ENABLED_CODECS = stringSetPreferencesKey("enabled_codecs")
        val CODEC_ORDER = stringPreferencesKey("codec_order")
    }
}
