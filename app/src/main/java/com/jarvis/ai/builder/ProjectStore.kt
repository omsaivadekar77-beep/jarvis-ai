package com.jarvis.ai.builder

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ProjectKind(val label: String) {
    WEB("Web app (previewable)"),
    PYTHON("Python (run in Termux)"),
    ANDROID("Android (build on GitHub or Android Studio)"),
    OTHER("Other files")
}

data class ProjectInfo(
    val id: String,
    val name: String,
    val description: String,
    val buildInstructions: String,
    val kind: ProjectKind,
    val files: List<String>
)

data class ProjectSpec(
    val name: String,
    val description: String,
    val buildInstructions: String,
    val files: List<Pair<String, String>>
)

/**
 * Stores generated projects in JARVIS's private workspace only.
 * Every path is checked so a project can never write outside its own folder.
 */
class ProjectStore(context: Context) {

    private val root = File(context.filesDir, WORKSPACE_DIR).apply { mkdirs() }
    private val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }

    fun list(): List<ProjectInfo> =
        root.listFiles().orEmpty()
            .filter { it.isDirectory }
            .mapNotNull { load(it) }
            .sortedBy { it.name.lowercase() }

    fun get(id: String): ProjectInfo? = projectDir(id).takeIf { it.isDirectory }?.let { load(it) }

    /** Creates a project. Unsafe or unsupported files are skipped and reported as warnings. */
    fun create(spec: ProjectSpec): Pair<ProjectInfo, List<String>> {
        val id = slug(spec.name) + "-" + System.currentTimeMillis().toString(36)
        val dir = projectDir(id).apply { mkdirs() }
        val warnings = mutableListOf<String>()

        val written = applyFiles(id, spec.files.take(MAX_FILES))
        if (spec.files.size > MAX_FILES) warnings.add("Only the first $MAX_FILES files were kept.")
        if (written.isEmpty()) {
            dir.deleteRecursively()
            throw IllegalStateException("No valid files were generated.")
        }
        spec.files.map { it.first }
            .filter { it !in written && !isAllowedPath(it) }
            .forEach { warnings.add("Skipped unsupported file: $it") }

        File(dir, META_FILE).writeText(
            JSONObject()
                .put("name", spec.name)
                .put("description", spec.description)
                .put("build_instructions", spec.buildInstructions)
                .toString(2)
        )
        return (load(dir) ?: throw IllegalStateException("Project could not be read back.")) to warnings
    }

    /** Writes validated files into an existing project. Returns the paths actually written. */
    fun applyFiles(id: String, files: List<Pair<String, String>>): List<String> {
        val written = mutableListOf<String>()
        files.take(MAX_FILES).forEach { (rawPath, content) ->
            val path = rawPath.trim().removePrefix("./")
            if (!isAllowedPath(path)) return@forEach
            val target = safeFile(id, path) ?: return@forEach
            target.parentFile?.mkdirs()
            target.writeText(content.take(MAX_CHARS))
            written.add(path)
        }
        return written
    }

    fun readFile(id: String, path: String): String? {
        val file = safeFile(id, path) ?: return null
        return if (file.isFile) file.readText().take(MAX_CHARS) else null
    }

    fun writeFile(id: String, path: String, content: String): Boolean {
        if (!isAllowedPath(path)) return false
        val file = safeFile(id, path) ?: return false
        return try {
            file.writeText(content.take(MAX_CHARS))
            true
        } catch (e: java.io.IOException) {
            false
        }
    }

    /** Absolute path of a file inside a project, or null if the path is unsafe. */
    fun safeFile(id: String, path: String): File? {
        if (path.isBlank() || path.startsWith("/") || path.contains("..") || path.contains("\\")) return null
        val base = projectDir(id).canonicalFile
        val file = File(base, path).canonicalFile
        return if (file.path.startsWith(base.path + File.separator)) file else null
    }

    fun exportZip(id: String): File {
        val dir = projectDir(id)
        val out = File(exportDir, "$id.zip")
        ZipOutputStream(out.outputStream().buffered()).use { zip ->
            listFiles(dir).forEach { path ->
                zip.putNextEntry(ZipEntry(path))
                File(dir, path).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return out
    }

    private fun projectDir(id: String): File = File(root, id)

    private fun load(dir: File): ProjectInfo? {
        val meta = File(dir, META_FILE)
        if (!meta.isFile) return null
        return try {
            val json = JSONObject(meta.readText())
            val files = listFiles(dir)
            ProjectInfo(
                id = dir.name,
                name = json.optString("name", dir.name),
                description = json.optString("description"),
                buildInstructions = json.optString("build_instructions"),
                kind = detectKind(files),
                files = files
            )
        } catch (e: org.json.JSONException) {
            null
        }
    }

    private fun listFiles(dir: File): List<String> =
        dir.walkTopDown()
            .filter { it.isFile && it.name != META_FILE }
            .map { it.relativeTo(dir).invariantSeparatorsPath }
            .sorted()
            .toList()

    private fun detectKind(files: List<String>): ProjectKind = when {
        files.contains("index.html") -> ProjectKind.WEB
        files.any { it.endsWith(".py") } -> ProjectKind.PYTHON
        files.any { it.endsWith(".kt") || it.endsWith(".kts") } -> ProjectKind.ANDROID
        else -> ProjectKind.OTHER
    }

    private fun isAllowedPath(path: String): Boolean =
        path.isNotBlank() &&
                !path.startsWith("/") &&
                !path.contains("..") &&
                !path.contains("\\") &&
                path != META_FILE &&
                path.substringAfterLast('.', "").lowercase() in ALLOWED_EXTENSIONS

    private fun slug(name: String): String =
        name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(24).ifEmpty { "project" }

    companion object {
        const val META_FILE = "jarvis-project.json"
        private const val WORKSPACE_DIR = "workspace"
        private const val MAX_FILES = 40
        private const val MAX_CHARS = 200_000
        private val ALLOWED_EXTENSIONS = setOf(
            "html", "css", "js", "py", "kt", "java", "xml", "gradle", "kts",
            "json", "md", "txt", "properties", "pro"
        )
    }
}
