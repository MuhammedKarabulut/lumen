package com.lumen.ai

import android.app.Application
import com.lumen.ai.core.AppGraph
import com.lumen.ai.core.ModelDownloadService
import com.lumen.ai.engine.LlmEngine
import com.lumen.ai.server.WebServerService

class LumenApp : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
        AppGraph.init(this)
        AppGraph.engine = LlmEngine()
        ModelDownloadService.createChannel(this)
        WebServerService.createChannel(this)
    }

    companion object {
        lateinit var instance: LumenApp
            private set
    }
}
