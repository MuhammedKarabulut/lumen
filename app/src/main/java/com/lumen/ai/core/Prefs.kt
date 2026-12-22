package com.lumen.ai.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.lumenDataStore by preferencesDataStore(name = "lumen_prefs")

data class LumenPrefs(
    val userName: String = "",
    val assistantName: String = "Lumen",
    val tone: String = "samimi",
    val accentId: String = "aurora",
    val onboarded: Boolean = false,
    val modelId: String = "",
    val ctxOverride: Int = 0,
    val threadsOverride: Int = 0,
    /** KV önbelleğini Q8_0 tutar (F16'ya göre yarı RAM, daha çok sayfa önbelleği alanı). */
    val kvQuant: Boolean = true,
    /** Flash Attention: uzun bağlamda daha hızlı ve daha az bellek kullanan dikkat hesabı. */
    val flashAttn: Boolean = true,
    /** Aynı Wi-Fi ağı ve localhost üzerinden Lumen Web sohbet sayfasını yayınlar. */
    val webServerEnabled: Boolean = true
) {
    val greetingName: String get() = userName.ifBlank { "dostum" }
    val safeAssistantName: String get() = assistantName.ifBlank { "Lumen" }
}

class Prefs(private val context: Context) {

    private object K {
        val userName = stringPreferencesKey("user_name")
        val assistantName = stringPreferencesKey("assistant_name")
        val tone = stringPreferencesKey("tone")
        val accentId = stringPreferencesKey("accent_id")
        val onboarded = booleanPreferencesKey("onboarded")
        val modelId = stringPreferencesKey("model_id")
        val ctx = intPreferencesKey("ctx_override")
        val threads = intPreferencesKey("threads_override")
        val kvQuant = booleanPreferencesKey("kv_quant")
        val flashAttn = booleanPreferencesKey("flash_attn")
        val webServerEnabled = booleanPreferencesKey("web_server_enabled")
    }

    val flow: Flow<LumenPrefs> = context.lumenDataStore.data.map { p ->
        LumenPrefs(
            userName = p[K.userName] ?: "",
            assistantName = p[K.assistantName] ?: "Lumen",
            tone = p[K.tone] ?: "samimi",
            accentId = p[K.accentId] ?: "aurora",
            onboarded = p[K.onboarded] ?: false,
            modelId = p[K.modelId] ?: "",
            ctxOverride = p[K.ctx] ?: 0,
            threadsOverride = p[K.threads] ?: 0,
            kvQuant = p[K.kvQuant] ?: true,
            flashAttn = p[K.flashAttn] ?: true,
            webServerEnabled = p[K.webServerEnabled] ?: true
        )
    }

    suspend fun setUserName(value: String) = context.lumenDataStore.edit {
        it[K.userName] = value.trim().take(40)
    }

    suspend fun setAssistantName(value: String) = context.lumenDataStore.edit {
        it[K.assistantName] = value.trim().take(24).ifBlank { "Lumen" }
    }

    suspend fun setTone(value: String) = context.lumenDataStore.edit { it[K.tone] = value }

    suspend fun setAccent(value: String) = context.lumenDataStore.edit { it[K.accentId] = value }

    suspend fun setOnboarded(value: Boolean) = context.lumenDataStore.edit { it[K.onboarded] = value }

    suspend fun setModelId(value: String) = context.lumenDataStore.edit { it[K.modelId] = value }

    suspend fun setCtx(value: Int) = context.lumenDataStore.edit { it[K.ctx] = value }

    suspend fun setThreads(value: Int) = context.lumenDataStore.edit { it[K.threads] = value }

    suspend fun setKvQuant(value: Boolean) = context.lumenDataStore.edit { it[K.kvQuant] = value }

    suspend fun setFlashAttn(value: Boolean) = context.lumenDataStore.edit { it[K.flashAttn] = value }

    suspend fun setWebServerEnabled(value: Boolean) = context.lumenDataStore.edit { it[K.webServerEnabled] = value }
}
