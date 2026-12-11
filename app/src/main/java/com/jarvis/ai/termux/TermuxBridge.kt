package com.jarvis.ai.termux

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.core.content.ContextCompat

data class TermuxCheck(
    val termuxInstalled: Boolean,
    val apiInstalled: Boolean,
    val runPermission: Boolean
) {
    val ready: Boolean get() = termuxInstalled && runPermission
}

data class TermuxResult(
    val stdout: String,
    val stderr: String,
    val exitCode: Int,
    val error: String?
)

/**
 * Talks to Termux with its documented RUN_COMMAND intent.
 * Requires: Termux installed, "allow-external-apps = true" in Termux, and the
 * "Run commands in Termux environment" permission granted to JARVIS.
 */
class TermuxBridge(private val context: Context) {

    fun check(): TermuxCheck = TermuxCheck(
        termuxInstalled = isInstalled(TERMUX_PACKAGE),
        apiInstalled = isInstalled(TERMUX_API_PACKAGE),
        runPermission = ContextCompat.checkSelfPermission(context, RUN_COMMAND_PERMISSION) ==
                PackageManager.PERMISSION_GRANTED
    )

    private fun isInstalled(packageName: String): Boolean = try {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /** Starts an approved script. The result is delivered later to [RESULT_ACTION] with [requestId]. */
    fun run(script: TermuxScript, requestId: Int): Result<Unit> {
        val resultIntent = Intent(RESULT_ACTION)
            .setPackage(context.packageName)
            .putExtra(EXTRA_REQUEST_ID, requestId)
        val pending = PendingIntent.getBroadcast(
            context,
            requestId,
            resultIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )

        val intent = Intent(RUN_COMMAND_ACTION).apply {
            setClassName(TERMUX_PACKAGE, RUN_COMMAND_SERVICE)
            putExtra(EXTRA_PATH, BASH_PATH)
            putExtra(EXTRA_ARGUMENTS, arrayOf(TermuxScripts.pathOf(script)))
            putExtra(EXTRA_WORKDIR, TermuxScripts.TERMUX_HOME)
            putExtra(EXTRA_BACKGROUND, true)
            putExtra(EXTRA_PENDING_INTENT, pending)
        }

        return try {
            context.startService(intent)
            Result.success(Unit)
        } catch (e: SecurityException) {
            Result.failure(e)
        } catch (e: IllegalStateException) {
            Result.failure(e)
        }
    }

    companion object {
        const val TERMUX_PACKAGE = "com.termux"
        const val TERMUX_API_PACKAGE = "com.termux.api"
        const val RUN_COMMAND_PERMISSION = "com.termux.permission.RUN_COMMAND"
        const val RESULT_ACTION = "com.jarvis.ai.TERMUX_RESULT"
        const val EXTRA_REQUEST_ID = "jarvis_request_id"

        private const val RUN_COMMAND_ACTION = "com.termux.RUN_COMMAND"
        private const val RUN_COMMAND_SERVICE = "com.termux.app.RunCommandService"
        private const val EXTRA_PATH = "com.termux.RUN_COMMAND_PATH"
        private const val EXTRA_ARGUMENTS = "com.termux.RUN_COMMAND_ARGUMENTS"
        private const val EXTRA_WORKDIR = "com.termux.RUN_COMMAND_WORKDIR"
        private const val EXTRA_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND"
        private const val EXTRA_PENDING_INTENT = "com.termux.RUN_COMMAND_PENDING_INTENT"
        private const val BASH_PATH = "/data/data/com.termux/files/usr/bin/bash"

        /** Reads the "result" bundle Termux attaches to our pending intent. */
        fun parseResult(intent: Intent): TermuxResult {
            val bundle: Bundle? = intent.getBundleExtra("result")
            return TermuxResult(
                stdout = bundle?.getString("stdout").orEmpty(),
                stderr = bundle?.getString("stderr").orEmpty(),
                exitCode = bundle?.getInt("exitCode", -1) ?: -1,
                error = bundle?.getString("errmsg")?.takeIf { it.isNotBlank() }
            )
        }
    }
}
