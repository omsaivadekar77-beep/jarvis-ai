package com.jarvis.ai.ui.theme

import android.content.Context

/** Colour choice is read synchronously at startup, so it is kept in SharedPreferences. */
object ThemePrefs {
    private const val PREFS = "jarvis_theme"
    private const val KEY_ACCENT = "accent_index"

    fun accentIndex(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_ACCENT, 0)

    fun saveAccent(context: Context, index: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_ACCENT, index).apply()
    }
}
