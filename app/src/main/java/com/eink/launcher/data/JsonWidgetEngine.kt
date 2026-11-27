package com.eink.launcher.data

import android.content.Context
import android.os.Environment
import com.eink.launcher.model.DataSourceType
import com.eink.launcher.model.JsonBlock
import com.eink.launcher.model.JsonKeyValue
import com.eink.launcher.model.JsonWidgetPayload
import com.eink.launcher.model.WidgetDataState
import com.eink.launcher.model.WidgetItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object WidgetJsonTemplates {
    val BOOK_PROGRESS_SAMPLE = """
        {
          "version": 1,
          "title": "The Psychology of Money",
          "author": "Morgan Housel",
          "status": "Read: 5% · <1 min",
          "progress": 0.05,
          "coverText": "The\nPsychology\nof\nMoney",
          "tapAction": {
            "type": "launch_app",
            "packageName": "com.onyx.kreader"
          }
        }
    """.trimIndent()

    val SYSTEM_JSON_SAMPLE = """
        {
          "version": 1,
          "title": "JSON Widget Engine",
          "subtitle": "Long-press to resize rows/cols or edit JSON",
          "blocks": [
            { "type": "header", "left": "Status", "right": "READY" },
            { "type": "row", "rowItems": [
              { "label": "Source", "value": "Inline / File / HTTP" },
              { "label": "Refresh", "value": "Manual / Periodic" }
            ]},
            { "type": "progress", "label": "Pipeline", "progress": 1.0, "caption": "100%" },
            { "type": "divider" },
            { "type": "list", "items": [
              "Drop .json files in Documents/EInkLauncher/",
              "Or broadcast com.eink.launcher.ACTION_UPDATE_WIDGET",
              "Or fetch from any HTTP JSON endpoint"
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
        return File(docs, "EInkLauncher")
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
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                WidgetDataState(error = "HTTP $code", lastUpdatedEpochMs = timestamp)
            } else {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                parseRawJson(body, timestamp)
            }
        } catch (e: Exception) {
            WidgetDataState(error = e.message ?: "Network error", lastUpdatedEpochMs = timestamp)
        } finally {
            conn?.disconnect()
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
            val isSpecializedCard = !parsed.author.isNullOrBlank() ||
                parsed.progress != null ||
                parsed.total != null ||
                parsed.completed != null ||
                !parsed.phaseName.isNullOrBlank() ||
                parsed.blocks.isNotEmpty()

            val finalPayload = if (isSpecializedCard) {
                parsed
            } else {
                // Arbitrary JSON object (e.g. {"cpu":"18%","status":"ok"}): map keys into row blocks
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
