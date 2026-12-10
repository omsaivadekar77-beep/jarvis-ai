package com.jarvis.ai.apps

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppInfo(val label: String, val packageName: String)

/**
 * Lists apps that have a launcher icon and finds them by name.
 * Only launchable apps are listed; hidden or disabled apps are not offered.
 */
class AppCatalog(private val context: Context) {

    @Volatile
    private var cache: List<AppInfo>? = null

    suspend fun apps(): List<AppInfo> = withContext(Dispatchers.IO) {
        cache ?: loadApps().also { cache = it }
    }

    @Suppress("DEPRECATION")
    private fun loadApps(): List<AppInfo> {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(launcherIntent, 0)
            .map { AppInfo(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    /** Returns a launch intent, or null if the app is missing or disabled. */
    fun launchIntentFor(packageName: String): Intent? =
        context.packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun findBest(query: String, apps: List<AppInfo>): AppInfo? {
        val wanted = normalize(query).let { ALIASES[it] ?: it }
        if (wanted.isBlank()) return null
        return apps
            .map { app -> app to score(normalize(app.label), wanted) }
            .filter { it.second >= MIN_SCORE }
            .sortedWith(
                compareByDescending<Pair<AppInfo, Int>> { it.second }
                    .thenBy { it.first.label.length }
            )
            .firstOrNull()?.first
    }

    private fun score(label: String, query: String): Int = when {
        label == query -> 100
        label.startsWith(query) -> 80
        label.split(" ").contains(query) -> 70
        label.contains(query) -> 60
        query.contains(label) && label.length >= 3 -> 50
        else -> 0
    }

    private fun normalize(text: String): String = text.lowercase()
        .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
        .split(" ")
        .filter { it.isNotBlank() && it !in FILLER_WORDS }
        .joinToString(" ")

    companion object {
        private const val MIN_SCORE = 50
        private val FILLER_WORDS = setOf("my", "the", "app", "application", "please")
        private val ALIASES = mapOf(
            "calc" to "calculator",
            "setting" to "settings",
            "playstore" to "play store"
        )
    }
}
