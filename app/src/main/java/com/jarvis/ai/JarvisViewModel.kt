package com.jarvis.ai

import android.app.ActivityManager
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jarvis.ai.apps.AppCatalog
import com.jarvis.ai.apps.AppInfo
import com.jarvis.ai.builder.AppBuilderAgent
import com.jarvis.ai.builder.BuildResult
import com.jarvis.ai.builder.ProjectInfo
import com.jarvis.ai.builder.ProjectKind
import com.jarvis.ai.builder.ProjectStore
import com.jarvis.ai.commands.Command
import com.jarvis.ai.commands.CommandRouter
import com.jarvis.ai.data.SettingsRepository
import com.jarvis.ai.gemini.ChatTurn
import com.jarvis.ai.gemini.GeminiClient
import com.jarvis.ai.gemini.GeminiResult
import com.jarvis.ai.memory.MemoryNote
import com.jarvis.ai.memory.MemoryStore
import com.jarvis.ai.memory.SecretFilter
import com.jarvis.ai.termux.TermuxBridge
import com.jarvis.ai.termux.TermuxCheck
import com.jarvis.ai.termux.TermuxResult
import com.jarvis.ai.termux.TermuxScript
import com.jarvis.ai.termux.TermuxScripts
import com.jarvis.ai.ui.theme.ThemePrefs
import com.jarvis.ai.voice.VoiceCallbacks
import com.jarvis.ai.voice.VoiceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class InputMode { VOICE, TEXT }
enum class CoreState { IDLE, LISTENING, PROCESSING, SPEAKING }
enum class LogKind { USER, JARVIS, SYSTEM, PROCESSING, SUCCESS, ERROR }
enum class Screen { MAIN, SETTINGS, APPS, TERMUX, BUILDER, MEMORY }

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

/** Something JARVIS will do only after the user says yes. */
sealed interface PendingAction {
    val label: String
    val question: String

    data class Launch(val app: AppInfo) : PendingAction {
        override val label: String get() = app.label
        override val question: String get() = "Open ${app.label}?"
    }

    data class Script(val script: TermuxScript) : PendingAction {
        override val label: String get() = "${script.title} script"
        override val question: String get() = "Run the ${script.title} script in Termux?"
    }

    data class Preview(val project: ProjectInfo) : PendingAction {
        override val label: String get() = "preview of ${project.name}"
        override val question: String
            get() = "Run a preview of ${project.name}? Its code runs inside JARVIS's viewer."
    }

    data class Export(val project: ProjectInfo) : PendingAction {
        override val label: String get() = "export of ${project.name}"
        override val question: String get() = "Export ${project.name} as a zip file?"
    }
}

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
    val sttLanguage: String = SettingsRepository.DEFAULT_STT,
    val apps: List<AppInfo> = emptyList(),
    val appSearch: String = "",
    val pendingAction: PendingAction? = null,
    val termuxCheck: TermuxCheck = TermuxCheck(false, false, false),
    val builderProjects: List<ProjectInfo> = emptyList(),
    val openProject: ProjectInfo? = null,
    val openFile: String? = null,
    val editorText: String = "",
    val errorLog: String = "",
    val builderStatus: String = "",
    val builderRequest: String = "",
    val builderBusy: Boolean = false,
    val previewOpen: Boolean = false,
    val previewPath: String? = null,
    val rememberConversation: Boolean = true,
    val useNotes: Boolean = true,
    val accentIndex: Int = 0,
    val notes: List<MemoryNote> = emptyList(),
    val transcriptView: List<ChatTurn> = emptyList(),
    val memoryDraft: String = ""
)

class JarvisViewModel(app: Application) : AndroidViewModel(app), VoiceCallbacks {

    private val settings = SettingsRepository(app)
    private val voice = VoiceEngine(app, this)
    private val catalog = AppCatalog(app)
    private val termux = TermuxBridge(app)
    private val store = ProjectStore(app)
    private val memory = MemoryStore(app)

