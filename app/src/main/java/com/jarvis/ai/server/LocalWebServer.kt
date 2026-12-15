package com.jarvis.ai.server

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import com.jarvis.ai.builder.AppBuilderAgent
import com.jarvis.ai.builder.BuildResult
import com.jarvis.ai.data.SettingsRepository
import com.jarvis.ai.gemini.ChatTurn
import com.jarvis.ai.gemini.GeminiClient
import com.jarvis.ai.gemini.GeminiResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Serves the original JARVIS web interface (its files are included unchanged) on 127.0.0.1
 * inside the app, and answers the same /api routes the web page calls. The answers use the
 * app's own Gemini connection, so the APK needs no Python server or Termux.
 */
class LocalWebServer(private val context: Context) {

    private class BadRequest(message: String) : Exception(message)

    private val repository = SettingsRepository(context)
    private val sessions = ConcurrentHashMap<String, MutableList<ChatTurn>>()
    private val pool = Executors.newCachedThreadPool()
    @Volatile
    private var serverSocket: ServerSocket? = null

    fun start() {
        if (serverSocket != null) return
        val socket = ServerSocket(PORT, 50, InetAddress.getByName(HOST))
        serverSocket = socket
        Thread {
            while (!socket.isClosed) {
                try {
                    val client = socket.accept()
                    pool.execute { handle(client) }
                } catch (e: IOException) {
                    // Socket closed while stopping.
                }
            }
        }.apply {
            isDaemon = true
            name = "jarvis-web-server"
        }.start()
    }

    fun stop() {
        serverSocket?.close()
        serverSocket = null
    }

    // ---------- HTTP handling ----------

