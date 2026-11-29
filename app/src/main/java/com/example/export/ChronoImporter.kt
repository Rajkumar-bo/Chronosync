package com.example.export

import android.content.Context
import android.net.Uri
import com.example.data.BuiltInTags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.Locale

data class ImportedTagSpec(
    val sourceId: String = "",
    val name: String,
    val colorName: String = "Magenta",
    val permanent: Boolean = true,
    val durationHours: Long = 0L
)

data class ImportedScheduleSpec(
    val title: String,
    val notes: String = "",
    val tagIdOrName: String = BuiltInTags.COLLEGE,
    val timeMinutes: Long = 540L,
    val durationMinutes: Long = 45L,
    val enabled: Boolean = true,
    val autoAlarm: Boolean = true,
    val autoTimer: Boolean = false
)

data class ImportedAlarmSpec(
    val label: String,
    val timeMinutes: Long,
    val enabled: Boolean = true,
    val repeatDaily: Boolean = true
)

data class ImportedTimerSpec(
    val label: String,
    val durationSeconds: Long,
    val selectedForBatch: Boolean = true,
    val groupName: String = ""
)

data class ImportedScheduleBundle(
    val formatLabel: String,
    val customTags: List<ImportedTagSpec> = emptyList(),
    val schedules: List<ImportedScheduleSpec> = emptyList(),
    val alarms: List<ImportedAlarmSpec> = emptyList(),
    val timers: List<ImportedTimerSpec> = emptyList()
) {
    val totalRecords: Int
        get() = schedules.size + alarms.size + timers.size
}

/**
 * Parses locally exported JSON or CSV files from a Storage Access Framework URI into
 * validated [ImportedScheduleBundle] records without requiring storage permissions.
 */
object ChronoImporter {

    private const val MAX_IMPORT_CHARS = 5_000_000 // 5 MB safety limit

