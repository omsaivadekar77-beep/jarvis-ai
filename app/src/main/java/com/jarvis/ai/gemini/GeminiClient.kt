package com.jarvis.ai.gemini

import com.jarvis.ai.data.SettingsRepository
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

    val DEFAULT_SYSTEM_PROMPT =
        "You are JARVIS, a calm, intelligent, professional personal AI assistant. " +
        "Give short, natural, conversational answers. Reply in the same language the user uses " +
        "(English, Hindi or Marathi). When asked for code, give complete, correct code in a fenced " +
        "block with a brief explanation. You cannot control the phone yet; if asked to perform an " +
        "action on the device, explain what you would do and ask for approval. " +
        "You were created by ${com.jarvis.ai.JarvisProfile.OWNER_NAME}, who built you as his personal assistant."

    suspend fun generate(
        apiKey: String,
        model: String,
        history: List<ChatTurn>,
        systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
        jsonMode: Boolean = false,
        maxTokens: Int = 2048
    ): GeminiResult = withContext(Dispatchers.IO) {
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

            val genConfig = JSONObject()
                .put("temperature", if (jsonMode) 0.4 else 0.6)
                .put("maxOutputTokens", maxTokens)
            if (jsonMode) genConfig.put("responseMimeType", "application/json")

            val body = JSONObject()
                .put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                )
                .put("contents", contents)
                .put("generationConfig", genConfig)

            val conn = (URL(BASE_URL + SettingsRepository.DEFAULT_MODEL + ":generateContent").openConnection()
                    as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 90_000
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
                return@withContext GeminiResult.Failure(friendlyError(code, SettingsRepository.DEFAULT_MODEL, raw))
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
            if (part.optBoolean("thought", false)) continue
            sb.append(part.optString("text"))
        }
        return sb.toString().trim().ifBlank { null }
    }

    /** Names the model that was actually sent, so a wrong model is never hidden behind a generic message. */
    private fun friendlyError(code: Int, model: String, raw: String): String {
        val detail = try {
            JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty().take(160)
        } catch (e: JSONException) {
            ""
        }
        return when (code) {
            400 -> "Gemini rejected the request for model $model. $detail".trim()
            401, 403 -> "The Gemini API key was rejected. Check that it is correct and enabled. $detail".trim()
            404 -> "Model \"$model\" was not found for this API key. $detail".trim()
            429 -> "Gemini rate limit reached for $model. Wait a moment and try again."
            in 500..599 -> "Gemini server error ($code). Try again shortly."
            else -> "Gemini error $code for model $model. $detail".trim()
        }
    }
}
