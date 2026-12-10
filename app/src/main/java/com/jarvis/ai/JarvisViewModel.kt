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
import com.jarvis.ai.voice.VoiceCallbacks
import com.jarvis.ai.voice.VoiceEngine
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
    val voiceStatus: String = "Starting"
)

data class JarvisUiState(
    val screen: Screen = Screen.MAIN,
    val inputMode: InputMode = InputMode.VOICE,
    val coreState: CoreState = CoreState.IDLE,
    val logs: List<LogEntry> = emptyList(),
    val status: SystemStatus = SystemStatus(),
    val textDraft: String = "",
    val partialText: String = "",
    val listening: Boolean = false,
    val speaking: Boolean = false,
    val busy: Boolean = false,
    val continuous: Boolean = false,
    val keySaved: Boolean = false,
    val keyHint: String = "",
    val keyDraft: String = "",
    val modelDraft: String = SettingsRepository.DEFAULT_MODEL,
    val ttsReady: Boolean = false,
    val voices: List<String> = emptyList(),
    val voiceName: String = "",
    val speechRate: Float = SettingsRepository.DEFAULT_RATE,
    val sttLanguage: String = SettingsRepository.DEFAULT_STT
)

class JarvisViewModel(app: Application) : AndroidViewModel(app), VoiceCallbacks {

    private val settings = SettingsRepository(app)
    private val voice = VoiceEngine(app, this)

    private val _state = MutableStateFlow(JarvisUiState())
    val state: StateFlow<JarvisUiState> = _state.asStateFlow()