    suspend fun importFromUri(context: Context, uri: Uri): Result<ImportedScheduleBundle> =
        withContext(Dispatchers.IO) {
            runCatching {
                val stream = context.contentResolver.openInputStream(uri)
                    ?: error("Could not open the selected file.")
                val rawText = stream.use { input ->
                    val reader = BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8))
                    val sb = StringBuilder()
                    val buffer = CharArray(8192)
                    var total = 0
                    while (true) {
                        val read = reader.read(buffer)
                        if (read <= 0) break
                        total += read
                        require(total <= MAX_IMPORT_CHARS) {
                            "File is too large to import (max 5 MB)."
                        }
                        sb.append(buffer, 0, read)
                    }
                    sb.toString()
                }
                parseRawContent(rawText)
            }
        }

    fun parseRawContent(rawText: String): ImportedScheduleBundle {
        val cleaned = rawText.removePrefix("\uFEFF").trim()
        require(cleaned.isNotEmpty()) { "The selected file is empty." }

        val bundle = if (cleaned.startsWith("{") || cleaned.startsWith("[")) {
            parseJson(cleaned)
        } else {
            parseCsv(cleaned)
        }

        require(bundle.totalRecords > 0 || bundle.customTags.isNotEmpty()) {
            "No valid schedule items, alarms, or timers were found in this ${bundle.formatLabel} file."
        }
        return bundle
    }

    private fun parseJson(text: String): ImportedScheduleBundle {
        val customTags = mutableListOf<ImportedTagSpec>()
        val schedules = mutableListOf<ImportedScheduleSpec>()
        val alarms = mutableListOf<ImportedAlarmSpec>()
        val timers = mutableListOf<ImportedTimerSpec>()

        if (text.startsWith("[")) {
            val arr = JSONArray(text)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                parseScheduleJsonObject(obj)?.let(schedules::add)
            }
            return ImportedScheduleBundle(
                formatLabel = "JSON",
                schedules = schedules
            )
        }

        val root = JSONObject(text)

        root.optJSONArray("customTags")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name").trim().take(50)
                if (name.isNotEmpty()) {
                    customTags.add(
                        ImportedTagSpec(
                            sourceId = o.optString("id").trim(),
                            name = name,
                            colorName = o.optString("colorName", "Magenta").trim().take(40).ifEmpty { "Magenta" },
                            permanent = o.optBoolean("permanent", true),
                            durationHours = o.optLong("durationHours", 0L).coerceIn(0L, 87600L)
                        )
                    )
                }
            }
        }

        val scheduleArr = root.optJSONArray("schedules") ?: root.optJSONArray("events")
        scheduleArr?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                parseScheduleJsonObject(obj)?.let(schedules::add)
            }
        }

        root.optJSONArray("alarms")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val label = o.optString("label", o.optString("title")).trim().take(120)
                if (label.isEmpty()) continue
                val timeMin = extractTimeMinutesFromJson(o)
                alarms.add(
                    ImportedAlarmSpec(
                        label = label,
                        timeMinutes = timeMin,
                        enabled = o.optBoolean("enabled", true),
                        repeatDaily = o.optBoolean("repeatDaily", true)
                    )
                )
            }
        }

        root.optJSONArray("timers")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val label = o.optString("label", o.optString("title")).trim().take(120)
                if (label.isEmpty()) continue
                val secs = when {
                    o.has("durationSeconds") -> o.optLong("durationSeconds", 1500L)
                    o.has("durationMinutes") -> o.optLong("durationMinutes", 25L) * 60L
                    else -> parseDurationSeconds(o.optString("duration"), defaultSeconds = 1500L)
                }.coerceIn(1L, 86400L)
                timers.add(
                    ImportedTimerSpec(
                        label = label,
                        durationSeconds = secs,
                        selectedForBatch = o.optBoolean("selectedForBatch", true),
                        groupName = o.optString("groupName", "").trim().take(60)
                    )
                )
            }
        }

        return ImportedScheduleBundle(
            formatLabel = "JSON",
            customTags = customTags,
            schedules = schedules,
            alarms = alarms,
            timers = timers
        )
    }

    private fun parseScheduleJsonObject(o: JSONObject): ImportedScheduleSpec? {
        val title = o.optString("title", o.optString("name")).trim().take(120)
        if (title.isEmpty()) return null
        val notes = o.optString("notes", o.optString("description")).trim().take(1000)
        val tagName = o.optString("tagName").trim()
        val tagId = o.optString("tagId", o.optString("tag", o.optString("section"))).trim()
        val tagRef = when {
            tagId.isNotEmpty() && BuiltInTags.isBuiltIn(tagId.lowercase(Locale.US)) -> tagId.lowercase(Locale.US)
            tagName.isNotEmpty() -> tagName
            tagId.isNotEmpty() -> tagId
            else -> BuiltInTags.COLLEGE
        }
        val timeMin = extractTimeMinutesFromJson(o)
        val durMin = when {
            o.has("durationMinutes") -> o.optLong("durationMinutes", 45L)
            o.has("duration") -> parseDurationMinutes(o.optString("duration"), defaultMinutes = 45L)
            else -> 45L
        }.coerceIn(1L, 1440L)

        return ImportedScheduleSpec(
            title = title,
            notes = notes,
            tagIdOrName = tagRef,
            timeMinutes = timeMin,
            durationMinutes = durMin,
            enabled = o.optBoolean("enabled", true),
            autoAlarm = o.optBoolean("autoAlarm", true),
            autoTimer = o.optBoolean("autoTimer", false)
        )
    }

    private fun extractTimeMinutesFromJson(o: JSONObject): Long {
        if (o.has("timeMinutes")) {
            val v = o.optLong("timeMinutes", -1L)
            if (v in 0L..1439L) return v
        }
        val formatted = o.optString("timeFormatted", o.optString("time", ""))
        return parseTimeMinutes(formatted, defaultMinutes = 540L)
    }

    private fun parseCsv(text: String): ImportedScheduleBundle {
        val rows = parseCsvRows(text)
        require(rows.size >= 2) { "CSV file must contain a header row and at least one record." }

        val headerIndex = rows.first().mapIndexed { idx, col ->
            normalizeHeader(col) to idx
        }.toMap()

        fun findCol(vararg candidates: String): Int {
            for (c in candidates) {
                headerIndex[c]?.let { return it }
            }
            for ((name, idx) in headerIndex) {
                if (candidates.any { name.contains(it) }) return idx
            }
            return -1
        }

        val typeCol = findCol("recordtype", "type")
        val tagCol = findCol("sectiontag", "tag", "section", "category")
        val titleCol = findCol("title", "name", "event", "label", "task")
        val timeCol = findCol("timeschedule", "time", "start")
        val durationCol = findCol("duration", "length", "minutes")
        val statusCol = findCol("status", "enabled", "state")
        val autoAlarmCol = findCol("autoalarm", "alarm")
        val autoTimerCol = findCol("autotimer", "timer")
        val notesCol = findCol("notessummary", "notes", "description", "details")

        require(titleCol >= 0) {
            "CSV header must include a Title (or Name / Event) column."
        }

        val schedules = mutableListOf<ImportedScheduleSpec>()
        val alarms = mutableListOf<ImportedAlarmSpec>()
        val timers = mutableListOf<ImportedTimerSpec>()

        fun cell(row: List<String>, col: Int): String {
            if (col < 0 || col >= row.size) return ""
            return unguardCsvFormula(row[col].trim())
        }

        for (r in 1 until rows.size) {
            val row = rows[r]
            if (row.all { it.isBlank() }) continue

            val recordType = cell(row, typeCol).lowercase(Locale.US)
            val title = cell(row, titleCol).take(120)
            if (title.isBlank()) continue

            when {
                recordType.contains("ai") -> continue // Skip AI summary log rows
                recordType.contains("alarm") -> {
                    val timeMin = parseTimeMinutes(cell(row, timeCol), defaultMinutes = 480L)
                    val status = cell(row, statusCol).lowercase(Locale.US)
                    val enabled = status != "off" && status != "disabled" && status != "false"
                    val repeatText = cell(row, durationCol).lowercase(Locale.US)
                    val repeatDaily = !repeatText.contains("one")
                    alarms.add(
                        ImportedAlarmSpec(
                            label = title,
                            timeMinutes = timeMin,
                            enabled = enabled,
                            repeatDaily = repeatDaily
                        )
                    )
                }
                recordType.contains("timer") -> {
                    val secs = parseDurationSeconds(cell(row, durationCol), defaultSeconds = 1500L)
                    val status = cell(row, statusCol).lowercase(Locale.US)
                    val selectedForBatch = status.contains("1-click") || status.contains("batch") || status == "true"
                    val group = cell(row, tagCol).take(60)
                    timers.add(
                        ImportedTimerSpec(
                            label = title,
                            durationSeconds = secs,
                            selectedForBatch = selectedForBatch,
                            groupName = if (group.equals("Multi-Timer", ignoreCase = true)) "" else group
                        )
                    )
                }
                else -> {
                    val tagRaw = cell(row, tagCol).ifBlank { BuiltInTags.COLLEGE }
                    val timeMin = parseTimeMinutes(cell(row, timeCol), defaultMinutes = 540L)
                    val durMin = parseDurationMinutes(cell(row, durationCol), defaultMinutes = 45L)
                    val status = cell(row, statusCol).lowercase(Locale.US)
                    val enabled = status != "disabled" && status != "off" && status != "false" && status != "no"
                    val autoAlarm = parseBooleanCell(cell(row, autoAlarmCol), default = true)
                    val autoTimer = parseBooleanCell(cell(row, autoTimerCol), default = false)
                    val notes = cell(row, notesCol).take(1000)

                    schedules.add(
                        ImportedScheduleSpec(
                            title = title,
                            notes = notes,
                            tagIdOrName = tagRaw,
                            timeMinutes = timeMin,
                            durationMinutes = durMin,
                            enabled = enabled,
                            autoAlarm = autoAlarm,
                            autoTimer = autoTimer
                        )
                    )
                }
            }
        }

        return ImportedScheduleBundle(
            formatLabel = "CSV",
            schedules = schedules,
            alarms = alarms,
            timers = timers
        )
    }

    private fun parseCsvRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = text.length

        while (i < len) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < len && text[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < len && text[i + 1] == '\n') i++
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow)
        }
        return rows
    }

    private fun normalizeHeader(raw: String): String =
        raw.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")

    private fun unguardCsvFormula(raw: String): String {
        return if (raw.length >= 2 && raw[0] == '\'' && raw[1] in charArrayOf('=', '+', '-', '@')) {
            raw.substring(1)
        } else {
            raw
        }
    }

    private fun parseBooleanCell(raw: String, default: Boolean): Boolean {
        val v = raw.trim().lowercase(Locale.US)
        if (v.isEmpty() || v == "-") return default
        return when {
            v in setOf("yes", "true", "1", "on", "active", "enabled") -> true
            v in setOf("no", "false", "0", "off", "disabled") -> false
            else -> default
        }
    }

    fun parseTimeMinutes(raw: String, defaultMinutes: Long = 540L): Long {
        val trimmed = raw.trim().uppercase(Locale.US)
        if (trimmed.isEmpty() || trimmed == "-") return defaultMinutes

        // Pure numeric minutes (e.g. "540")
        trimmed.toLongOrNull()?.let { num ->
            if (num in 0L..1439L) return num
        }

        // 12-hour format like "09:30 AM" or "2:15PM"
        val match12 = Regex("""^(\d{1,2}):(\d{2})\s*(AM|PM)$""").find(trimmed)
        if (match12 != null) {
            val h = match12.groupValues[1].toIntOrNull() ?: return defaultMinutes
            val m = match12.groupValues[2].toIntOrNull() ?: return defaultMinutes
            val period = match12.groupValues[3]
            val hour24 = when {
                period == "AM" && h == 12 -> 0
                period == "PM" && h < 12 -> h + 12
                else -> h
            }.coerceIn(0, 23)
            return (hour24 * 60 + m.coerceIn(0, 59)).toLong()
        }

        // 24-hour format like "14:30" or "9:05"
        val match24 = Regex("""^(\d{1,2}):(\d{2})$""").find(trimmed)
        if (match24 != null) {
            val h = (match24.groupValues[1].toIntOrNull() ?: 9).coerceIn(0, 23)
            val m = (match24.groupValues[2].toIntOrNull() ?: 0).coerceIn(0, 59)
            return (h * 60 + m).toLong()
        }

        return defaultMinutes
    }

    fun parseDurationMinutes(raw: String, defaultMinutes: Long = 45L): Long {
        val trimmed = raw.trim().lowercase(Locale.US)
        if (trimmed.isEmpty() || trimmed == "-") return defaultMinutes
        trimmed.toLongOrNull()?.let { return it.coerceIn(1L, 1440L) }

        val hours = Regex("""(\d+)\s*h""").find(trimmed)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val mins = Regex("""(\d+)\s*m""").find(trimmed)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val total = hours * 60L + mins
        if (total > 0L) return total.coerceIn(1L, 1440L)

        val firstNum = Regex("""(\d+)""").find(trimmed)?.groupValues?.get(1)?.toLongOrNull()
        return (firstNum ?: defaultMinutes).coerceIn(1L, 1440L)
    }

    fun parseDurationSeconds(raw: String, defaultSeconds: Long = 1500L): Long {
        val trimmed = raw.trim().lowercase(Locale.US)
        if (trimmed.isEmpty() || trimmed == "-") return defaultSeconds
        trimmed.toLongOrNull()?.let { return it.coerceIn(1L, 86400L) }

        val hours = Regex("""(\d+)\s*h""").find(trimmed)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val mins = Regex("""(\d+)\s*m""").find(trimmed)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val secs = Regex("""(\d+)\s*s""").find(trimmed)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val total = hours * 3600L + mins * 60L + secs
        if (total > 0L) return total.coerceIn(1L, 86400L)

        val firstNum = Regex("""(\d+)""").find(trimmed)?.groupValues?.get(1)?.toLongOrNull()
        return (firstNum ?: defaultSeconds).coerceIn(1L, 86400L)
    }
}
