package com.jarvis.ai

import android.app.ActivityManager
import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jarvis.ai.data.SettingsRepository
import com.jarvis.ai.gemini.ChatTurn
import com.jarvis.ai.gemini.GeminiClient
import com.jarvis.ai.gemini.GeminiResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class InputMode { VOICE, TEXT }
enum class CoreState { IDLE, LISTENING, PROCESSING, SPEAKING }
enum class LogKind { USER, JARVIS, SYSTEM, PROCESSING, SUCCESS, ERROR }
enum class Screen { MAIN, SETTINGS }

data class LogEntry(val id: Long, val time: String, val text: String, val kind: LogKind)

data class SystemStatus(
    val batteryPercent: Int = -1,
    val charging: Boolean = false,
    val ramUsedMb: Long = 0,
    val ramTotalMb: Long = 0,
    val cpuInfo: String = "",
    val network: String = "Unknown",
    val micGranted: Boolean = false,
    val geminiStatus: String = "Not configured",
    val termuxStatus: String = "Not connected",
    val voiceStatus: String = "Pending (Stage 3)"
)

data class JarvisUiState(
    val screen: Screen = Screen.MAIN,
    val inputMode: InputMode = InputMode.VOICE,
    val coreState: CoreState = CoreState.IDLE,
    val logs: List<LogEntry> = emptyList(),
    val status: SystemStatus = SystemStatus(),
    val textDraft: String = "",
    val keySaved: Boolean = false,
    val keyHint: String = "",
    val keyDraft: String = "",
    val modelDraft: String = SettingsRepository.DEFAULT_MODEL,
    val busy: Boolean = false
)

class JarvisViewModel(app: Application) : AndroidViewModel(app) {

    private val settings = SettingsRepository(app)
    private val _state = MutableStateFlow(JarvisUiState())
    val state: StateFlow<JarvisUiState> = _state.asStateFlow()

    /** Session memory: the last turns of conversation sent to Gemini. Cleared on request. */
    private val history = mutableListOf<ChatTurn>()
    private var nextId = 0L
    private var micGranted = false

    init {
        addLog("JARVIS online. How may I assist you?", LogKind.JARVIS)

        viewModelScope.launch {
            settings.geminiKey.collect { key ->
                _state.update { it.copy(keySaved = key.isNotBlank(), keyHint = maskKey(key)) }
            }
        }
        viewModelScope.launch {
            val model = settings.geminiModel.first()
            _state.update { it.copy(modelDraft = model) }
        }
        viewModelScope.launch {
            while (true) {
                _state.update { current ->
                    current.copy(status = readSystemStatus(if (current.keySaved) "Key saved" else "Not configured"))
                }
                delay(3000)
            }
        }
    }

    fun setScreen(screen: Screen) = _state.update { it.copy(screen = screen) }

    fun setMicPermission(granted: Boolean) {
        micGranted = granted
        if (!granted) addLog("Microphone permission denied. Voice input is unavailable.", LogKind.ERROR)
    }

    fun setInputMode(mode: InputMode) = _state.update { it.copy(inputMode = mode) }

    fun onTextDraftChanged(text: String) = _state.update { it.copy(textDraft = text) }

    fun onKeyDraftChanged(text: String) = _state.update { it.copy(keyDraft = text) }

    fun onModelDraftChanged(text: String) = _state.update { it.copy(modelDraft = text) }

    fun onMicPressed() {
        if (!micGranted) {
            addLog("Cannot listen: grant microphone permission first.", LogKind.ERROR)
            return
        }
        // Speech recognition arrives in Stage 3.
        _state.update { it.copy(coreState = CoreState.LISTENING) }
        addLog("Voice input arrives in Stage 3. Please use TEXT mode for now.", LogKind.SYSTEM)
        viewModelScope.launch {
            delay(2000)
            _state.update { if (it.busy) it else it.copy(coreState = CoreState.IDLE) }
        }
    }

