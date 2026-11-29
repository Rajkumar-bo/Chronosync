package com.example.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.AiChatSession
import com.example.data.AlarmItem
import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.data.TimerItem
import com.example.data.formatDurationCompact
import com.example.data.formatTime12h
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ExportFormat(val mimeType: String, val extension: String, val label: String) {
    JSON("application/json", "json", "JSON"),
    CSV("text/csv", "csv", "CSV"),
    PDF("application/pdf", "pdf", "PDF")
}

data class ExportOptions(
    val scopeTagId: String? = null,
    val scopeLabel: String = "All Schedules",
    val includeSchedules: Boolean = true,
    val includeAlarmsAndTimers: Boolean = true,
    val includeAiHistory: Boolean = true
)

data class ExportSnapshot(
    val userDisplayName: String,
    val userEmail: String,
    val schedules: List<ScheduleItem>,
    val customTags: List<CustomTag>,
    val alarms: List<AlarmItem>,
    val timers: List<TimerItem>,
    val aiSessions: List<AiChatSession>
) {
    fun filteredSchedules(options: ExportOptions): List<ScheduleItem> {
        if (!options.includeSchedules) return emptyList()
        val scoped = if (options.scopeTagId.isNullOrBlank()) {
            schedules
        } else {
            schedules.filter { it.tagId == options.scopeTagId }
        }
        return scoped.sortedWith(compareBy<ScheduleItem>({ it.tagId }, { it.sortOrder }, { it.timeMinutes }))
    }

    fun filteredAlarms(options: ExportOptions): List<AlarmItem> {
        if (!options.includeAlarmsAndTimers) return emptyList()
        return if (options.scopeTagId.isNullOrBlank()) {
            alarms.sortedBy { it.timeMinutes }
        } else {
            alarms.filter { it.tagId.isBlank() || it.tagId == options.scopeTagId }.sortedBy { it.timeMinutes }
        }
    }

    fun filteredTimers(options: ExportOptions): List<TimerItem> {
        return if (options.includeAlarmsAndTimers) timers else emptyList()
    }

    fun filteredAiSessions(options: ExportOptions): List<AiChatSession> {
        return if (options.includeAiHistory) aiSessions else emptyList()
    }

    fun totalRecordCount(options: ExportOptions): Int {
        return filteredSchedules(options).size +
            filteredAlarms(options).size +
            filteredTimers(options).size +
            filteredAiSessions(options).size
    }
}

object ChronoExporter {

