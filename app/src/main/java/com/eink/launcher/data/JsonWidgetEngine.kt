package com.eink.launcher.data

import android.content.Context
import android.net.Uri
import android.os.Environment
import com.eink.launcher.model.DataSourceType
import com.eink.launcher.model.JsonBlock
import com.eink.launcher.model.JsonKeyValue
import com.eink.launcher.model.JsonWidgetPayload
import com.eink.launcher.model.WidgetDataState
import com.eink.launcher.model.WidgetItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

object WidgetJsonTemplates {
    val READING_ANALYTICS_SAMPLE = """
        {
          "version": 1,
          "title": "Reading",
          "streak": 6,
          "todayAmount": 35,
          "dailyGoal": 45,
          "goalUnit": "min",
          "weeklyMinutes": [20, 45, 30, 50, 40, 25, 35]
        }
    """.trimIndent()

    val SYSTEM_JSON_SAMPLE = """
        {
          "version": 1,
          "title": "ester JSON Engine",
          "subtitle": "Long-press to resize rows/cols or edit JSON",
          "blocks": [
            { "type": "header", "left": "Status", "right": "READY" },
            { "type": "row", "rowItems": [
              { "label": "Source", "value": "Inline / File / HTTP" },
              { "label": "Refresh", "value": "Manual / Push" }
            ]},
            { "type": "progress", "label": "Pipeline", "progress": 1.0, "caption": "100%" },
            { "type": "divider" },
            { "type": "list", "items": [
              "Drop .json files in Documents/ester/",
              "Broadcast com.eink.launcher.ACTION_UPDATE_WIDGET",
              "Fetch from any HTTP JSON endpoint"
            ]}
          ]
        }
    """.trimIndent()

    val HABIT_MATRIX_SAMPLE = """
        {
          "version": 1,
          "label": "Reading Goal",
          "total": 30,
          "completed": 14
        }
    """.trimIndent()

    val MINIMAL_CARD_SAMPLE = """
        {
          "version": 1,
          "title": "Daily Summary",
          "blocks": [
            { "type": "metric", "label": "Tasks Left", "value": "4", "detail": "2 due today" },
            { "type": "progress", "label": "Day Progress", "progress": 0.65, "caption": "65%" }
          ]
        }
    """.trimIndent()
}

