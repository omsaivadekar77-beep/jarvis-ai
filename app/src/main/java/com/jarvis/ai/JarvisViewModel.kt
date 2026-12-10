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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class InputMode { VOICE, TEXT }

enum class CoreState { IDLE, LISTENING, PROCESSING, SPEAKING }

enum class LogKind { USER, SYSTEM, PROCESSING, SUCCESS, ERROR }

data class LogEntry(
    val id: Long,
    val time: String,
    val text: String,
    val kind: LogKind
)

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
    val inputMode: InputMode = InputMode.VOICE,
    val coreState: CoreState = CoreState.IDLE,
    val logs: List<LogEntry> = emptyList(),
    val status: SystemStatus = SystemStatus(),
    val textDraft: String = ""
)

class JarvisViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(JarvisUiState())
    val state: StateFlow<JarvisUiState> = _state.asStateFlow()

    private var nextId = 0L
    private var micGranted = false

    init {
        addLog("JARVIS online. How may I assist you?", LogKind.SUCCESS)
        viewModelScope.launch {
            while (true) {
                _state.update { it.copy(status = readSystemStatus()) }
                delay(3000)
            }
        }
    }

    fun setMicPermission(granted: Boolean) {
        micGranted = granted
        _state.update { it.copy(status = it.status.copy(micGranted = granted)) }
        if (!granted) addLog("Microphone permission denied. Voice input is unavailable.", LogKind.ERROR)
    }

    fun setInputMode(mode: InputMode) {
        _state.update { it.copy(inputMode = mode) }
    }

    fun onTextDraftChanged(text: String) {
        _state.update { it.copy(textDraft = text) }
    }

    fun onMicPressed() {
        if (!micGranted) {
            addLog("Cannot listen: grant microphone permission first.", LogKind.ERROR)
            return
        }
        // Stage 1: the core reacts to the mic press. Real speech recognition arrives in Stage 3.
        _state.update { it.copy(coreState = CoreState.LISTENING) }
        addLog("Listening... (speech recognition is added in Stage 3)", LogKind.PROCESSING)
        viewModelScope.launch {
            delay(2500)
            _state.update { it.copy(coreState = CoreState.IDLE) }
        }
    }

    fun sendTextCommand() {
        val text = _state.value.textDraft.trim()
        if (text.isEmpty()) return
        _state.update { it.copy(textDraft = "", coreState = CoreState.PROCESSING) }
        addLog(text, LogKind.USER)
        addLog("Command received. The Gemini brain is connected in Stage 2.", LogKind.PROCESSING)
        viewModelScope.launch {
            delay(1500)
            _state.update { it.copy(coreState = CoreState.IDLE) }
        }
    }

    fun clearLog() {
        _state.update { it.copy(logs = emptyList()) }
        addLog("Conversation log cleared.", LogKind.SYSTEM)
    }

    private fun addLog(text: String, kind: LogKind) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        _state.update {
            it.copy(logs = (it.logs + LogEntry(nextId++, time, text, kind)).takeLast(200))
        }
    }

    private fun readSystemStatus(): SystemStatus {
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
        val cpuInfo = "$cores cores · ${Build.HARDWARE.ifBlank { "ARM" }}"

        return SystemStatus(
            batteryPercent = batteryPct,
            charging = charging,
            ramUsedMb = usedMb,
            ramTotalMb = totalMb,
            cpuInfo = cpuInfo,
            network = network,
            micGranted = micGranted,
            geminiStatus = _state.value.status.geminiStatus,
            termuxStatus = _state.value.status.termuxStatus,
            voiceStatus = _state.value.status.voiceStatus
        )
    }
}