    private fun handle(client: Socket) {
        client.use { socket ->
            socket.soTimeout = 20_000
            val input = BufferedInputStream(socket.getInputStream())
            val output = socket.getOutputStream()

            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val path = parts[1].substringBefore("?")

            val headers = HashMap<String, String>()
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
            }

            val length = headers["content-length"]?.toIntOrNull() ?: 0
            if (length < 0 || length > MAX_BODY) {
                sendJson(output, JSONObject().put("error", "Request is empty or too large."), 413)
                return
            }
            val body = readBody(input, length)

            try {
                when {
                    method == "GET" && path == "/api/status" -> sendJson(output, status())
                    method == "GET" -> serveAsset(output, path)
                    method == "POST" && path == "/api/chat" -> sendJson(output, chat(parse(body)))
                    method == "POST" && path == "/api/build" -> sendJson(output, build(parse(body)))
                    method == "POST" && path == "/api/save-project" -> sendJson(output, saveProject(parse(body)))
                    method == "POST" && path == "/api/reset-chat" -> sendJson(output, resetChat(parse(body)))
                    else -> sendJson(output, JSONObject().put("error", "Not found"), 404)
                }
            } catch (e: BadRequest) {
                sendJson(output, JSONObject().put("error", e.message), 400)
            } catch (e: Exception) {
                sendJson(output, JSONObject().put("error", e.message ?: "Something went wrong."), 500)
            }
        }
    }

    private fun readLine(input: InputStream): String? {
        val buffer = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) return if (buffer.isEmpty()) null else buffer.toString()
            if (b == '\n'.code) return buffer.toString().trimEnd('\r')
            buffer.append(b.toChar())
        }
    }

    private fun readBody(input: InputStream, length: Int): String {
        if (length <= 0) return ""
        val bytes = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(bytes, read, length - read)
            if (n < 0) break
            read += n
        }
        return String(bytes, 0, read, Charsets.UTF_8)
    }

    private fun send(output: OutputStream, code: Int, contentType: String, bytes: ByteArray) {
        val reason = when (code) {
            200 -> "OK"
            400 -> "Bad Request"
            404 -> "Not Found"
            413 -> "Payload Too Large"
            else -> "Internal Server Error"
        }
        val header = "HTTP/1.1 $code $reason\r\n" +
                "Content-Type: $contentType\r\n" +
                "Content-Length: ${bytes.size}\r\n" +
                "Cache-Control: no-store\r\n" +
                "X-Content-Type-Options: nosniff\r\n" +
                "Connection: close\r\n\r\n"
        output.write(header.toByteArray(Charsets.US_ASCII))
        output.write(bytes)
        output.flush()
    }

    private fun sendJson(output: OutputStream, payload: JSONObject, code: Int = 200) {
        send(output, code, "application/json; charset=utf-8", payload.toString().toByteArray(Charsets.UTF_8))
    }

    private fun serveAsset(output: OutputStream, path: String) {
        val entry = ASSETS[path] ?: run {
            sendJson(output, JSONObject().put("error", "Not found"), 404)
            return
        }
        val bytes = context.assets.open("web/${entry.first}").use { it.readBytes() }
        send(output, 200, entry.second, bytes)
    }

    private fun parse(text: String): JSONObject = try {
        JSONObject(text)
    } catch (e: JSONException) {
        throw BadRequest("Request must contain valid JSON.")
    }

    // ---------- API routes (same names and response fields as the web page expects) ----------

    private fun status(): JSONObject {
        val key = runBlocking { repository.geminiKey.first() }
        val model = runBlocking { repository.geminiModel.first() }
        return JSONObject()
            .put("ok", true)
            .put("gemini_configured", key.isNotBlank())
            .put("model", model)
            .put("server", "online")
            .put("metrics", metrics())
            .put("projects_dir", projectsRoot().absolutePath)
    }

    private fun metrics(): JSONObject {
        val am = context.getSystemService(ActivityManager::class.java)
        val mem = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mem)
        val ram: Any = if (mem.totalMem > 0) (mem.totalMem - mem.availMem) * 100 / mem.totalMem else JSONObject.NULL

        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct: Any = if (level >= 0 && scale > 0) level * 100 / scale else JSONObject.NULL

        return JSONObject()
            // Android 8+ does not let apps read overall CPU usage, so this is reported as unavailable.
            .put("cpu", JSONObject.NULL)
            .put("ram", ram)
            .put("battery", batteryPct)
            .put("uptime_minutes", SystemClock.elapsedRealtime() / 60_000L)
    }

    private fun chat(body: JSONObject): JSONObject {
        val message = body.optString("message").trim()
        if (message.isEmpty() || message.length > 10_000) {
            throw BadRequest("Enter a message (maximum 10,000 characters).")
        }
        val sid = sessionId(body)
        val (key, model) = credentials()

        val turns = sessions.getOrPut(sid) { mutableListOf() }
        val contextTurns = synchronized(turns) {
            turns.add(ChatTurn("user", message))
            trim(turns)
            turns.toList().dropWhile { it.role != "user" }
        }

        return when (val result = runBlocking {
            GeminiClient.generate(key, model, contextTurns, systemPrompt = CHAT_SYSTEM_PROMPT)
        }) {
            is GeminiResult.Success -> {
                synchronized(turns) {
                    turns.add(ChatTurn("model", result.text))
                    trim(turns)
                }
                JSONObject().put("ok", true).put("reply", result.text).put("interaction_id", JSONObject.NULL)
            }
            is GeminiResult.Failure -> {
                synchronized(turns) {
                    if (turns.lastOrNull()?.role == "user") turns.removeAt(turns.lastIndex)
                }
                throw IllegalStateException(result.message)
            }
        }
    }

    private fun build(body: JSONObject): JSONObject {
        val idea = body.optString("idea").trim()
        if (idea.isEmpty() || idea.length > 5_000) {
            throw BadRequest("Describe the app first (maximum 5,000 characters).")
        }
        val (key, model) = credentials()
        val spec = when (val result = runBlocking { AppBuilderAgent.generate(key, model, idea) }) {
            is BuildResult.Success -> result.spec
            is BuildResult.Failure -> throw IllegalStateException(result.message)
        }

        val files = JSONArray()
        spec.files.filter { isAllowedPath(it.first) }.forEach { (path, content) ->
            files.put(JSONObject().put("path", path).put("content", content))
        }
        if (files.length() == 0) throw IllegalStateException("Gemini did not return usable project files.")

        return JSONObject()
            .put("ok", true)
            .put("name", safeName(spec.name))
            .put("summary", spec.description.take(1200).ifBlank { "Project generated by Gemini." })
            .put("files", files)
    }

    private fun saveProject(body: JSONObject): JSONObject {
        val name = safeName(body.optString("name", "Jarvis-Project"))
        val arr = body.optJSONArray("files") ?: throw BadRequest("No files to save.")
        val files = (0 until arr.length()).mapNotNull { i ->
            val item = arr.optJSONObject(i) ?: return@mapNotNull null
            val path = item.optString("path").trim()
            if (!isAllowedPath(path)) throw BadRequest("A file had an unsafe path or type and was rejected.")
            path to item.optString("content")
        }
        if (files.isEmpty()) throw BadRequest("No files to save.")

        val root = projectsRoot()
        val dest = File(root, name)
        if (dest.exists()) {
            throw BadRequest("A project with that name already exists. Rename it in the builder and save again.")
        }
        dest.mkdirs()
        try {
            val base = dest.canonicalFile
            files.forEach { (path, content) ->
                val target = File(base, path).canonicalFile
                if (!target.path.startsWith(base.path + File.separator)) {
                    throw BadRequest("Unsafe nested file path rejected.")
                }
                target.parentFile?.mkdirs()
                target.writeText(content.take(200_000), Charsets.UTF_8)
            }
            val zip = File(root, "$name.zip")
            ZipOutputStream(FileOutputStream(zip)).use { zos ->
                base.walkTopDown().filter { it.isFile }.forEach { f ->
                    zos.putNextEntry(ZipEntry(f.relativeTo(base).invariantSeparatorsPath))
                    f.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            return JSONObject()
                .put("ok", true)
                .put("saved_to", base.absolutePath)
                .put("zip_path", zip.absolutePath)
        } catch (e: Exception) {
            dest.deleteRecursively()
            throw e
        }
    }

    private fun resetChat(body: JSONObject): JSONObject {
        sessions.remove(sessionId(body))
        return JSONObject().put("ok", true)
    }

    // ---------- Helpers ----------

    private fun credentials(): Pair<String, String> {
        val key = runBlocking { repository.geminiKey.first() }
        if (key.isBlank()) throw BadRequest("Gemini API key is not set yet. Restart JARVIS and paste your key.")
        val model = runBlocking { repository.geminiModel.first() }
        return key to model
    }

    private fun sessionId(body: JSONObject): String {
        val sid = body.optString("session_id").replace(Regex("[^a-zA-Z0-9_-]"), "").take(80)
        if (sid.isEmpty()) throw BadRequest("Chat session is missing. Refresh the dashboard.")
        return sid
    }

    private fun trim(turns: MutableList<ChatTurn>) {
        while (turns.size > MAX_TURNS) turns.removeAt(0)
    }

    private fun isAllowedPath(path: String): Boolean =
        path.isNotBlank() &&
                !path.startsWith("/") &&
                !path.contains("..") &&
                !path.contains("\\") &&
                path.substringAfterLast('.', "").lowercase() in ALLOWED_EXTENSIONS

    private fun safeName(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9_-]+"), "-").trim('-').take(60).ifEmpty { "Jarvis-Project" }

    private fun projectsRoot(): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, "JARVIS_PROJECTS").apply { mkdirs() }

    companion object {
        const val HOST = "127.0.0.1"
        const val PORT = 8765
        private const val MAX_BODY = 1_200_000
        private const val MAX_TURNS = 20

        private val ALLOWED_EXTENSIONS = setOf(
            "html", "css", "js", "json", "md", "txt", "py", "kt", "java",
            "xml", "gradle", "kts", "properties", "pro"
        )

        /** Route -> (file in assets/web, content type). */
        private val ASSETS = mapOf(
            "/" to ("index.html" to "text/html; charset=utf-8"),
            "/index.html" to ("index.html" to "text/html; charset=utf-8"),
            "/style.css" to ("style.css" to "text/css; charset=utf-8"),
            "/app.js" to ("app.js" to "text/javascript; charset=utf-8"),
            "/manifest.webmanifest" to ("manifest.webmanifest" to "application/manifest+json")
        )

        /** The same instruction the original server gave Gemini for chat. */
        private const val CHAT_SYSTEM_PROMPT =
            "You are JARVIS, a helpful, clear, concise AI assistant. " +
            "Help with learning, planning, coding, and creating app projects. " +
            "When asked to build an app, explain the files and safe setup steps. " +
            "Never claim you performed an action on the phone unless a connected tool actually did it. " +
            "Do not expose API keys or ask the user to paste secrets into chat."
    }
}