    private const val PAGE_WIDTH = 595   // A4 portrait in PostScript points (72 dpi)
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2f)
    private const val FOOTER_RESERVED = 42f

    fun buildSuggestedFileName(format: ExportFormat, scopeLabel: String): String {
        val safeScope = scopeLabel
            .replace(Regex("[^A-Za-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "Records" }
            .take(24)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "ChronoSync_${safeScope}_${stamp}.${format.extension}"
    }

    suspend fun exportToUri(
        context: Context,
        uri: Uri,
        format: ExportFormat,
        snapshot: ExportSnapshot,
        options: ExportOptions
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openOutputStream(uri)
                ?: error("Could not open selected destination file.")
            stream.use { out ->
                when (format) {
                    ExportFormat.JSON -> writeJson(out, snapshot, options)
                    ExportFormat.CSV -> writeCsv(out, snapshot, options)
                    ExportFormat.PDF -> writePdf(out, snapshot, options)
                }
            }
        }
    }

    suspend fun createShareFile(
        context: Context,
        format: ExportFormat,
        snapshot: ExportSnapshot,
        options: ExportOptions
    ): Result<Pair<Uri, Int>> = withContext(Dispatchers.IO) {
        runCatching {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            // Keep cache tidy by removing stale export files older than 24 hours
            val cutoff = System.currentTimeMillis() - 86_400_000L
            exportDir.listFiles()?.forEach { file ->
                if (file.lastModified() < cutoff) file.delete()
            }

            val fileName = buildSuggestedFileName(format, options.scopeLabel)
            val targetFile = File(exportDir, fileName)
            val recordCount = FileOutputStream(targetFile).use { out ->
                when (format) {
                    ExportFormat.JSON -> writeJson(out, snapshot, options)
                    ExportFormat.CSV -> writeCsv(out, snapshot, options)
                    ExportFormat.PDF -> writePdf(out, snapshot, options)
                }
            }
            val authority = "${context.packageName}.fileprovider"
            val shareUri = FileProvider.getUriForFile(context, authority, targetFile)
            shareUri to recordCount
        }
    }

    fun writeJson(
        outputStream: OutputStream,
        snapshot: ExportSnapshot,
        options: ExportOptions
    ): Int {
        val schedules = snapshot.filteredSchedules(options)
        val alarms = snapshot.filteredAlarms(options)
        val timers = snapshot.filteredTimers(options)
        val aiSessions = snapshot.filteredAiSessions(options)

        val referencedTagIds = schedules.map { it.tagId }.toSet()
        val tagsToExport = if (options.scopeTagId.isNullOrBlank()) {
            snapshot.customTags
        } else {
            snapshot.customTags.filter { it.id == options.scopeTagId || it.id in referencedTagIds }
        }

        val root = JSONObject().apply {
            put("app", "ChronoSync")
            put("schemaVersion", 1)
            put("exportedAtMillis", System.currentTimeMillis())
            put("exportedAt", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
            put("scope", options.scopeLabel)

            put(
                "customTags",
                JSONArray().apply {
                    tagsToExport.forEach { tag ->
                        put(
                            JSONObject().apply {
                                put("id", tag.id)
                                put("name", tag.name)
                                put("colorName", tag.colorName)
                                put("permanent", tag.permanent)
                                put("durationHours", tag.durationHours)
                                put("sortOrder", tag.sortOrder)
                            }
                        )
                    }
                }
            )

            put(
                "schedules",
                JSONArray().apply {
                    schedules.forEach { item ->
                        put(
                            JSONObject().apply {
                                put("title", item.title)
                                put("notes", item.notes)
                                put("tagId", item.tagId)
                                put("tagName", BuiltInTags.displayName(item.tagId, snapshot.customTags))
                                put("timeMinutes", item.timeMinutes)
                                put("timeFormatted", formatTime12h(item.timeMinutes))
                                put("durationMinutes", item.durationMinutes)
                                put("enabled", item.enabled)
                                put("autoAlarm", item.autoAlarm)
                                put("autoTimer", item.autoTimer)
                                put("sortOrder", item.sortOrder)
                                put("completedDate", item.completedDate)
                            }
                        )
                    }
                }
            )

            if (options.includeAlarmsAndTimers) {
                put(
                    "alarms",
                    JSONArray().apply {
                        alarms.forEach { alarm ->
                            put(
                                JSONObject().apply {
                                    put("label", alarm.label)
                                    put("timeMinutes", alarm.timeMinutes)
                                    put("timeFormatted", formatTime12h(alarm.timeMinutes))
                                    put("enabled", alarm.enabled)
                                    put("fromSchedule", alarm.fromSchedule)
                                    put("tagId", alarm.tagId)
                                    put("repeatDaily", alarm.repeatDaily)
                                }
                            )
                        }
                    }
                )
                put(
                    "timers",
                    JSONArray().apply {
                        timers.forEach { timer ->
                            put(
                                JSONObject().apply {
                                    put("label", timer.label)
                                    put("durationSeconds", timer.durationSeconds)
                                    put("selectedForBatch", timer.selectedForBatch)
                                    put("fromSchedule", timer.fromSchedule)
                                    put("groupName", timer.groupName)
                                }
                            )
                        }
                    }
                )
            }

            if (options.includeAiHistory) {
                put(
                    "aiSessions",
                    JSONArray().apply {
                        aiSessions.forEach { session ->
                            put(
                                JSONObject().apply {
                                    put("title", session.title)
                                    put("lastMessagePreview", session.lastMessagePreview)
                                    put("messageCount", session.messageCount)
                                }
                            )
                        }
                    }
                )
            }
        }

        val writer = BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8))
        writer.write(root.toString(2))
        writer.newLine()
        writer.flush()
        return schedules.size + alarms.size + timers.size + aiSessions.size
    }

    fun writeCsv(
        outputStream: OutputStream,
        snapshot: ExportSnapshot,
        options: ExportOptions
    ): Int {
        val writer = BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8))
        // Write UTF-8 BOM so spreadsheet software (Excel/Sheets) renders Unicode cleanly
        writer.write("\uFEFF")

        val headers = listOf(
            "Record Type",
            "Section / Tag",
            "Title",
            "Time / Schedule",
            "Duration",
            "Status",
            "Auto Alarm",
            "Auto Timer",
            "Notes / Summary",
            "Updated At"
        )
        writer.write(headers.joinToString(",") { escapeCsv(it) })
        writer.newLine()

        var rowCount = 0

        val schedules = snapshot.filteredSchedules(options)
        for (item in schedules) {
            val tagName = BuiltInTags.displayName(item.tagId, snapshot.customTags)
            val row = listOf(
                "Scheduled Event",
                tagName,
                item.title,
                formatTime12h(item.timeMinutes),
                "${item.durationMinutes} min",
                if (item.isCompletedToday()) "Completed Today" else if (item.enabled) "Active" else "Disabled",
                if (item.autoAlarm) "Yes" else "No",
                if (item.autoTimer) "Yes" else "No",
                item.notes,
                formatTimestamp(item.updatedAt ?: item.createdAt)
            )
            writer.write(row.joinToString(",") { escapeCsv(it) })
            writer.newLine()
            rowCount++
        }

        val alarms = snapshot.filteredAlarms(options)
        for (alarm in alarms) {
            val tagName = if (alarm.tagId.isBlank()) "General" else BuiltInTags.displayName(alarm.tagId, snapshot.customTags)
            val row = listOf(
                "Alarm History",
                tagName,
                alarm.label,
                formatTime12h(alarm.timeMinutes),
                if (alarm.repeatDaily) "Daily" else "One-time",
                if (alarm.enabled) "Armed" else "Off",
                if (alarm.fromSchedule) "From Schedule" else "Manual",
                "-",
                if (alarm.fromSchedule) "Linked to scheduled event" else "Manual alarm",
                formatTimestamp(alarm.updatedAt ?: alarm.createdAt)
            )
            writer.write(row.joinToString(",") { escapeCsv(it) })
            writer.newLine()
            rowCount++
        }

        val timers = snapshot.filteredTimers(options)
        for (timer in timers) {
            val row = listOf(
                "Timer History",
                timer.groupName.ifBlank { "Multi-Timer" },
                timer.label,
                "-",
                formatDurationCompact(timer.durationSeconds),
                if (timer.selectedForBatch) "1-Click Ready" else "Saved",
                "-",
                if (timer.fromSchedule) "From Schedule" else "Manual",
                if (timer.selectedForBatch) "Selected for simultaneous multi-timer run" else "Standalone saved timer",
                formatTimestamp(timer.updatedAt ?: timer.createdAt)
            )
            writer.write(row.joinToString(",") { escapeCsv(it) })
            writer.newLine()
            rowCount++
        }

        val aiSessions = snapshot.filteredAiSessions(options)
        for (session in aiSessions) {
            val row = listOf(
                "AI Customization Log",
                "AI Studio",
                session.title,
                formatTimestamp(session.updatedAt ?: session.createdAt),
                "${session.messageCount} msgs",
                "Synced",
                "-",
                "-",
                session.lastMessagePreview,
                formatTimestamp(session.updatedAt ?: session.createdAt)
            )
            writer.write(row.joinToString(",") { escapeCsv(it) })
            writer.newLine()
            rowCount++
        }

        writer.flush()
        return rowCount
    }

    fun writePdf(
        outputStream: OutputStream,
        snapshot: ExportSnapshot,
        options: ExportOptions
    ): Int {
        val document = PdfDocument()
        val schedules = snapshot.filteredSchedules(options)
        val alarms = snapshot.filteredAlarms(options)
        val timers = snapshot.filteredTimers(options)
        val aiSessions = snapshot.filteredAiSessions(options)
        val totalRecords = schedules.size + alarms.size + timers.size + aiSessions.size

        val exportedAt = SimpleDateFormat("MMM dd, yyyy • hh:mm a", Locale.US).format(Date())

        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(24, 34, 68) }
        val accentChipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(59, 130, 246) }
        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(245, 247, 252) }
        val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(214, 222, 238)
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 226, 238)
            strokeWidth = 0.8f
        }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(210, 224, 255)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val sectionTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(24, 34, 68)
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val itemTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 24, 42)
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(37, 99, 235)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(66, 77, 102)
            textSize = 9.2f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.2f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(122, 134, 158)
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        var pageNumber = 0
        var currentPage: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var cursorY = MARGIN

        fun finishCurrentPage() {
            val p = currentPage ?: return
            val c = canvas ?: return
            val footerY = PAGE_HEIGHT - 20f
            c.drawLine(MARGIN, footerY - 12f, PAGE_WIDTH - MARGIN, footerY - 12f, dividerPaint)
            c.drawText("ChronoSync External Record Export • $exportedAt", MARGIN, footerY, footerPaint)
            val pageText = "Page $pageNumber"
            c.drawText(pageText, PAGE_WIDTH - MARGIN - footerPaint.measureText(pageText), footerY, footerPaint)
            document.finishPage(p)
            currentPage = null
            canvas = null
        }

        fun startNewPage() {
            finishCurrentPage()
            pageNumber++
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            currentPage = document.startPage(pageInfo)
            canvas = currentPage!!.canvas
            cursorY = MARGIN
        }

        fun ensureSpace(requiredHeight: Float) {
            if (canvas == null || cursorY + requiredHeight > PAGE_HEIGHT - FOOTER_RESERVED) {
                startNewPage()
            }
        }

        fun drawSectionHeading(title: String, count: Int) {
            ensureSpace(34f)
            val c = canvas!!
            cursorY += 8f
            c.drawText("$title ($count)", MARGIN, cursorY + 12f, sectionTitlePaint)
            cursorY += 18f
            c.drawLine(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY, dividerPaint)
            cursorY += 10f
        }

        // Start Page 1 + Hero Header
        startNewPage()
        val firstCanvas = canvas!!
        val headerRect = RectF(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + 86f)
        firstCanvas.drawRoundRect(headerRect, 14f, 14f, headerBgPaint)
        firstCanvas.drawText("ChronoSync — Schedule & Task History", MARGIN + 16f, cursorY + 28f, titlePaint)

        val ownerLine = buildString {
            if (snapshot.userDisplayName.isNotBlank()) append(snapshot.userDisplayName)
            if (snapshot.userEmail.isNotBlank()) {
                if (isNotEmpty()) append(" • ")
                append(snapshot.userEmail)
            }
            if (isEmpty()) append("ChronoSync Account")
        }
        firstCanvas.drawText(ownerLine, MARGIN + 16f, cursorY + 46f, subtitlePaint)
        firstCanvas.drawText(
            "Scope: ${options.scopeLabel}   |   Exported: $exportedAt",
            MARGIN + 16f,
            cursorY + 62f,
            subtitlePaint
        )

        val summaryLine = "Events: ${schedules.size} (${schedules.count { it.enabled }} active)   •   " +
            "Alarms: ${alarms.size}   •   Timers: ${timers.size}   •   AI Logs: ${aiSessions.size}"
        firstCanvas.drawText(summaryLine, MARGIN + 16f, cursorY + 76f, subtitlePaint)
        cursorY += 102f

        if (totalRecords == 0) {
            ensureSpace(44f)
            canvas!!.drawText("No records matched your selected export filters.", MARGIN, cursorY + 16f, bodyPaint)
            cursorY += 32f
        }

        // Section 1: Scheduled Events
        if (options.includeSchedules) {
            drawSectionHeading("Scheduled Events & Tasks", schedules.size)
            if (schedules.isEmpty()) {
                ensureSpace(24f)
                canvas!!.drawText("No scheduled events in this scope.", MARGIN, cursorY + 12f, bodyPaint)
                cursorY += 24f
            } else {
                for (item in schedules) {
                    val tagName = BuiltInTags.displayName(item.tagId, snapshot.customTags)
                    val noteLines = if (item.notes.isNotBlank()) {
                        wrapText(item.notes, bodyPaint, CONTENT_WIDTH - 24f).take(4)
                    } else emptyList()
                    val cardHeight = 48f + (noteLines.size * 12.5f)
                    ensureSpace(cardHeight + 8f)

                    val c = canvas!!
                    val cardRect = RectF(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + cardHeight)
                    c.drawRoundRect(cardRect, 8f, 8f, cardBgPaint)
                    c.drawRoundRect(cardRect, 8f, 8f, cardBorderPaint)

                    // Time & Duration
                    val timeLabel = "${formatTime12h(item.timeMinutes)}  (${item.durationMinutes}m)"
                    c.drawText(timeLabel, MARGIN + 12f, cursorY + 17f, monoPaint)

                    // Tag Pill on right
                    val pillText = "${tagName.uppercase(Locale.US)} • ${if (item.enabled) "ACTIVE" else "OFF"}"
                    val pillWidth = badgeTextPaint.measureText(pillText) + 14f
                    val pillRect = RectF(
                        PAGE_WIDTH - MARGIN - pillWidth - 10f,
                        cursorY + 6f,
                        PAGE_WIDTH - MARGIN - 10f,
                        cursorY + 20f
                    )
                    accentChipPaint.color = if (item.enabled) Color.rgb(37, 99, 235) else Color.rgb(120, 130, 150)
                    c.drawRoundRect(pillRect, 6f, 6f, accentChipPaint)
                    c.drawText(pillText, pillRect.left + 7f, pillRect.top + 10f, badgeTextPaint)

                    // Title
                    val titleClipped = truncateText(item.title, itemTitlePaint, CONTENT_WIDTH - 24f)
                    c.drawText(titleClipped, MARGIN + 12f, cursorY + 32f, itemTitlePaint)

                    // Flags line
                    val flags = buildList {
                        if (item.autoAlarm) add("Auto-Alarm")
                        if (item.autoTimer) add("Auto-Timer")
                        val updated = formatTimestamp(item.updatedAt ?: item.createdAt)
                        if (updated.isNotBlank()) add("Updated $updated")
                    }.joinToString("  •  ")
                    if (flags.isNotBlank()) {
                        c.drawText(truncateText(flags, footerPaint, CONTENT_WIDTH - 24f), MARGIN + 12f, cursorY + 43f, footerPaint)
                    }

                    var noteY = cursorY + 56f
                    for (line in noteLines) {
                        c.drawText(line, MARGIN + 12f, noteY, bodyPaint)
                        noteY += 12.5f
                    }
                    cursorY += cardHeight + 8f
                }
            }
        }

        // Section 2: Alarms & Multi-Timers History
        if (options.includeAlarmsAndTimers) {
            drawSectionHeading("Alarms & Multi-Timer History", alarms.size + timers.size)
            if (alarms.isEmpty() && timers.isEmpty()) {
                ensureSpace(24f)
                canvas!!.drawText("No saved alarms or timers.", MARGIN, cursorY + 12f, bodyPaint)
                cursorY += 24f
            } else {
                for (alarm in alarms) {
                    ensureSpace(34f)
                    val c = canvas!!
                    val rect = RectF(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + 28f)
                    c.drawRoundRect(rect, 6f, 6f, cardBgPaint)
                    c.drawRoundRect(rect, 6f, 6f, cardBorderPaint)

                    val timeTxt = formatTime12h(alarm.timeMinutes)
                    c.drawText("ALARM  $timeTxt", MARGIN + 10f, cursorY + 17f, monoPaint)
                    val details = "${alarm.label} — ${if (alarm.enabled) "Armed" else "Off"}" +
                        if (alarm.repeatDaily) " (Daily)" else " (Once)"
                    c.drawText(
                        truncateText(details, bodyPaint, CONTENT_WIDTH - 140f),
                        MARGIN + 128f,
                        cursorY + 17f,
                        bodyPaint
                    )
                    cursorY += 34f
                }

                for (timer in timers) {
                    ensureSpace(34f)
                    val c = canvas!!
                    val rect = RectF(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + 28f)
                    c.drawRoundRect(rect, 6f, 6f, cardBgPaint)
                    c.drawRoundRect(rect, 6f, 6f, cardBorderPaint)

                    val durTxt = formatDurationCompact(timer.durationSeconds)
                    c.drawText("TIMER  $durTxt", MARGIN + 10f, cursorY + 17f, monoPaint)
                    val batchText = if (timer.selectedForBatch) "1-Click Batch" else "Saved"
                    val groupSuffix = if (timer.groupName.isNotBlank()) " • ${timer.groupName}" else ""
                    val details = "${timer.label} ($batchText$groupSuffix)"
                    c.drawText(
                        truncateText(details, bodyPaint, CONTENT_WIDTH - 140f),
                        MARGIN + 128f,
                        cursorY + 17f,
                        bodyPaint
                    )
                    cursorY += 34f
                }
            }
        }

        // Section 3: AI Customization & Task History
        if (options.includeAiHistory) {
            drawSectionHeading("AI Customization History", aiSessions.size)
            if (aiSessions.isEmpty()) {
                ensureSpace(24f)
                canvas!!.drawText("No AI customization sessions recorded yet.", MARGIN, cursorY + 12f, bodyPaint)
                cursorY += 24f
            } else {
                for (session in aiSessions) {
                    val previewLines = if (session.lastMessagePreview.isNotBlank()) {
                        wrapText(session.lastMessagePreview, bodyPaint, CONTENT_WIDTH - 24f).take(3)
                    } else emptyList()
                    val cardHeight = 36f + (previewLines.size * 12.5f)
                    ensureSpace(cardHeight + 8f)

                    val c = canvas!!
                    val rect = RectF(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + cardHeight)
                    c.drawRoundRect(rect, 8f, 8f, cardBgPaint)
                    c.drawRoundRect(rect, 8f, 8f, cardBorderPaint)

                    c.drawText(
                        truncateText(session.title, itemTitlePaint, CONTENT_WIDTH - 130f),
                        MARGIN + 12f,
                        cursorY + 16f,
                        itemTitlePaint
                    )
                    val meta = "${session.messageCount} msgs • ${formatTimestamp(session.updatedAt ?: session.createdAt)}"
                    c.drawText(
                        meta,
                        PAGE_WIDTH - MARGIN - 12f - footerPaint.measureText(meta),
                        cursorY + 16f,
                        footerPaint
                    )

                    var lineY = cursorY + 31f
                    for (line in previewLines) {
                        c.drawText(line, MARGIN + 12f, lineY, bodyPaint)
                        lineY += 12.5f
                    }
                    cursorY += cardHeight + 8f
                }
            }
        }

        finishCurrentPage()
        try {
            document.writeTo(outputStream)
            outputStream.flush()
        } finally {
            document.close()
        }
        return totalRecords
    }

    private fun escapeCsv(raw: String): String {
        val cleaned = raw.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
        // Guard against spreadsheet formula injection on untrusted user strings
        val safe = if (cleaned.isNotEmpty() && cleaned[0] in charArrayOf('=', '+', '-', '@')) {
            "'$cleaned"
        } else {
            cleaned
        }
        val escaped = safe.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun formatTimestamp(ts: Timestamp?): String {
        val date = ts?.toDate() ?: return ""
        return SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.US).format(date)
    }

    private fun truncateText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "..."
        var end = text.length
        while (end > 0 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
            end--
        }
        return if (end <= 0) ellipsis else text.substring(0, end) + ellipsis
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val words = text.trim().split(Regex("\\s+"))
        if (words.isEmpty()) return emptyList()
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) {
                    lines.add(current.toString())
                }
                current = StringBuilder(truncateText(word, paint, maxWidth))
            }
        }
        if (current.isNotEmpty()) {
            lines.add(current.toString())
        }
        return lines
    }
}