    private val history = mutableListOf<ChatTurn>()
    private var nextId = 0L
    private var micGranted = false
    private var voiceRetries = 0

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
            settings.voiceName.collect { name -> _state.update { it.copy(voiceName = name) } }
        }
        viewModelScope.launch {
            settings.speechRate.collect { rate -> _state.update { it.copy(speechRate = rate) } }
        }
        viewModelScope.launch {
            settings.sttLanguage.collect { tag -> _state.update { it.copy(sttLanguage = tag) } }
        }
        viewModelScope.launch {
            settings.continuous.collect { on -> _state.update { it.copy(continuous = on) } }
        }
        viewModelScope.launch {
            while (true) {
                _state.update { current ->
                    current.copy(
                        status = readSystemStatus(
                            geminiLabel = if (current.keySaved) "Key saved" else "Not configured",
                            voiceLabel = when {
                                current.speaking -> "Speaking"
                                current.listening -> "Listening"
                                current.ttsReady -> "Ready"
                                else -> "Starting"
                            }
                        )
                    )
                }
                delay(3000)
            }
        }
    }

    // ---------- Screen and input controls ----------

    fun setScreen(screen: Screen) = _state.update { it.copy(screen = screen) }

    fun setMicPermission(granted: Boolean) {
        micGranted = granted
        if (!granted) addLog("Microphone permission denied. Voice input is unavailable.", LogKind.ERROR)
    }

    fun setInputMode(mode: InputMode) {
        if (mode == InputMode.TEXT) {
            voice.stopListening()
            stopSpeakingNow()
        }
        _state.update { it.copy(inputMode = mode) }
    }

    fun onTextDraftChanged(text: String) = _state.update { it.copy(textDraft = text) }

    fun onKeyDraftChanged(text: String) = _state.update { it.copy(keyDraft = text) }

    fun onModelDraftChanged(text: String) = _state.update { it.copy(modelDraft = text) }

    fun clearLog() {
        _state.update { it.copy(logs = emptyList()) }
        addLog("Command log cleared.", LogKind.SYSTEM)
    }

    // ---------- Voice controls ----------

    fun onMicPressed() {
        val s = _state.value
        if (!micGranted) {
            addLog("Cannot listen: grant microphone permission first.", LogKind.ERROR)
            return
        }
        if (s.listening) {
            voice.stopListening()
            return
        }
        if (s.speaking) stopSpeakingNow()
        if (s.busy) return
        voiceRetries = 0
        startVoiceListening()
    }

    fun onStopSpeaking() = stopSpeakingNow()

    fun toggleContinuous() {
        val on = !_state.value.continuous
        viewModelScope.launch { settings.saveContinuous(on) }
        addLog(if (on) "Continuous conversation on." else "Continuous conversation off.", LogKind.SYSTEM)
        if (on && _state.value.inputMode == InputMode.VOICE && !_state.value.listening &&
            !_state.value.speaking && !_state.value.busy
        ) {
            startVoiceListening()
        }
    }

    fun selectVoice(name: String) {
        viewModelScope.launch { settings.saveVoice(name) }
    }

    fun setSpeechRate(rate: Float) {
        _state.update { it.copy(speechRate = rate) }
        viewModelScope.launch { settings.saveRate(rate) }
    }

    fun selectSttLanguage(tag: String) {
        viewModelScope.launch { settings.saveSttLanguage(tag) }
    }

    fun testVoice() {
        speakNow("JARVIS voice check. All systems are ready.")
    }

    private fun startVoiceListening() {
        if (!micGranted) return
        _state.update { it.copy(listening = true, coreState = CoreState.LISTENING, partialText = "") }
        voice.startListening(_state.value.sttLanguage)
    }

    private fun stopSpeakingNow() {
        voice.stopSpeaking()
        _state.update {
            it.copy(speaking = false, coreState = if (it.busy) CoreState.PROCESSING else CoreState.IDLE)
        }
    }

    private fun speakNow(text: String) {
        val s = _state.value
        if (!s.ttsReady) {
            addLog("The voice engine is still starting.", LogKind.SYSTEM)
            return
        }
        voice.speak(text, s.voiceName.takeIf { it.isNotBlank() }, s.speechRate)
    }

    // ---------- VoiceCallbacks ----------

    override fun onTtsReady() {
        _state.update {
            it.copy(ttsReady = true, voices = voice.voiceNames(VOICE_LANGUAGES))
        }
    }

    override fun onTtsFailed(message: String) {
        addLog(message, LogKind.ERROR)
    }

    override fun onListeningStarted() {
        _state.update { it.copy(listening = true, coreState = CoreState.LISTENING) }
    }

    override fun onPartialText(text: String) {
        _state.update { it.copy(partialText = text) }
    }

    override fun onFinalText(text: String) {
        voiceRetries = 0
        _state.update { it.copy(listening = false, partialText = "") }
        submitCommand(text)
    }

    override fun onListenError(message: String, recoverable: Boolean) {
        _state.update { it.copy(listening = false, partialText = "") }
        val s = _state.value
        if (recoverable && s.continuous && s.inputMode == InputMode.VOICE && voiceRetries < 3) {
            voiceRetries++
            startVoiceListening()
            return
        }
        addLog(message, if (recoverable) LogKind.SYSTEM else LogKind.ERROR)
        if (recoverable && s.continuous) {
            voiceRetries = 0
            addLog("Conversation paused. Tap the mic to continue.", LogKind.SYSTEM)
        }
        _state.update {
            if (!it.busy && !it.speaking) it.copy(coreState = CoreState.IDLE) else it
        }
    }

    override fun onSpeakingStarted() {
        _state.update { it.copy(speaking = true, coreState = CoreState.SPEAKING) }
    }

    override fun onSpeakingFinished() {
        // Guard: the engine can report "finished" after we already stopped speaking.
        if (!_state.value.speaking) return
        _state.update {
            it.copy(speaking = false, coreState = if (it.busy) CoreState.PROCESSING else CoreState.IDLE)
        }
        val s = _state.value
        if (s.continuous && s.inputMode == InputMode.VOICE && !s.busy && !s.listening) {
            startVoiceListening()
        }
    }

    // ---------- Commands and Gemini ----------

    fun sendTextCommand() {
        val text = _state.value.textDraft.trim()
        if (text.isEmpty()) return
        _state.update { it.copy(textDraft = "") }
        submitCommand(text)
    }

    private fun submitCommand(text: String) {
        if (_state.value.busy) {
            addLog("JARVIS is still working on the last request.", LogKind.SYSTEM)
            return
        }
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
                    if (_state.value.inputMode == InputMode.VOICE) speakNow(result.text)
                }
                is GeminiResult.Failure -> {
                    if (history.isNotEmpty()) history.removeAt(history.lastIndex)
                    addLog(result.message, LogKind.ERROR)
                }
            }
            setBusy(false, CoreState.IDLE)
        }
    }

    // ---------- Settings actions ----------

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
            when (val result = GeminiClient.generate(
                key, model, listOf(ChatTurn("user", "Reply with exactly: JARVIS link confirmed."))
            )) {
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

    // ---------- Helpers ----------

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

    private fun readSystemStatus(geminiLabel: String, voiceLabel: String): SystemStatus {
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
            voiceStatus = voiceLabel
        )
    }

    override fun onCleared() {
        voice.release()
        super.onCleared()
    }

    companion object {
        private const val MAX_HISTORY = 20
        private val VOICE_LANGUAGES = setOf("en", "hi", "mr")
    }
}