    private val pendingScripts = mutableMapOf<Int, TermuxScript>()
    private var nextRequestId = 1

    private val termuxResultReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            intent ?: return
            val id = intent.getIntExtra(TermuxBridge.EXTRA_REQUEST_ID, -1)
            onTermuxResult(id, TermuxBridge.parseResult(intent))
        }
    }

    private val _state = MutableStateFlow(JarvisUiState())
    val state: StateFlow<JarvisUiState> = _state.asStateFlow()

    /** Full conversation transcript, saved between sessions if memory is on. */
    private val transcript = mutableListOf<ChatTurn>()
    private var nextId = 0L
    private var micGranted = false
    private var voiceRetries = 0

    init {
        ContextCompat.registerReceiver(
            app,
            termuxResultReceiver,
            IntentFilter(TermuxBridge.RESULT_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        _state.update { it.copy(accentIndex = ThemePrefs.accentIndex(app)) }
        addLog("JARVIS online. How may I assist you?", LogKind.JARVIS)

        viewModelScope.launch {
            val remember = settings.rememberConversation.first()
            if (remember) {
                val saved = withContext(Dispatchers.IO) { memory.loadTranscript() }
                transcript.addAll(saved)
                syncTranscript()
            }
        }
        viewModelScope.launch { refreshNotes() }
        viewModelScope.launch {
            settings.rememberConversation.collect { on -> _state.update { it.copy(rememberConversation = on) } }
        }
        viewModelScope.launch {
            settings.useNotes.collect { on -> _state.update { it.copy(useNotes = on) } }
        }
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

    fun showApps() {
        _state.update { it.copy(screen = Screen.APPS) }
        viewModelScope.launch {
            val list = catalog.apps()
            _state.update { it.copy(apps = list) }
        }
    }

    fun showTermux() {
        _state.update { it.copy(screen = Screen.TERMUX, termuxCheck = termux.check()) }
    }

    fun showBuilder() {
        _state.update { it.copy(screen = Screen.BUILDER) }
        refreshProjects()
    }

    fun openMemory() {
        _state.update { it.copy(screen = Screen.MEMORY) }
        viewModelScope.launch { refreshNotes() }
        syncTranscript()
    }

    fun setAppSearch(text: String) = _state.update { it.copy(appSearch = text) }

    fun launchFromList(app: AppInfo) {
        _state.update { it.copy(screen = Screen.MAIN) }
        launchApp(app)
    }

    fun openAppPermissionSettings() {
        val ctx = getApplication<Application>()
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.fromParts("package", ctx.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: ActivityNotFoundException) {
            addLog("Could not open JARVIS app settings.", LogKind.ERROR)
        }
    }

    fun testTermux() {
        val check = termux.check()
        when {
            !check.termuxInstalled -> addLog("Termux is not installed. Install it from F-Droid.", LogKind.ERROR)
            !check.runPermission -> addLog("Allow 'Run commands in Termux' for JARVIS first.", LogKind.ERROR)
            else -> runScript(TermuxScripts.STATUS)
        }
    }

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

    fun onMemoryDraftChanged(text: String) = _state.update { it.copy(memoryDraft = text) }

    fun clearLog() {
        _state.update { it.copy(logs = emptyList()) }
        addLog("Command log cleared.", LogKind.SYSTEM)
    }

    /** Called when the user taps CONFIRM or CANCEL, or says yes or no. */
    fun confirmPending(yes: Boolean) {
        val action = _state.value.pendingAction ?: return
        _state.update { it.copy(pendingAction = null) }
        if (!yes) {
            addLog("Cancelled: ${action.label}.", LogKind.SYSTEM)
            return
        }
        when (action) {
            is PendingAction.Launch -> launchApp(action.app)
            is PendingAction.Script -> runScript(action.script)
            is PendingAction.Preview -> startPreview(action.project)
            is PendingAction.Export -> exportProject(action.project)
        }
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
        if (!s.ttsReady) return
        voice.speak(text, s.voiceName.takeIf { it.isNotBlank() }, s.speechRate)
    }

    /** Shows a JARVIS reply in the log and speaks it when in voice mode. */
    private fun reply(text: String, kind: LogKind = LogKind.JARVIS) {
        addLog(text, kind)
        if (_state.value.inputMode == InputMode.VOICE) speakNow(text)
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
        if (!_state.value.speaking) return
        _state.update {
            it.copy(speaking = false, coreState = if (it.busy) CoreState.PROCESSING else CoreState.IDLE)
        }
        val s = _state.value
        if (s.continuous && s.inputMode == InputMode.VOICE && !s.busy && !s.listening) {
            startVoiceListening()
        }
    }

    // ---------- Commands ----------

    fun sendTextCommand() {
        val text = _state.value.textDraft.trim()
        if (text.isEmpty()) return
        _state.update { it.copy(textDraft = "") }
        submitCommand(text)
    }

    /** Local commands are handled here; everything else goes to Gemini. */
    private fun submitCommand(text: String) {
        if (_state.value.busy) {
            addLog("JARVIS is still working on the last request.", LogKind.SYSTEM)
            return
        }
        addLog(text, LogKind.USER)

        val pending = _state.value.pendingAction
        when (val route = CommandRouter.parse(text)) {
            is Command.Confirm -> if (pending != null) {
                confirmPending(route.yes)
                return
            }
            is Command.OpenApp -> {
                clearPending(pending)
                openApp(route.target)
                return
            }
            is Command.RunScript -> {
                clearPending(pending)
                requestScript(route.target)
                return
            }
            is Command.BuildApp -> {
                clearPending(pending)
                buildFromRequest(route.request)
                return
            }
            is Command.Remember -> {
                clearPending(pending)
                addNote(route.text)
                return
            }
            is Command.OpenTermux -> {
                clearPending(pending)
                showTermux()
                return
            }
            is Command.OpenBuilder -> {
                clearPending(pending)
                showBuilder()
                return
            }
            is Command.OpenMemory -> {
                clearPending(pending)
                openMemory()
                return
            }
            is Command.WhoMadeMe -> {
                clearPending(pending)
                reply("I was created by ${JarvisProfile.OWNER_NAME}. He built me as his personal assistant, JARVIS.")
                return
            }
            is Command.None -> Unit
        }
        clearPending(pending)

        viewModelScope.launch {
            val key = settings.geminiKey.first()
            val model = settings.geminiModel.first()
            if (key.isBlank()) {
                addLog("No Gemini API key set. Open Settings to add one.", LogKind.ERROR)
                return@launch
            }

            transcript.add(ChatTurn("user", text))
            trimTranscript()
            syncTranscript()
            setBusy(true, CoreState.PROCESSING)

            when (val result = GeminiClient.generate(
                key, model, contextWindow(), systemPrompt = buildSystemPrompt()
            )) {
                is GeminiResult.Success -> {
                    transcript.add(ChatTurn("model", result.text))
                    trimTranscript()
                    syncTranscript()
                    persistTranscript()
                    reply(result.text)
                }
                is GeminiResult.Failure -> {
                    if (transcript.lastOrNull()?.role == "user") transcript.removeAt(transcript.lastIndex)
                    syncTranscript()
                    addLog(result.message, LogKind.ERROR)
                }
            }
            setBusy(false, CoreState.IDLE)
        }
    }

    private fun clearPending(pending: PendingAction?) {
        if (pending != null) {
            _state.update { it.copy(pendingAction = null) }
            addLog("Previous request cancelled.", LogKind.SYSTEM)
        }
    }

    private fun openApp(target: String) {
        viewModelScope.launch {
            val app = catalog.findBest(target, catalog.apps())
            if (app == null) {
                if (target.contains("setting")) {
                    openSystemSettings()
                } else {
                    reply("I couldn't find $target on this phone, or it is disabled.", LogKind.ERROR)
                }
                return@launch
            }
            if (CommandRouter.isSensitive(app.label)) {
                _state.update { it.copy(pendingAction = PendingAction.Launch(app)) }
                reply("${app.label} is a sensitive app. Should I open it? Say yes or no, or tap a button.")
                return@launch
            }
            launchApp(app)
        }
    }

    private fun launchApp(app: AppInfo) {
        reply("Opening ${app.label}.")
        val intent = catalog.launchIntentFor(app.packageName)
        if (intent == null) {
            addLog("${app.label} cannot be opened. It may be disabled.", LogKind.ERROR)
            return
        }
        try {
            getApplication<Application>().startActivity(intent)
            addLog("Launched ${app.label}.", LogKind.SUCCESS)
        } catch (e: ActivityNotFoundException) {
            addLog("Could not open ${app.label}.", LogKind.ERROR)
        } catch (e: SecurityException) {
            addLog("Android blocked opening ${app.label}.", LogKind.ERROR)
        }
    }

    private fun openSystemSettings() {
        reply("Opening Settings.")
        try {
            getApplication<Application>().startActivity(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            addLog("Launched Settings.", LogKind.SUCCESS)
        } catch (e: ActivityNotFoundException) {
            addLog("Could not open Settings.", LogKind.ERROR)
        }
    }

    // ---------- Memory ----------

    /** Notes are only saved when the user asks, and never if they look like secrets. */
    private fun addNote(text: String) {
        if (text.isBlank()) return
        val refusal = SecretFilter.check(text, strict = true)
        if (refusal != null) {
            addLog(refusal, LogKind.ERROR)
            return
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) { memory.addNote(text) }
            refreshNotes()
            reply("Noted. I will remember that.")
        }
    }

    fun saveMemoryDraft() {
        val text = _state.value.memoryDraft.trim()
        if (text.isBlank()) return
        _state.update { it.copy(memoryDraft = "") }
        addNote(text)
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { memory.deleteNote(id) }
            refreshNotes()
            addLog("Note deleted.", LogKind.SYSTEM)
        }
    }

    fun setRememberConversation(on: Boolean) {
        _state.update { it.copy(rememberConversation = on) }
        viewModelScope.launch {
            settings.saveRememberConversation(on)
            if (on) {
                persistTranscript()
            } else {
                withContext(Dispatchers.IO) { memory.clearTranscript() }
            }
        }
        addLog(if (on) "Conversation memory on." else "Conversation memory off. Saved transcript deleted.", LogKind.SYSTEM)
    }

    fun setUseNotes(on: Boolean) {
        _state.update { it.copy(useNotes = on) }
        viewModelScope.launch { settings.saveUseNotes(on) }
    }

    fun setAccent(index: Int) {
        ThemePrefs.saveAccent(getApplication<Application>(), index)
        _state.update { it.copy(accentIndex = index) }
        addLog("Colour saved. Restart JARVIS to apply it.", LogKind.SYSTEM)
    }

    fun clearConversation() {
        transcript.clear()
        syncTranscript()
        viewModelScope.launch { withContext(Dispatchers.IO) { memory.clearTranscript() } }
        addLog("Conversation cleared.", LogKind.SYSTEM)
    }

    fun clearAllMemory() {
        clearConversation()
        viewModelScope.launch {
            withContext(Dispatchers.IO) { memory.clearNotes() }
            refreshNotes()
            addLog("All saved memory cleared.", LogKind.SYSTEM)
        }
    }

    private suspend fun refreshNotes() {
        val list = withContext(Dispatchers.IO) { memory.loadNotes() }
        _state.update { it.copy(notes = list.sortedByDescending { n -> n.createdAt }) }
    }

    private fun syncTranscript() {
        _state.update { it.copy(transcriptView = transcript.toList()) }
    }

    private fun persistTranscript() {
        if (!_state.value.rememberConversation) return
        val snapshot = transcript.toList()
        viewModelScope.launch {
            withContext(Dispatchers.IO) { memory.saveTranscript(snapshot) }
        }
    }

    /** Only the most recent turns are sent with each request, to keep replies fast. */
    private fun contextWindow(): List<ChatTurn> =
        transcript.takeLast(MAX_CONTEXT_TURNS).dropWhile { it.role != "user" }

    private fun buildSystemPrompt(): String {
        val s = _state.value
        if (!s.useNotes || s.notes.isEmpty()) return GeminiClient.DEFAULT_SYSTEM_PROMPT
        val facts = s.notes.take(30).joinToString("\n") { "- ${it.text}" }
        return GeminiClient.DEFAULT_SYSTEM_PROMPT +
                "\n\nThings the user asked you to remember. Use them only when relevant; never repeat them unprompted:\n" +
                facts
    }

    private fun trimTranscript() {
        while (transcript.size > MemoryStore.MAX_TRANSCRIPT) transcript.removeAt(0)
    }

    // ---------- Termux ----------

    private fun requestScript(target: String) {
        val script = TermuxScripts.find(target)
        if (script == null) {
            addLog(
                "No approved Termux script called '$target'. Approved: " +
                        TermuxScripts.ALL.joinToString(", ") { it.title } + ".",
                LogKind.ERROR
            )
            return
        }
        val check = termux.check()
        when {
            !check.termuxInstalled -> addLog("Termux is not installed. Install it from F-Droid, then try again.", LogKind.ERROR)
            !check.runPermission -> addLog(
                "Allow 'Run commands in Termux' for JARVIS first. Open TERMUX and tap OPEN PERMISSIONS.",
                LogKind.ERROR
            )
            else -> {
                _state.update { it.copy(pendingAction = PendingAction.Script(script)) }
                reply("Run the ${script.title} script in Termux? Say yes or no, or tap a button.")
            }
        }
    }

    private fun runScript(script: TermuxScript) {
        val id = nextRequestId++
        val started = termux.run(script, id)
        started.onFailure { e ->
            addLog(
                "Could not reach Termux (${e.message ?: "unknown error"}). " +
                        "Check that Termux is installed and the run permission is on.",
                LogKind.ERROR
            )
            return
        }
        pendingScripts[id] = script
        addLog("Running ${script.title} in Termux...", LogKind.PROCESSING)

        viewModelScope.launch {
            delay(TERMUX_TIMEOUT_MS)
            if (pendingScripts.remove(id) != null) {
                addLog(
                    "No reply from Termux. Check that Termux is open at least once, and that allow-external-apps is set.",
                    LogKind.ERROR
                )
            }
        }
    }

    private fun onTermuxResult(id: Int, result: TermuxResult) {
        val script = pendingScripts.remove(id) ?: return
        when {
            result.error != null -> addLog("${script.title} failed: ${result.error}", LogKind.ERROR)
            result.exitCode != 0 -> addLog(
                "${script.title} failed (exit ${result.exitCode}). ${result.stderr.take(300)}",
                LogKind.ERROR
            )
            else -> {
                addLog("${script.title} finished.", LogKind.SUCCESS)
                reply(result.stdout.trim().ifBlank { "The script finished with no output." }.take(600))
            }
        }
    }

    // ---------- App builder ----------

    fun buildApp() {
        val request = _state.value.builderRequest.trim()
        if (request.isBlank()) return
        _state.update { it.copy(builderRequest = "") }
        buildFromRequest(request)
    }

    fun setBuilderRequest(text: String) = _state.update { it.copy(builderRequest = text) }

    private fun buildFromRequest(request: String) {
        if (_state.value.builderBusy) {
            addLog("The app builder is already working.", LogKind.SYSTEM)
            return
        }
        viewModelScope.launch {
            val key = settings.geminiKey.first()
            val model = settings.geminiModel.first()
            if (key.isBlank()) {
                addLog("No Gemini API key set. Open Settings to add one.", LogKind.ERROR)
                return@launch
            }
            _state.update { it.copy(builderBusy = true, builderStatus = "Planning and writing the app...") }
            addLog("Planning: $request", LogKind.PROCESSING)

            when (val result = AppBuilderAgent.generate(key, model, request)) {
                is BuildResult.Failure -> {
                    addLog(result.message, LogKind.ERROR)
                    _state.update { it.copy(builderStatus = "Generation failed.") }
                }
                is BuildResult.Success -> {
                    val created = withContext(Dispatchers.IO) { runCatching { store.create(result.spec) } }
                    created.onSuccess { (info, warnings) ->
                        warnings.forEach { addLog(it, LogKind.SYSTEM) }
                        addLog("Created ${info.name} with ${info.files.size} files.", LogKind.SUCCESS)
                        refreshProjects()
                        openProject(info)
                        reply("I've created ${info.name}. Open the app builder to review the code.")
                    }.onFailure { e ->
                        addLog("Could not save the project: ${e.message}", LogKind.ERROR)
                    }
                }
            }
            _state.update { it.copy(builderBusy = false) }
        }
    }

    fun refreshProjects() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { store.list() }
            _state.update { it.copy(builderProjects = list) }
        }
    }

    fun openProject(info: ProjectInfo) {
        viewModelScope.launch {
            val first = info.files.firstOrNull { it == "index.html" } ?: info.files.firstOrNull()
            val content = first?.let { path ->
                withContext(Dispatchers.IO) { store.readFile(info.id, path) }
            }.orEmpty()
            _state.update {
                it.copy(
                    openProject = info,
                    openFile = first,
                    editorText = content,
                    errorLog = "",
                    builderStatus = if (it.builderStatus.isBlank() || it.openProject?.id != info.id) {
                        "Generated, not compiled or run yet."
                    } else it.builderStatus,
                    previewOpen = false
                )
            }
        }
    }

    fun selectFile(path: String) {
        val project = _state.value.openProject ?: return
        viewModelScope.launch {
            val content = withContext(Dispatchers.IO) { store.readFile(project.id, path) }.orEmpty()
            _state.update { it.copy(openFile = path, editorText = content) }
        }
    }

    fun onEditorChange(text: String) = _state.update { it.copy(editorText = text) }

    fun saveFile() {
        val s = _state.value
        val project = s.openProject ?: return
        val path = s.openFile ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { store.writeFile(project.id, path, s.editorText) }
            if (ok) addLog("Saved $path.", LogKind.SUCCESS) else addLog("Could not save $path.", LogKind.ERROR)
        }
    }

    fun onErrorLogChange(text: String) = _state.update { it.copy(errorLog = text) }

    fun fixWithJarvis() {
        val project = _state.value.openProject ?: return
        val errorLog = _state.value.errorLog.trim()
        if (errorLog.isBlank()) {
            addLog("Paste the error log first.", LogKind.ERROR)
            return
        }
        if (_state.value.builderBusy) return
        viewModelScope.launch {
            val key = settings.geminiKey.first()
            val model = settings.geminiModel.first()
            if (key.isBlank()) {
                addLog("No Gemini API key set. Open Settings to add one.", LogKind.ERROR)
                return@launch
            }
            _state.update { it.copy(builderBusy = true, builderStatus = "Finding and fixing the error...") }
            addLog("Asking JARVIS to fix ${project.name}...", LogKind.PROCESSING)

            val contents = withContext(Dispatchers.IO) {
                project.files
                    .filter { it.substringAfterLast('.', "") in TEXT_EXTENSIONS }
                    .take(12)
                    .mapNotNull { path -> store.readFile(project.id, path)?.let { path to it } }
            }

            when (val result = AppBuilderAgent.fix(key, model, project, contents, errorLog)) {
                is BuildResult.Failure -> {
                    addLog(result.message, LogKind.ERROR)
                    _state.update { it.copy(builderStatus = "Fix failed.") }
                }
                is BuildResult.Success -> {
                    val written = withContext(Dispatchers.IO) { store.applyFiles(project.id, result.spec.files) }
                    val updated = withContext(Dispatchers.IO) { store.get(project.id) }
                    addLog("Applied ${written.size} file change(s). ${result.spec.description}", LogKind.SUCCESS)
                    _state.update { it.copy(builderStatus = "Fixed. Run or rebuild to verify.") }
                    refreshProjects()
                    updated?.let { openProject(it) }
                }
            }
            _state.update { it.copy(builderBusy = false) }
        }
    }

    fun requestPreview() {
        val project = _state.value.openProject ?: return
        if (project.kind != ProjectKind.WEB) {
            addLog(
                if (project.kind == ProjectKind.PYTHON)
                    "Python apps run in Termux: open Termux and run python3 on the main file."
                else
                    "Android apps are built with GitHub Actions or Android Studio. Paste errors here to fix them.",
                LogKind.SYSTEM
            )
            return
        }
        _state.update { it.copy(pendingAction = PendingAction.Preview(project)) }
    }

    private fun startPreview(project: ProjectInfo) {
        val file = store.safeFile(project.id, "index.html")
        if (file == null || !file.isFile) {
            addLog("This project has no index.html to preview.", LogKind.ERROR)
            return
        }
        _state.update {
            it.copy(screen = Screen.BUILDER, previewOpen = true, previewPath = file.absolutePath)
        }
        addLog("Previewing ${project.name}.", LogKind.SUCCESS)
    }

    fun closePreview() = _state.update { it.copy(previewOpen = false, previewPath = null) }

    fun onPreviewError(message: String) = addLog("Preview error: $message", LogKind.ERROR)

    fun requestExport() {
        val project = _state.value.openProject ?: return
        _state.update { it.copy(pendingAction = PendingAction.Export(project)) }
    }

    private fun exportProject(project: ProjectInfo) {
        viewModelScope.launch {
            val zip = withContext(Dispatchers.IO) { runCatching { store.exportZip(project.id) } }
            zip.onSuccess { file ->
                shareFile(file)
                addLog("Exported ${project.name} as ${file.name}.", LogKind.SUCCESS)
            }.onFailure { e ->
                addLog("Export failed: ${e.message}", LogKind.ERROR)
            }
        }
    }

    private fun shareFile(file: File) {
        val ctx = getApplication<Application>()
        val uri = FileProvider.getUriForFile(ctx, FILE_PROVIDER_AUTHORITY, file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/zip")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            ctx.startActivity(Intent.createChooser(send, "Export project").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            addLog("No app is available to share the zip.", LogKind.ERROR)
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

    // ---------- Helpers ----------

    private fun setBusy(busy: Boolean, core: CoreState) {
        _state.update { it.copy(busy = busy, coreState = core) }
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

        val tc = termux.check()
        val termuxLabel = when {
            !tc.termuxInstalled -> "Not installed"
            !tc.runPermission -> "Permission needed"
            tc.apiInstalled -> "Ready + API"
            else -> "Ready"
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
            termuxStatus = termuxLabel,
            voiceStatus = voiceLabel
        )
    }

    override fun onCleared() {
        try {
            getApplication<Application>().unregisterReceiver(termuxResultReceiver)
        } catch (e: IllegalArgumentException) {
            // Already unregistered.
        }
        voice.release()
        super.onCleared()
    }

    companion object {
        private const val MAX_CONTEXT_TURNS = 20
        private const val TERMUX_TIMEOUT_MS = 30_000L
        private const val FILE_PROVIDER_AUTHORITY = "com.jarvis.ai.fileprovider"
        private val VOICE_LANGUAGES = setOf("en", "hi", "mr")
        private val TEXT_EXTENSIONS = setOf(
            "html", "css", "js", "py", "kt", "java", "xml", "gradle", "kts", "json", "md", "txt", "properties", "pro"
        )
    }
}
