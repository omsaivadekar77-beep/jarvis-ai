package com.jarvis.ai

import android.app.Application
import com.jarvis.ai.server.LocalWebServer
import com.jarvis.ai.ui.theme.JarvisColors
import com.jarvis.ai.ui.theme.ThemePrefs

class JarvisApplication : Application() {

    lateinit var webServer: LocalWebServer
        private set

    override fun onCreate() {
        super.onCreate()
        JarvisColors.applyAccent(ThemePrefs.accentIndex(this))
        webServer = LocalWebServer(this)
        runCatching { webServer.start() }
    }
}
