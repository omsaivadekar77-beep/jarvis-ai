package com.jarvis.ai

import android.app.Application
import com.jarvis.ai.ui.theme.JarvisColors
import com.jarvis.ai.ui.theme.ThemePrefs

/** Applies the saved colour theme before any screen is drawn. */
class JarvisApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        JarvisColors.applyAccent(ThemePrefs.accentIndex(this))
    }
}
