package com.jarvis.ai.gemini

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

data class ChatTurn(val role: String, val text: String) // role: "user" or "model"

sealed class GeminiResult {
    data class Success(val text: String) : GeminiResult()
    data class Failure(val message: String) : GeminiResult()
}

/** Minimal Gemini REST client using only Android's built-in HTTP and JSON classes. */
object GeminiClient {

    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/"

    private const val SYSTEM_PROMPT =
        "You are JARVIS, a calm, intelligent, professional personal AI assistant. " +
        "Give short, natural, conversational answers. Reply in the same language the user uses " +
        "(English, Hindi or Marathi). When asked for code, give complete, correct code in a fenced " +
        "block with a brief explanation. You cannot control the phone yet; if asked to perform an " +
        "action on the device, explain what you would do and ask for approval."

    suspend fun generate(apiKey: String, model: String, history: List<ChatTurn>): GeminiResult =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) {
                return@withContext GeminiResult.Failure("No Gemini API key set. Open Settings to add one.")
            }
            try {
                val contents = JSONArray()
                history.forEach { turn ->
                    contents.put(
                        JSONObject()
                            .put("role", turn.role)
                            .put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
                    )
                }

                val body = JSONObject()
                    .put(
                        "systemInstruction",
                        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT)))
                    )
                    .put("contents", contents)
                    .put(
                        "generationConfig",
                        JSONObject().put("temperature", 0.6).put("maxOutputTokens", 2048)
                    )

                val conn = (URL(BASE_URL + model.trim() + ":generateContent").openConnection()
                        as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("x-goog-api-key", apiKey.trim())
                }

                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()

                if (code !in 200..299) {
                    return@withContext GeminiResult.Failure(friendlyError(code, raw))
                }

                val text = parseText(raw)
                    ?: return@withContext GeminiResult.Failure("Gemini returned an empty response. Try rephrasing.")
                GeminiResult.Success(text)
            } catch (e: UnknownHostException) {
                GeminiResult.Failure("No internet connection.")
            } catch (e: SocketTimeoutException) {
                GeminiResult.Failure("Gemini took too long to respond. Try again.")
            } catch (e: IOException) {
                GeminiResult.Failure("Network error: ${e.message ?: "unknown"}")
            } catch (e: JSONException) {
                GeminiResult.Failure("Could not read Gemini's response.")
            }
        }

    private fun parseText(raw: String): String? {
        val root = JSONObject(raw)
        val candidates = root.optJSONArray("candidates") ?: return null
        if (candidates.length() == 0) return null
        val parts = candidates.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts") ?: return null

        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            if (part.optBoolean("thought", false)) continue // skip internal reasoning parts
            sb.append(part.optString("text"))
        }
        return sb.toString().trim().ifBlank { null }
    }

    private fun friendlyError(code: Int, raw: String): String = when (code) {
        400 -> "Gemini rejected the request. Check the model name in Settings."
        401, 403 -> "The API key was rejected. Check it in Settings."
        404 -> "Model not found. Check the model name in Settings."
        429 -> "Gemini rate limit reached. Wait a moment and try again."
        in 500..599 -> "Gemini server error. Try again shortly."
        else -> "Gemini error $code."
    }
}
