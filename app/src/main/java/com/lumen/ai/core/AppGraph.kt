package com.lumen.ai.core

import android.content.Context
import com.lumen.ai.engine.LlmEngine
import com.lumen.ai.server.LocalWebServer

/**
 * Uygulama genelinde tek örnekli bağımlılıklar.
 * ViewModel, indirme servisi, web sunucusu ve UI aynı durumu paylaşır.
 */
object AppGraph {

    lateinit var prefs: Prefs
        private set
    lateinit var models: ModelRepository
        private set
    lateinit var chatStore: ChatStore
        private set
    lateinit var engine: LlmEngine
    lateinit var webServer: LocalWebServer
        private set

    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        val app = context.applicationContext
        prefs = Prefs(app)
        models = ModelRepository(app)
        chatStore = ChatStore(app)
        webServer = LocalWebServer(app)
        initialized = true
    }
}