class JsonWidgetEngine(private val context: Context? = null) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun pushedWidgetFile(widgetId: String): File {
        val baseDir = context?.filesDir ?: File(System.getProperty("java.io.tmpdir") ?: ".")
        val dir = File(baseDir, "pushed_widgets")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "${widgetId.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.json")
    }

    fun defaultExternalWidgetsDir(): File {
        val docs = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        return File(docs, "ester")
    }

    fun listAvailableStorageFiles(): List<File> {
        val dir = defaultExternalWidgetsDir()
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".json", ignoreCase = true) }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()
    }

    suspend fun loadWidgetData(widget: WidgetItem): WidgetDataState = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        when (widget.dataSourceType) {
            DataSourceType.NONE -> WidgetDataState(lastUpdatedEpochMs = now)
            DataSourceType.INLINE_JSON -> parseRawJson(widget.inlineJson, now)
            DataSourceType.BROADCAST_PUSH -> {
                val file = pushedWidgetFile(widget.id)
                if (file.exists()) {
                    parseRawJson(file.readText(), now)
                } else if (widget.inlineJson.isNotBlank()) {
                    parseRawJson(widget.inlineJson, now)
                } else {
                    WidgetDataState(
                        error = "Waiting for broadcast ACTION_UPDATE_WIDGET (widget_id=${widget.id})",
                        lastUpdatedEpochMs = now
                    )
                }
            }
            DataSourceType.LOCAL_FILE -> {
                val loc = widget.dataSourceLocation.trim()
                if (loc.isBlank()) {
                    return@withContext WidgetDataState(error = "No file path set", lastUpdatedEpochMs = now)
                }
                if (loc.startsWith("content://") && context != null) {
                    return@withContext runCatching {
                        context.contentResolver.openInputStream(Uri.parse(loc))?.use { stream ->
                            parseRawJson(readBoundedText(stream), now)
                        } ?: WidgetDataState(error = "Cannot open URI: $loc", lastUpdatedEpochMs = now)
                    }.getOrElse { err ->
                        val msg = if (err is SecurityException) {
                            "File access expired — re-pick file"
                        } else {
                            err.message ?: "Read failed"
                        }
                        WidgetDataState(error = msg, lastUpdatedEpochMs = now)
                    }
                }
                val file = resolveFilePath(loc)
                if (!file.exists() || !file.canRead()) {
                    WidgetDataState(error = "Cannot read file: ${file.absolutePath}", lastUpdatedEpochMs = now)
                } else {
                    runCatching { parseRawJson(file.readText(), now) }
                        .getOrElse { WidgetDataState(error = it.message ?: "Read failed", lastUpdatedEpochMs = now) }
                }
            }
            DataSourceType.HTTP_URL -> {
                val urlStr = widget.dataSourceLocation.trim()
                if (urlStr.isBlank()) {
                    return@withContext WidgetDataState(error = "No URL set", lastUpdatedEpochMs = now)
                }
                fetchHttpJson(urlStr, now)
            }
        }
    }

    private fun resolveFilePath(location: String): File {
        val direct = File(location)
        if (direct.isAbsolute) return direct
        val extCandidate = File(defaultExternalWidgetsDir(), location)
        val fallbackBase = context?.filesDir ?: File(System.getProperty("java.io.tmpdir") ?: ".")
        return if (extCandidate.exists()) extCandidate else File(fallbackBase, location)
    }

    private fun fetchHttpJson(urlString: String, timestamp: Long): WidgetDataState {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(urlString)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                WidgetDataState(error = "HTTP $code", lastUpdatedEpochMs = timestamp)
            } else {
                val body = readBoundedText(conn.inputStream)
                parseRawJson(body, timestamp)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WidgetDataState(error = e.message ?: "Network error", lastUpdatedEpochMs = timestamp)
        } finally {
            conn?.disconnect()
        }
    }

    private fun readBoundedText(input: InputStream, maxBytes: Int = 1_048_576): String {
        return input.use { stream ->
            val buf = ByteArray(8192)
            val out = ByteArrayOutputStream()
            var total = 0
            while (total < maxBytes) {
                val n = stream.read(buf, 0, minOf(buf.size, maxBytes - total))
                if (n <= 0) break
                out.write(buf, 0, n)
                total += n
            }
            out.toString(Charsets.UTF_8.name())
        }
    }

    fun parseRawJson(raw: String, timestamp: Long = System.currentTimeMillis()): WidgetDataState {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) {
            return WidgetDataState(rawJson = raw, error = "Empty JSON", lastUpdatedEpochMs = timestamp)
        }
        return try {
            val element = json.parseToJsonElement(trimmed)
            if (element !is JsonObject) {
                val nonObj = when (element) {
                    is JsonArray -> JsonWidgetPayload(
                        title = "JSON Array",
                        blocks = listOf(JsonBlock(type = "list", items = element.map { formatElement(it) }))
                    )
                    else -> JsonWidgetPayload(
                        blocks = listOf(JsonBlock(type = "text", text = formatElement(element)))
                    )
                }
                return WidgetDataState(payload = nonObj, rawJson = trimmed, lastUpdatedEpochMs = timestamp)
            }

            val parsed = json.decodeFromString<JsonWidgetPayload>(trimmed)
            val isSpecializedCard = parsed.progress != null ||
                parsed.total != null ||
                parsed.completed != null ||
                parsed.todayAmount != null ||
                parsed.dailyGoal != null ||
                parsed.streak != null ||
                parsed.weeklyMinutes.isNotEmpty() ||
                parsed.streakItems.isNotEmpty() ||
                !parsed.author.isNullOrBlank() ||
                !parsed.timeLeft.isNullOrBlank() ||
                !parsed.phaseName.isNullOrBlank() ||
                parsed.blocks.isNotEmpty()

            val finalPayload = if (isSpecializedCard) {
                parsed
            } else {
                val fallback = buildFallbackPayload(element)
                parsed.copy(
                    title = parsed.title ?: fallback.title,
                    blocks = fallback.blocks
                )
            }
            WidgetDataState(payload = finalPayload, rawJson = trimmed, lastUpdatedEpochMs = timestamp)
        } catch (e: Exception) {
            WidgetDataState(rawJson = raw, error = "Invalid JSON: ${e.message}", lastUpdatedEpochMs = timestamp)
        }
    }

    private fun buildFallbackPayload(obj: JsonObject): JsonWidgetPayload {
        val reserved = setOf("version", "title", "subtitle", "tapAction")
        val kvList = obj.entries
            .filter { (k, _) -> k !in reserved }
            .map { (k, v) -> JsonKeyValue(label = k, value = formatElement(v)) }
        val blocks = kvList.chunked(2).map { pair ->
            JsonBlock(type = "row", rowItems = pair)
        }
        return JsonWidgetPayload(
            title = obj["title"]?.let { formatElement(it) },
            blocks = blocks
        )
    }

    private fun formatElement(el: JsonElement): String = when (el) {
        is JsonPrimitive -> el.content
        is JsonArray -> "[${el.size} items]"
        is JsonObject -> "{${el.size} keys}"
    }
}