    fun sendTextCommand() {
        val s = _state.value
        val text = s.textDraft.trim()
        if (text.isEmpty() || s.busy) return
        _state.update { it.copy(textDraft = "") }
        addLog(text, LogKind.USER)

        viewModelScope.launch {
            val key = settings.geminiKey.first()
            val model = settings.geminiModel.first()
            if (key.isBlank()) {
                addLog("No Gemini API key set. Open Settings to add one.", LogKind.ERROR)
                return@launch
            }

            history.add(ChatTurn("user", text))
            trimHistory()
            setBusy(true, CoreState.PROCESSING)

            when (val result = GeminiClient.generate(key, model, history.toList())) {
                is GeminiResult.Success -> {
                    history.add(ChatTurn("model", result.text))
                    trimHistory()
                    addLog(result.text, LogKind.JARVIS)
                }
                is GeminiResult.Failure -> {
                    // Remove the unanswered question so a retry starts clean.
                    if (history.isNotEmpty()) history.removeAt(history.lastIndex)
                    addLog(result.message, LogKind.ERROR)
                }
            }
            setBusy(false, CoreState.IDLE)
        }
    }

    fun saveSettings() {
        viewModelScope.launch {
            val draft = _state.value.keyDraft
            if (draft.isNotBlank()) settings.saveKey(draft)
            settings.saveModel(_state.value.modelDraft)
            _state.update { it.copy(keyDraft = "") }
            addLog("Gemini settings saved.", LogKind.SUCCESS)
        }
    }

    fun removeKey() {
        viewModelScope.launch {
            settings.saveKey("")
            addLog("Gemini API key removed.", LogKind.SYSTEM)
        }
    }

    fun testConnection() {
        viewModelScope.launch {
            val key = settings.geminiKey.first()
            val model = settings.geminiModel.first()
            if (key.isBlank()) {
                addLog("Save an API key before testing.", LogKind.ERROR)
                return@launch
            }
            setBusy(true, CoreState.PROCESSING)
            addLog("Testing Gemini connection...", LogKind.PROCESSING)
            val result = GeminiClient.generate(
                key, model,
                listOf(ChatTurn("user", "Reply with exactly: JARVIS link confirmed."))
            )
            when (result) {
                is GeminiResult.Success -> addLog("Gemini connected: ${result.text}", LogKind.SUCCESS)
                is GeminiResult.Failure -> addLog(result.message, LogKind.ERROR)
            }
            setBusy(false, CoreState.IDLE)
        }
    }

    fun clearMemory() {
        history.clear()
        addLog("Conversation memory cleared.", LogKind.SYSTEM)
    }

    fun clearLog() {
        _state.update { it.copy(logs = emptyList()) }
        addLog("Command log cleared.", LogKind.SYSTEM)
    }

    private fun setBusy(busy: Boolean, core: CoreState) {
        _state.update { it.copy(busy = busy, coreState = core) }
    }

    private fun trimHistory() {
        while (history.size > MAX_HISTORY) {
            history.removeAt(0)
            if (history.isNotEmpty() && history.first().role == "model") history.removeAt(0)
        }
    }

    private fun addLog(text: String, kind: LogKind) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        _state.update {
            it.copy(logs = (it.logs + LogEntry(nextId++, time, text, kind)).takeLast(200))
        }
    }

    private fun maskKey(key: String): String = when {
        key.isBlank() -> ""
        key.length <= 4 -> "••••"
        else -> "••••" + key.takeLast(4)
    }

    private fun readSystemStatus(geminiLabel: String): SystemStatus {
        val ctx = getApplication<Application>()

        val battery = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct = if (level >= 0 && scale > 0) level * 100 / scale else -1
        val batteryStatus = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = batteryStatus == BatteryManager.BATTERY_STATUS_CHARGING ||
                batteryStatus == BatteryManager.BATTERY_STATUS_FULL

        val am = ctx.getSystemService(ActivityManager::class.java)
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalMb = memInfo.totalMem / 1048576L
        val usedMb = (memInfo.totalMem - memInfo.availMem) / 1048576L

        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps: NetworkCapabilities? = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val network = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            else -> "Connected"
        }

        val cores = Runtime.getRuntime().availableProcessors()

        return SystemStatus(
            batteryPercent = batteryPct,
            charging = charging,
            ramUsedMb = usedMb,
            ramTotalMb = totalMb,
            cpuInfo = "$cores cores · ${Build.HARDWARE.ifBlank { "ARM" }}",
            network = network,
            micGranted = micGranted,
            geminiStatus = geminiLabel,
            termuxStatus = "Not connected",
            voiceStatus = "Pending (Stage 3)"
        )
    }

    companion object {
        private const val MAX_HISTORY = 20
    }
}
