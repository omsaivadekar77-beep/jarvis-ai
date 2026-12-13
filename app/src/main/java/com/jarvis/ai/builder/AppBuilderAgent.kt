package com.jarvis.ai.builder

import com.jarvis.ai.gemini.ChatTurn
import com.jarvis.ai.gemini.GeminiClient
import com.jarvis.ai.gemini.GeminiResult
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

sealed interface BuildResult {
    data class Success(val spec: ProjectSpec) : BuildResult
    data class Failure(val message: String) : BuildResult
}

/** Asks Gemini to plan and write projects, and to fix reported errors. Output is JSON only. */
object AppBuilderAgent {

    private const val BUILDER_SYSTEM = """
You are the app builder inside JARVIS, a personal assistant on an Android phone.
Write a complete, working project for the user's request.
Reply with JSON only, no markdown, using exactly this shape:
{"name": "short project name", "description": "one sentence", "build_instructions": "numbered steps", "files": [{"path": "index.html", "content": "full file text"}]}
Rules:
- Use relative paths only (no leading slash, no ..).
- Allowed file types: html, css, js, py, kt, java, xml, gradle, kts, json, md, txt, properties, pro.
- If the user does not name a language, build a single-page web app: index.html with CSS and JavaScript inside or in separate files. Web apps can be previewed on the phone.
- For Android apps use Kotlin with Jetpack Compose and include settings.gradle.kts, build.gradle.kts, AndroidManifest.xml and MainActivity.kt.
- Keep each file under 300 lines. Make the code correct and complete, with no placeholders.
- build_instructions must explain exactly how to run or build it on a Samsung Galaxy F13 (web: open the preview; Python: Termux with python3; Android: GitHub Actions or Android Studio).
- Never include passwords, API keys or personal data.
"""

    private const val FIX_SYSTEM = """
You are the app builder inside JARVIS. The user's project has an error. Find the cause and fix it.
Reply with JSON only, no markdown, using exactly this shape:
{"name": "", "description": "what was wrong and what changed", "build_instructions": "", "files": [{"path": "index.html", "content": "full corrected file text"}]}
Rules:
- Return the FULL content of every file you change. Do not return files that did not change.
- Use relative paths only. Allowed file types: html, css, js, py, kt, java, xml, gradle, kts, json, md, txt, properties, pro.
- Keep the app's purpose the same.
"""

    suspend fun generate(apiKey: String, model: String, request: String): BuildResult =
        call(apiKey, model, "Build this app for me: $request", BUILDER_SYSTEM)

    suspend fun fix(
        apiKey: String,
        model: String,
        project: ProjectInfo,
        files: List<Pair<String, String>>,
        errorLog: String
    ): BuildResult {
        val prompt = StringBuilder()
        prompt.append("Project: ").append(project.name).append('\n')
        prompt.append("Description: ").append(project.description).append("\n\n")
        prompt.append("Current files:\n")
        var budget = 60_000
        files.forEach { (path, content) ->
            if (budget <= 0) return@forEach
            val snippet = content.take(budget)
            budget -= snippet.length
            prompt.append("--- ").append(path).append(" ---\n").append(snippet).append("\n\n")
        }
        prompt.append("Error log:\n").append(errorLog.take(4000))
        return call(apiKey, model, prompt.toString(), FIX_SYSTEM)
    }

    private suspend fun call(apiKey: String, model: String, prompt: String, system: String): BuildResult =
        when (val r = GeminiClient.generate(
            apiKey = apiKey,
            model = model,
            history = listOf(ChatTurn("user", prompt)),
            systemPrompt = system,
            jsonMode = true,
            maxTokens = 8192
        )) {
            is GeminiResult.Failure -> BuildResult.Failure(r.message)
            is GeminiResult.Success -> parse(r.text)
        }

    private fun parse(raw: String): BuildResult = try {
        val clean = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val obj = JSONObject(clean)
        val arr: JSONArray = obj.optJSONArray("files") ?: JSONArray()
        val files = (0 until arr.length()).mapNotNull { i ->
            val f = arr.optJSONObject(i) ?: return@mapNotNull null
            val path = f.optString("path")
            if (path.isBlank()) null else path to f.optString("content")
        }
        if (files.isEmpty()) {
            BuildResult.Failure("JARVIS did not produce any files. Try describing the app in more detail.")
        } else {
            BuildResult.Success(
                ProjectSpec(
                    name = obj.optString("name").ifBlank { "app" },
                    description = obj.optString("description"),
                    buildInstructions = obj.optString("build_instructions"),
                    files = files
                )
            )
        }
    } catch (e: JSONException) {
        BuildResult.Failure("The reply was incomplete or garbled. Try a smaller app or a simpler request.")
    }
}
