package com.jarvis.ai.memory

import android.content.Context
import com.jarvis.ai.gemini.ChatTurn
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File

data class MemoryNote(val id: Long, val text: String, val createdAt: Long)

/** Blocks passwords and API keys from ever being saved. */
object SecretFilter {
    private val KEY_PATTERNS = listOf(
        Regex("AIza[0-9A-Za-z_\\-]{20,}"),
        Regex("ghp_[A-Za-z0-9]{20,}"),
        Regex("sk-[A-Za-z0-9]{16,}")
    )
    private val WORD_PATTERN = Regex("(?i)\\b(password|passcode|passwd|api[ _-]?key|secret|token|otp|pin)\\b")

    /** Returns a refusal message if the text looks like a secret, otherwise null. */
    fun check(text: String, strict: Boolean = true): String? {
        val hit = KEY_PATTERNS.any { it.containsMatchIn(text) } ||
                (strict && WORD_PATTERN.containsMatchIn(text))
        return if (hit) "That looks like a password or API key, so JARVIS will not save it." else null
    }
}

/** Saves the conversation transcript and user-approved notes as JSON in private storage. */
class MemoryStore(context: Context) {

    private val dir = File(context.filesDir, "memory").apply { mkdirs() }
    private val transcriptFile = File(dir, "transcript.json")
    private val notesFile = File(dir, "notes.json")

    fun loadTranscript(): List<ChatTurn> =
        readArray(transcriptFile) { o -> ChatTurn(o.optString("role"), o.optString("text")) }
            .filter { (it.role == "user" || it.role == "model") && it.text.isNotBlank() }

    /** Secret-looking messages are dropped before anything is written. */
    fun saveTranscript(turns: List<ChatTurn>) {
        val arr = JSONArray()
        turns.filter { SecretFilter.check(it.text, strict = false) == null }
            .takeLast(MAX_TRANSCRIPT)
            .forEach { arr.put(JSONObject().put("role", it.role).put("text", it.text)) }
        transcriptFile.writeText(arr.toString())
    }

    fun clearTranscript() {
        transcriptFile.delete()
    }

    fun loadNotes(): List<MemoryNote> =
        readArray(notesFile) { o -> MemoryNote(o.optLong("id"), o.optString("text"), o.optLong("createdAt")) }

    fun addNote(text: String): MemoryNote {
        val note = MemoryNote(System.nanoTime(), text.trim().take(500), System.currentTimeMillis())
        writeNotes(loadNotes() + note)
        return note
    }

    fun deleteNote(id: Long) {
        writeNotes(loadNotes().filter { it.id != id })
    }

    fun clearNotes() {
        notesFile.delete()
    }

    private fun writeNotes(notes: List<MemoryNote>) {
        val arr = JSONArray()
        notes.forEach { n ->
            arr.put(JSONObject().put("id", n.id).put("text", n.text).put("createdAt", n.createdAt))
        }
        notesFile.writeText(arr.toString())
    }

    private fun <T> readArray(file: File, map: (JSONObject) -> T): List<T> = try {
        if (!file.isFile) {
            emptyList()
        } else {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map { map(arr.getJSONObject(it)) }
        }
    } catch (e: JSONException) {
        emptyList()
    }

    companion object {
        const val MAX_TRANSCRIPT = 200
    }
}
