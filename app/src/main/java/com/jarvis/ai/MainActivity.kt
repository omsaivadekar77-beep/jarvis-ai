package com.jarvis.ai

import android.Manifest
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.InputType
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.jarvis.ai.data.SettingsRepository
import com.jarvis.ai.security.SecureKeyStore
import com.jarvis.ai.server.LocalWebServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Shows the JARVIS web interface full screen. The page itself is unchanged. */
class MainActivity : ComponentActivity() {

    private lateinit var webView: WebView
    private val repository by lazy { SettingsRepository(this) }

    private val micPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = WebViewClient()
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest) {
                    val micAllowed = ContextCompat.checkSelfPermission(
                        this@MainActivity, Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    val wanted = request.resources
                        .filter { it == PermissionRequest.RESOURCE_AUDIO_CAPTURE }
                        .toTypedArray()
                    if (micAllowed && wanted.isNotEmpty()) request.grant(wanted) else request.deny()
                }
            }
        }
        setContentView(webView)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else finish()
            }
        })

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }

        webView.loadUrl("http://${LocalWebServer.HOST}:${LocalWebServer.PORT}/")

        CoroutineScope(Dispatchers.Main).launch {
            if (!SecureKeyStore.hasKey(this@MainActivity)) askForApiKey()
        }
    }

    /** The only native prompt: the web page has no way to store the Gemini key, so it is asked once here. */
    private fun askForApiKey() {
        val input = EditText(this).apply {
            hint = "Paste your Gemini API key"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setPadding(48, 24, 48, 24)
        }
        AlertDialog.Builder(this)
            .setTitle("Add your Gemini API key")
            .setMessage("Saved encrypted on this phone, so you only enter it once. Get a free key at aistudio.google.com/apikey.")
            .setView(input)
            .setPositiveButton("SAVE") { _, _ ->
                val key = input.text.toString().trim()
                if (key.isNotEmpty()) {
                    CoroutineScope(Dispatchers.IO).launch {
                        repository.saveKey(key)
                        runOnUiThread { webView.reload() }
                    }
                }
            }
            .setNegativeButton("LATER", null)
            .setCancelable(true)
            .show()
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }
}
