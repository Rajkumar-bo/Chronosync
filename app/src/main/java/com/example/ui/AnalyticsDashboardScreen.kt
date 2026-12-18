package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.analytics.AnalyticsDashboardSnapshot
import com.example.analytics.AnalyticsEngine
import com.example.analytics.AttendanceHealthBand
import com.example.analytics.DailyAnalyticsRecord
import com.example.analytics.DailyTrendPoint
import com.example.analytics.StudyCategorySlice
import com.example.analytics.SubjectAttendanceStat
import com.example.analytics.TagAttendanceStat
import com.example.analytics.TimeOfDayBucket
import com.example.data.ActiveTimerRun
import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.data.UiState
import com.example.data.formatTime12h
import com.example.data.todayDateKey
import com.example.ui.theme.DefaultTertiary
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSectionColors
import com.example.ui.theme.NamedColorPalette
import com.example.ui.theme.SuccessGreen
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun AnalyticsDashboardScreen(
    schedulesState: UiState<List<ScheduleItem>>,
    customTagsState: UiState<List<CustomTag>>,
    activeTimers: List<ActiveTimerRun>,
    historyByDate: Map<String, DailyAnalyticsRecord>,
    darkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onToggleScheduleCompletedToday: (ScheduleItem) -> Unit,
    onGoToSchedules: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sectionColors = LocalSectionColors.current
    val accentColor = sectionColors.college
    val haptics = rememberChronoHaptics()

    val schedules = (schedulesState as? UiState.Success)?.data.orEmpty()
    val customTags = (customTagsState as? UiState.Success)?.data.orEmpty()
    val todayKey = remember { todayDateKey() }

    var selectedFilterTagId by rememberSaveable { mutableStateOf<String?>(null) }
    var highlightedSliceTagId by remember { mutableStateOf<String?>(null) }

    val snapshot = remember(schedules, customTags, activeTimers, historyByDate, todayKey, selectedFilterTagId) {
        AnalyticsEngine.computeSnapshot(
            schedules = schedules,
            customTags = customTags,
            activeTimers = activeTimers,
            historyByDate = historyByDate,
            todayKey = todayKey,
            filterTagId = selectedFilterTagId
        )
    }

    val availableTagFilters = remember(schedules, customTags) {
        val base = linkedMapOf<String, String>(
            BuiltInTags.COLLEGE to BuiltInTags.displayName(BuiltInTags.COLLEGE, customTags),
            BuiltInTags.VACATION to BuiltInTags.displayName(BuiltInTags.VACATION, customTags),
            BuiltInTags.CALL_LIST to BuiltInTags.displayName(BuiltInTags.CALL_LIST, customTags)
        )
        customTags.forEach { tag -> base[tag.id] = tag.name }
        schedules.forEach { item ->
            val id = item.tagId.ifBlank { BuiltInTags.COLLEGE }
            if (!base.containsKey(id)) {
                base[id] = BuiltInTags.displayName(id, customTags)
            }
        }
        base.entries.map { it.key to it.value }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("analytics_dashboard_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 148.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "analytics_hero") {
                AnalyticsHeroHeader(
                    snapshot = snapshot,
                    accentColor = accentColor,
                    darkTheme = darkTheme,
                    onToggleTheme = onToggleTheme
                )
            }

            item(key = "analytics_filter_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectedFilterTagId == null,
                        onClick = {
                            haptics.tick()
                            selectedFilterTagId = null
                            highlightedSliceTagId = null
                        },
                        label = { Text("All Tags") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentColor.copy(alpha = 0.22f),
                            selectedLabelColor = accentColor
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("analytics_filter_all")
                    )
                    availableTagFilters.forEach { (tagId, label) ->
                        val chipColor = resolveDashboardColor(tagId, customTags, sectionColors)
                        val isSelected = selectedFilterTagId == tagId
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                haptics.tick()
                                selectedFilterTagId = if (isSelected) null else tagId
                                highlightedSliceTagId = null
                            },
                            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = chipColor.copy(alpha = 0.22f),
                                selectedLabelColor = chipColor
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("analytics_filter_$tagId")
                        )
                    }
                }
            }

            if (schedulesState is UiState.Loading) {
                item(key = "analytics_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = accentColor)
                    }
                }
            } else if (schedules.isEmpty()) {
                item(key = "analytics_empty") {
                    AnalyticsEmptyCard(
                        accentColor = accentColor,
                        onGoToSchedules = onGoToSchedules
                    )
                }
            } else {
                item(key = "analytics_kpi_row") {
                    AnalyticsKpiRow(
                        snapshot = snapshot,
                        accentColor = accentColor
                    )
                }

                item(key = "analytics_attendance_section") {
                    AttendanceOverviewCard(
                        snapshot = snapshot,
                        customTags = customTags,
                        accentColor = accentColor
                    )
                }

                item(key = "analytics_study_donut") {
                    StudyDistributionDonutCard(
                        slices = snapshot.categoryDistribution,
                        totalPlannedMinutes = snapshot.totalPlannedMinutesToday,
                        completedMinutes = snapshot.completedStudyMinutesToday,
                        highlightedTagId = highlightedSliceTagId,
                        onHighlightTag = { tagId ->
                            haptics.tick()
                            highlightedSliceTagId = if (highlightedSliceTagId == tagId) null else tagId
                        },
                        customTags = customTags,
                        accentColor = accentColor
                    )
                }

                item(key = "analytics_time_of_day") {
                    TimeOfDayDistributionCard(
                        buckets = snapshot.timeOfDayDistribution,
                        accentColor = accentColor
                    )
                }

                item(key = "analytics_seven_day_trend") {
                    SevenDayAttendanceTrendCard(
                        points = snapshot.sevenDayTrend,
                        accentColor = accentColor
                    )
                }

                item(key = "analytics_subject_checklist") {
                    TodayAttendanceChecklistCard(
                        subjects = snapshot.subjectAttendance,
                        customTags = customTags,
                        accentColor = accentColor,
                        onToggleAttended = { item ->
                            haptics.confirm()
                            onToggleScheduleCompletedToday(item)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AnalyticsHeroHeader(
    snapshot: AnalyticsDashboardSnapshot,
    accentColor: Color,
    darkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit
) {
    val onAccent = NamedColorPalette.onColorFor(accentColor)
    val statusColor = healthColorFor(snapshot.overallHealthBand, accentColor)
    val statusText = when (snapshot.overallHealthBand) {
        AttendanceHealthBand.HEALTHY -> "On Track (≥75%)"
        AttendanceHealthBand.CAUTION -> "Near Target (60–74%)"
        AttendanceHealthBand.LOW -> "Needs Attention (<60%)"
        AttendanceHealthBand.NO_DATA -> "Ready to Track"
    }

    ThreeDAnimatedMediaStage(
        drawableRes = R.drawable.img_3d_analytics_trophy,
        contentDescription = "3D analytics pillars and trophy ring",
        accentColor = accentColor,
        cornerRadius = 24.dp,
        scrimColor = Color(0xD8070B18),
        tintOverlayAlpha = 0.56f,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analytics_hero_card")
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    ThreeDAnimatedEmoji(
                        emoji = "📊",
                        accentColor = accentColor,
                        contentDescription = "Analytics",
                        size = 48.dp,
                        emojiFontSize = 24.sp,
                        enableOrbitRing = true
                    )
                    Column {
                        ThreeDAnimatedText(
                            text = "Study & Attendance",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            depthColor = accentColor.copy(alpha = 0.58f),
                            extrusionDepthDp = 1.6f,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (snapshot.recordedDaysCount > 1) {
                                "${snapshot.recordedDaysCount} days tracked • 75% target"
                            } else {
                                "Live study distribution & attendance"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.86f)
                        )
                    }
                }

                IconButton(
                    onClick = { onToggleTheme(!darkTheme) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("analytics_theme_toggle")
                ) {
                    ThreeDAnimatedIcon(
                        imageVector = if (darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                        contentDescription = "Toggle Theme",
                        tint = Color.White,
                        size = 22.dp
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.36f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }

                ThreeDAnimatedText(
                    text = "${snapshot.overallAttendancePercent.roundToInt()}% Attendance",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    depthColor = statusColor.copy(alpha = 0.65f),
                    extrusionDepthDp = 1.2f
                )
            }
        }
    }
}

@Composable
private fun AnalyticsKpiRow(
    snapshot: AnalyticsDashboardSnapshot,
    accentColor: Color
) {
    val attendanceColor = healthColorFor(snapshot.overallHealthBand, accentColor)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AnalyticsKpiCard(
            title = "Attendance",
            value = "${snapshot.overallAttendancePercent.roundToInt()}%",
            subtitle = "${snapshot.overallAttendedSessions}/${snapshot.overallTotalSessions} done",
            icon = Icons.Filled.EventAvailable,
            tint = attendanceColor,
            testTag = "kpi_attendance_card",
            modifier = Modifier.weight(1f)
        )
        AnalyticsKpiCard(
            title = "Study Time",
            value = AnalyticsEngine.formatStudyMinutes(snapshot.completedStudyMinutesToday),
            subtitle = "of ${AnalyticsEngine.formatStudyMinutes(snapshot.totalPlannedMinutesToday)}",
            icon = Icons.Filled.Schedule,
            tint = accentColor,
            testTag = "kpi_study_time_card",
            modifier = Modifier.weight(1f)
        )
        AnalyticsKpiCard(
            title = "Streak",
            value = "${snapshot.streakDays}d",
            subtitle = if (snapshot.activeTimerFocusMinutes > 0L) {
                "+${snapshot.activeTimerFocusMinutes}m live"
            } else {
                "avg ${snapshot.averageSessionMinutes}m"
            },
            icon = Icons.Filled.LocalFireDepartment,
            tint = DefaultTertiary,
            testTag = "kpi_streak_card",
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun AnalyticsKpiCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .threeDDepthCard(
                accentColor = tint,
                cornerRadius = 20.dp,
                elevation = 10.dp,
                floating = false,
                specularSweep = false
            )
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(tint.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = tint,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AttendanceOverviewCard(
    snapshot: AnalyticsDashboardSnapshot,
    customTags: List<CustomTag>,
    accentColor: Color
) {
    val sectionColors = LocalSectionColors.current
    val gaugeColor = healthColorFor(snapshot.overallHealthBand, accentColor)
    val animatedPercent by animateFloatAsState(
        targetValue = snapshot.overallAttendancePercent.coerceIn(0f, 100f),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        label = "attendance_gauge_percent"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .threeDDepthCard(
                accentColor = gaugeColor,
                cornerRadius = 24.dp,
                elevation = 12.dp,
                specularSweep = true
            )
            .testTag("attendance_overview_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Attendance Percentages",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Overall & category attendance vs 75% benchmark",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ThreeDOrbIconBadge(
                    icon = Icons.Filled.EventAvailable,
                    tint = gaugeColor,
                    contentDescription = "Attendance percentage",
                    size = 38.dp,
                    iconSize = 18.dp
                )
            }

            // 3D Volumetric Radial Gauge + Today vs Cumulative breakdown
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(138.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 15.dp.toPx()
                        val pad = strokePx / 2f + 6.dp.toPx()
                        val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
                        val topLeft = Offset(pad, pad)
                        val startAngle = 140f
                        val sweepTotal = 260f

                        // 3D recessed shadow track
                        drawArc(
                            color = Color.Black.copy(alpha = 0.25f),
                            startAngle = startAngle,
                            sweepAngle = sweepTotal,
                            useCenter = false,
                            topLeft = topLeft.copy(y = topLeft.y + 3.dp.toPx()),
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = trackColor,
                            startAngle = startAngle,
                            sweepAngle = sweepTotal,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )

                        // Progress arc with volumetric glow
                        val sweep = (animatedPercent / 100f) * sweepTotal
                        if (sweep > 0.5f) {
                            drawArc(
                                color = gaugeColor.copy(alpha = 0.30f),
                                startAngle = startAngle,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx + 6.dp.toPx(), cap = StrokeCap.Round)
                            )
                            drawArc(
                                brush = Brush.sweepGradient(
                                    colors = listOf(
                                        gaugeColor.copy(alpha = 0.8f),
                                        gaugeColor,
                                        Color.White.copy(alpha = 0.65f),
                                        gaugeColor
                                    )
                                ),
                                startAngle = startAngle,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                            // Specular top filament highlight
                            drawArc(
                                color = Color.White.copy(alpha = 0.42f),
                                startAngle = startAngle,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }

                        // 75% benchmark notch
                        val targetDeg = startAngle + sweepTotal * (AnalyticsEngine.TARGET_ATTENDANCE_PERCENT / 100f)
                        val targetRad = Math.toRadians(targetDeg.toDouble())
                        val radius = arcSize.width / 2f
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val innerPt = Offset(
                            x = center.x + (radius - strokePx * 0.65f) * cos(targetRad).toFloat(),
                            y = center.y + (radius - strokePx * 0.65f) * sin(targetRad).toFloat()
                        )
                        val outerPt = Offset(
                            x = center.x + (radius + strokePx * 0.65f) * cos(targetRad).toFloat(),
                            y = center.y + (radius + strokePx * 0.65f) * sin(targetRad).toFloat()
                        )
                        drawLine(
                            color = Color.White.copy(alpha = 0.85f),
                            start = innerPt,
                            end = outerPt,
                            strokeWidth = 2.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${animatedPercent.roundToInt()}%",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Goal 75%",
                            style = MaterialTheme.typography.labelSmall,
                            color = gaugeColor
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricPillLine(
                        label = "Today",
                        value = "${snapshot.todayAttendancePercent.roundToInt()}% (${snapshot.todayAttendedCount}/${snapshot.todayTotalCount})",
                        dotColor = accentColor
                    )
                    MetricPillLine(
                        label = "Cumulative",
                        value = "${snapshot.overallAttendedSessions}/${snapshot.overallTotalSessions} sessions",
                        dotColor = gaugeColor
                    )
                    val delta = snapshot.overallAttendancePercent - AnalyticsEngine.TARGET_ATTENDANCE_PERCENT
                    MetricPillLine(
                        label = "vs Target",
                        value = if (delta >= 0f) "+${delta.roundToInt()}% buffer" else "${delta.roundToInt()}% below 75%",
                        dotColor = if (delta >= 0f) SuccessGreen else ErrorRed
                    )
                }
            }

            // Per-Tag 3D Attendance Horizontal Bar Chart with 75% vertical reference line
            if (snapshot.tagAttendance.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Attendance by Category",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    snapshot.tagAttendance.forEach { stat ->
                        TagAttendanceBarRow(
                            stat = stat,
                            barColor = resolveDashboardColor(stat.tagId, customTags, sectionColors)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricPillLine(
    label: String,
    value: String,
    dotColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun TagAttendanceBarRow(
    stat: TagAttendanceStat,
    barColor: Color
) {
    val animatedFill by animateFloatAsState(
        targetValue = (stat.percentage / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "tag_attendance_bar_${stat.tagId}"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val bandColor = healthColorFor(stat.healthBand, barColor)

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(barColor)
                )
                Text(
                    text = stat.tagName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "${stat.percentage.roundToInt()}%  (${stat.attendedCount}/${stat.totalCount})",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = bandColor
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
        ) {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            // Recessed track
            drawRoundRect(
                color = trackColor,
                cornerRadius = radius
            )
            // 3D filled bar
            val fillWidth = (size.width * animatedFill).coerceAtLeast(if (animatedFill > 0f) size.height else 0f)
            if (fillWidth > 0f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(barColor.copy(alpha = 0.80f), barColor)
                    ),
                    size = Size(fillWidth, size.height),
                    cornerRadius = radius
                )
                // Glossy top specular strip
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.34f),
                    topLeft = Offset(2.dp.toPx(), 1.5.dp.toPx()),
                    size = Size((fillWidth - 4.dp.toPx()).coerceAtLeast(0f), size.height * 0.34f),
                    cornerRadius = radius
                )
            }
            // 75% target dashed tick marker
            val targetX = size.width * (AnalyticsEngine.TARGET_ATTENDANCE_PERCENT / 100f)
            drawLine(
                color = Color.White.copy(alpha = 0.78f),
                start = Offset(targetX, 0f),
                end = Offset(targetX, size.height),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f), 0f)
            )
        }
    }
}

@Composable
private fun StudyDistributionDonutCard(
    slices: List<StudyCategorySlice>,
    totalPlannedMinutes: Long,
    completedMinutes: Long,
    highlightedTagId: String?,
    onHighlightTag: (String) -> Unit,
    customTags: List<CustomTag>,
    accentColor: Color
) {
    val sectionColors = LocalSectionColors.current
    val sweepScale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "donut_sweep"
    )
    val selectedSlice = slices.firstOrNull { it.tagId == highlightedTagId }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .threeDDepthCard(
                accentColor = accentColor,
                cornerRadius = 24.dp,
                elevation = 12.dp,
                specularSweep = true
            )
            .testTag("study_distribution_donut_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Study Time Distribution",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap any category below to inspect its study share",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ThreeDOrbIconBadge(
                    icon = Icons.Filled.PieChart,
                    tint = accentColor,
                    contentDescription = "Study time donut chart",
                    size = 38.dp,
                    iconSize = 18.dp
                )
            }

            if (slices.isEmpty() || totalPlannedMinutes <= 0L) {
                Text(
                    text = "No active schedules in this filter yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val sliceColors = slices.map { resolveDashboardColor(it.tagId, customTags, sectionColors) }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(198.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(186.dp)) {
                        val baseStroke = 26.dp.toPx()
                        val pad = baseStroke / 2f + 10.dp.toPx()
                        val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
                        val topLeft = Offset(pad, pad)
                        val gapDeg = if (slices.size > 1) 4f else 0f
                        var currentStart = -90f

                        // 3D extruded shadow pedestal beneath donut
                        drawArc(
                            color = Color.Black.copy(alpha = 0.28f),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft.copy(y = topLeft.y + 6.dp.toPx()),
                            size = arcSize,
                            style = Stroke(width = baseStroke)
                        )

                        slices.forEachIndexed { index, slice ->
                            val rawSweep = (slice.sharePercent / 100f) * 360f * sweepScale
                            val drawSweep = (rawSweep - gapDeg).coerceAtLeast(2f)
                            val color = sliceColors[index]
                            val isFocused = highlightedTagId == null || highlightedTagId == slice.tagId
                            val strokeW = if (highlightedTagId == slice.tagId) baseStroke + 6.dp.toPx() else baseStroke

                            // Colored outer bloom for focused slice
                            if (highlightedTagId == slice.tagId) {
                                drawArc(
                                    color = color.copy(alpha = 0.34f),
                                    startAngle = currentStart,
                                    sweepAngle = drawSweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeW + 8.dp.toPx(), cap = StrokeCap.Butt)
                                )
                            }

                            // Main volumetric arc
                            drawArc(
                                color = if (isFocused) color else color.copy(alpha = 0.32f),
                                startAngle = currentStart,
                                sweepAngle = drawSweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                            )

                            // Specular highlight rim on each slice
                            drawArc(
                                color = Color.White.copy(alpha = if (isFocused) 0.30f else 0.10f),
                                startAngle = currentStart,
                                sweepAngle = drawSweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Butt)
                            )

                            currentStart += rawSweep
                        }
                    }

                    // Center 3D readout
                    AnimatedContent(
                        targetState = selectedSlice,
                        label = "donut_center_readout"
                    ) { focused ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = focused?.tagName ?: "Total Planned",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = AnalyticsEngine.formatStudyMinutes(
                                    focused?.plannedMinutes ?: totalPlannedMinutes
                                ),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (focused != null) {
                                    "${focused.sharePercent.roundToInt()}% share"
                                } else {
                                    "${AnalyticsEngine.formatStudyMinutes(completedMinutes)} done"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = focused?.let { resolveDashboardColor(it.tagId, customTags, sectionColors) }
                                    ?: accentColor
                            )
                        }
                    }
                }

                // Interactive category legend rows
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    slices.forEachIndexed { idx, slice ->
                        val color = sliceColors[idx]
                        val isHighlighted = highlightedTagId == slice.tagId
                        val rowBg by animateColorAsState(
                            targetValue = if (isHighlighted) {
                                color.copy(alpha = 0.18f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            animationSpec = tween(220),
                            label = "slice_row_bg"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(rowBg)
                                .border(
                                    width = if (isHighlighted) 1.5.dp else 1.dp,
                                    color = if (isHighlighted) color else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { onHighlightTag(slice.tagId) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("donut_legend_${slice.tagId}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                )
                                Column {
                                    Text(
                                        text = slice.tagName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${slice.sessionCount} session(s) • ${AnalyticsEngine.formatStudyMinutes(slice.completedMinutes)} done",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = AnalyticsEngine.formatStudyMinutes(slice.plannedMinutes),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${slice.sharePercent.roundToInt()}%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = color
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeOfDayDistributionCard(
    buckets: List<TimeOfDayBucket>,
    accentColor: Color
) {
    val maxMinutes = (buckets.maxOfOrNull { it.plannedMinutes } ?: 60L).coerceAtLeast(15L)
    val bucketColors = listOf(
        NamedColorPalette.resolve("Amber").color,
        NamedColorPalette.resolve("Cyan").color,
        NamedColorPalette.resolve("Coral").color,
        NamedColorPalette.resolve("Violet").color
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .threeDDepthCard(
                accentColor = accentColor,
                cornerRadius = 24.dp,
                elevation = 10.dp
            )
            .testTag("time_of_day_distribution_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Study Time by Part of Day",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Planned (soft) vs completed (solid) study blocks",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ThreeDOrbIconBadge(
                    icon = Icons.Filled.Schedule,
                    tint = NamedColorPalette.resolve("Cyan").color,
                    contentDescription = "Time of day distribution",
                    size = 36.dp,
                    iconSize = 18.dp
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                buckets.forEachIndexed { idx, bucket ->
                    val colColor = bucketColors[idx % bucketColors.size]
                    val plannedRatio by animateFloatAsState(
                        targetValue = (bucket.plannedMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f),
                        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                        label = "tod_planned_${bucket.id}"
                    )
                    val completedRatio by animateFloatAsState(
                        targetValue = (bucket.completedMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f),
                        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
                        label = "tod_done_${bucket.id}"
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Text(
                            text = AnalyticsEngine.formatStudyMinutes(bucket.plannedMinutes),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (bucket.plannedMinutes > 0L) colColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(112.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .width(38.dp)
                                    .fillMaxSize()
                            ) {
                                val r = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                                // Subtle background column well
                                drawRoundRect(
                                    color = colColor.copy(alpha = 0.09f),
                                    cornerRadius = r
                                )

                                // Planned 3D translucent pillar
                                val plannedH = (size.height * plannedRatio).coerceAtLeast(
                                    if (bucket.plannedMinutes > 0L) 10.dp.toPx() else 0f
                                )
                                if (plannedH > 0f) {
                                    drawRoundRect(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                colColor.copy(alpha = 0.36f),
                                                colColor.copy(alpha = 0.18f)
                                            )
                                        ),
                                        topLeft = Offset(0f, size.height - plannedH),
                                        size = Size(size.width, plannedH),
                                        cornerRadius = r
                                    )
                                }

                                // Completed solid 3D glowing pillar
                                val doneH = (size.height * completedRatio).coerceAtLeast(
                                    if (bucket.completedMinutes > 0L) 10.dp.toPx() else 0f
                                )
                                if (doneH > 0f) {
                                    drawRoundRect(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                colColor,
                                                colColor.copy(alpha = 0.72f)
                                            )
                                        ),
                                        topLeft = Offset(0f, size.height - doneH),
                                        size = Size(size.width, doneH),
                                        cornerRadius = r
                                    )
                                    // Top specular catch-light
                                    drawRoundRect(
                                        color = Color.White.copy(alpha = 0.38f),
                                        topLeft = Offset(3.dp.toPx(), size.height - doneH + 2.dp.toPx()),
                                        size = Size(size.width - 6.dp.toPx(), 4.dp.toPx()),
                                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = bucket.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Text(
                            text = "${bucket.sharePercent.roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SevenDayAttendanceTrendCard(
    points: List<DailyTrendPoint>,
    accentColor: Color
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val mutedBar = MaterialTheme.colorScheme.surfaceContainerHighest

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .threeDDepthCard(
                accentColor = accentColor,
                cornerRadius = 24.dp,
                elevation = 10.dp
            )
            .testTag("seven_day_trend_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "7-Day Attendance Trend",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Daily completion % with 75% benchmark line",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ThreeDOrbIconBadge(
                    icon = Icons.Filled.TrendingUp,
                    tint = SuccessGreen,
                    contentDescription = "7 day trend",
                    size = 36.dp,
                    iconSize = 18.dp
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
            ) {
                if (points.isEmpty()) return@Canvas
                val chartTop = 14.dp.toPx()
                val chartBottom = size.height - 10.dp.toPx()
                val chartHeight = (chartBottom - chartTop).coerceAtLeast(1f)
                val slotWidth = size.width / points.size.toFloat()

                // Horizontal grid lines (25%, 50%, 75% target, 100%)
                listOf(0.25f, 0.50f, 0.75f, 1.0f).forEach { pct ->
                    val y = chartBottom - chartHeight * pct
                    val isTarget = pct == 0.75f
                    drawLine(
                        color = if (isTarget) SuccessGreen.copy(alpha = 0.75f) else gridColor.copy(alpha = 0.45f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = if (isTarget) 1.8.dp.toPx() else 1.dp.toPx(),
                        pathEffect = if (isTarget) PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f) else null
                    )
                }

                // Draw 3D vertical bars and collect coordinates for trend line
                val linePoints = mutableListOf<Offset>()
                val barWidth = (slotWidth * 0.44f).coerceIn(14.dp.toPx(), 28.dp.toPx())

                points.forEachIndexed { idx, pt ->
                    val centerX = slotWidth * idx + slotWidth / 2f
                    val barLeft = centerX - barWidth / 2f
                    val barRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())

                    if (!pt.hasData) {
                        val stubH = 8.dp.toPx()
                        drawRoundRect(
                            color = mutedBar.copy(alpha = 0.55f),
                            topLeft = Offset(barLeft, chartBottom - stubH),
                            size = Size(barWidth, stubH),
                            cornerRadius = barRadius
                        )
                    } else {
                        val frac = (pt.attendancePercent / 100f).coerceIn(0f, 1f)
                        val barH = (chartHeight * frac).coerceAtLeast(8.dp.toPx())
                        val topY = chartBottom - barH
                        val barTint = when {
                            pt.attendancePercent >= AnalyticsEngine.TARGET_ATTENDANCE_PERCENT -> SuccessGreen
                            pt.attendancePercent >= 60f -> DefaultTertiary
                            else -> ErrorRed
                        }

                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    barTint.copy(alpha = if (pt.isToday) 0.96f else 0.72f),
                                    barTint.copy(alpha = 0.25f)
                                )
                            ),
                            topLeft = Offset(barLeft, topY),
                            size = Size(barWidth, barH),
                            cornerRadius = barRadius
                        )
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.32f),
                            topLeft = Offset(barLeft + 2.dp.toPx(), topY + 2.dp.toPx()),
                            size = Size((barWidth - 4.dp.toPx()).coerceAtLeast(0f), 3.dp.toPx()),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )
                        linePoints.add(Offset(centerX, topY))
                    }
                }

                // Trend line across recorded days
                if (linePoints.size >= 2) {
                    val path = Path().apply {
                        moveTo(linePoints.first().x, linePoints.first().y)
                        for (i in 1 until linePoints.size) {
                            val prev = linePoints[i - 1]
                            val curr = linePoints[i]
                            val midX = (prev.x + curr.x) / 2f
                            cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                        }
                    }
                    drawPath(
                        path = path,
                        color = accentColor,
                        style = Stroke(
                            width = 2.6.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                // Glowing 3D nodes
                linePoints.forEach { pt ->
                    drawCircle(
                        color = accentColor.copy(alpha = 0.32f),
                        radius = 7.dp.toPx(),
                        center = pt
                    )
                    drawCircle(
                        color = accentColor,
                        radius = 4.2.dp.toPx(),
                        center = pt
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 1.8.dp.toPx(),
                        center = Offset(pt.x - 1.dp.toPx(), pt.y - 1.dp.toPx())
                    )
                }
            }

            // Day labels + % captions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                points.forEach { pt ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (pt.hasData) "${pt.attendancePercent.roundToInt()}%" else "—",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (pt.isToday) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (pt.isToday) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Text(
                            text = pt.dayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (pt.isToday) FontWeight.Bold else FontWeight.Normal,
                            color = if (pt.isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayAttendanceChecklistCard(
    subjects: List<SubjectAttendanceStat>,
    customTags: List<CustomTag>,
    accentColor: Color,
    onToggleAttended: (ScheduleItem) -> Unit
) {
    val sectionColors = LocalSectionColors.current

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .threeDDepthCard(
                accentColor = accentColor,
                cornerRadius = 24.dp,
                elevation = 10.dp
            )
            .testTag("today_attendance_checklist_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(
                    text = "Today's Session Attendance",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Tap any session to mark Present / Missed — charts update instantly",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (subjects.isEmpty()) {
                Text(
                    text = "No enabled sessions in this category.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                subjects.forEach { stat ->
                    val tagColor = resolveDashboardColor(stat.schedule.tagId, customTags, sectionColors)
                    val statusTint = if (stat.attendedToday) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (stat.attendedToday) {
                                    SuccessGreen.copy(alpha = 0.12f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                            )
                            .border(
                                width = 1.dp,
                                color = if (stat.attendedToday) {
                                    SuccessGreen.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable { onToggleAttended(stat.schedule) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("attendance_toggle_${stat.schedule.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (stat.attendedToday) {
                                Icons.Filled.CheckCircle
                            } else {
                                Icons.Filled.RadioButtonUnchecked
                            },
                            contentDescription = if (stat.attendedToday) "Present" else "Mark attended",
                            tint = statusTint,
                            modifier = Modifier.size(24.dp)
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stat.schedule.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = formatTime12h(stat.schedule.timeMinutes),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "• ${stat.schedule.durationMinutes}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "• ${stat.tagName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tagColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = healthColorFor(stat.healthBand, tagColor).copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "${stat.percentage.roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = healthColorFor(stat.healthBand, tagColor),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyticsEmptyCard(
    accentColor: Color,
    onGoToSchedules: () -> Unit
) {
    ThreeDAnimatedMediaStage(
        drawableRes = R.drawable.img_3d_analytics_trophy,
        contentDescription = "Analytics empty state",
        accentColor = accentColor,
        cornerRadius = 24.dp,
        scrimColor = Color(0xDA060B18),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analytics_empty_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ThreeDAnimatedEmoji(
                emoji = "🏆",
                accentColor = accentColor,
                contentDescription = "Analytics empty state",
                size = 62.dp,
                emojiFontSize = 28.sp,
                enableOrbitRing = true
            )
            ThreeDAnimatedText(
                text = "No Study Schedules Yet",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                depthColor = accentColor.copy(alpha = 0.55f),
                textAlign = TextAlign.Center
            )
            Text(
                text = "Add your classes or study blocks in Schedules to automatically track study time distribution, attendance percentages, and 7-day trends.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onGoToSchedules,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("analytics_go_to_schedules_button")
            ) {
                Text("Add Study Schedules", color = NamedColorPalette.onColorFor(accentColor))
            }
        }
    }
}

private fun healthColorFor(band: AttendanceHealthBand, fallback: Color): Color = when (band) {
    AttendanceHealthBand.HEALTHY -> SuccessGreen
    AttendanceHealthBand.CAUTION -> DefaultTertiary
    AttendanceHealthBand.LOW -> ErrorRed
    AttendanceHealthBand.NO_DATA -> fallback
}

private fun resolveDashboardColor(
    tagId: String,
    customTags: List<CustomTag>,
    sectionColors: com.example.ui.theme.SectionColorScheme
): Color {
    return when (tagId.lowercase()) {
        BuiltInTags.COLLEGE -> sectionColors.college
        BuiltInTags.VACATION -> sectionColors.vacation
        BuiltInTags.CALL_LIST -> NamedColorPalette.resolve("Teal").color
        else -> {
            val custom = customTags.firstOrNull { it.id.equals(tagId, ignoreCase = true) }
            if (custom != null && custom.colorName.isNotBlank()) {
                NamedColorPalette.resolve(custom.colorName, fallback = sectionColors.tags).color
            } else {
                sectionColors.tags
            }
        }
    }
}
