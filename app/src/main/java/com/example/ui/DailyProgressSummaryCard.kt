package com.example.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ScheduleItem
import com.example.data.ScheduleWeekday
import com.example.data.todayDateKey
import com.example.data.todayWeekdayIso
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun DailyProgressSummaryCard(
    allSchedules: List<ScheduleItem>,
    sectionSchedules: List<ScheduleItem>,
    activeTagName: String,
    accentColor: Color,
    selectedDayIso: Int? = todayWeekdayIso(),
    modifier: Modifier = Modifier
) {
    var showSectionOnly by rememberSaveable { mutableStateOf(false) }

    val todayKey = remember { todayDateKey() }
    val todayIso = remember { todayWeekdayIso() }
    val formattedToday = remember {
        SimpleDateFormat("EEE, MMM d", Locale.US).format(Date())
    }

    val rawScopeItems = if (showSectionOnly) sectionSchedules else allSchedules
    val scopeItems = remember(rawScopeItems, selectedDayIso) {
        if (selectedDayIso == null) {
            rawScopeItems
        } else {
            rawScopeItems.filter { it.runsOnDay(selectedDayIso) }
        }
    }
    val activeTodayTasks = remember(scopeItems) {
        val enabled = scopeItems.filter { it.enabled }
        // If user has items but all are temporarily disabled, still report against total items
        if (enabled.isNotEmpty() || scopeItems.isEmpty()) enabled else scopeItems
    }
    val totalTasks = activeTodayTasks.size
    val completedTasks = activeTodayTasks.count { it.isCompletedToday(todayKey) }
    val remainingTasks = (totalTasks - completedTasks).coerceAtLeast(0)
    val rawRatio = if (totalTasks > 0) completedTasks.toFloat() / totalTasks.toFloat() else 0f
    val percentInt = (rawRatio * 100f).roundToInt()

    val animatedRatio by animateFloatAsState(
        targetValue = rawRatio.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "daily_completion_ratio"
    )

    val completeColor = if (totalTasks > 0 && completedTasks == totalTasks) {
        Color(0xFF10B981) // Emerald glow on 100% completion
    } else {
        accentColor
    }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val tickColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .threeDDepthCard(
                accentColor = completeColor,
                cornerRadius = 22.dp,
                elevation = 12.dp,
                floating = true,
                specularSweep = true
            )
            .border(
                width = 1.dp,
                color = completeColor.copy(alpha = 0.38f),
                shape = RoundedCornerShape(22.dp)
            )
            .testTag("daily_progress_summary_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Native Compose 3D Radial Donut Visualization
            Box(
                modifier = Modifier
                    .size(106.dp)
                    .semantics {
                        contentDescription =
                            "$percentInt percent of today's tasks completed, $completedTasks of $totalTasks"
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val diameter = size.minDimension
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val outerRadius = diameter / 2f

                    // Outer precision dial ticks
                    val tickCount = 24
                    for (i in 0 until tickCount) {
                        val angleRad = (i * (360f / tickCount) - 90f) * (PI / 180.0)
                        val isMajor = i % 6 == 0
                        val innerTickR = outerRadius - if (isMajor) 5.dp.toPx() else 3.dp.toPx()
                        val start = Offset(
                            x = center.x + (innerTickR * cos(angleRad)).toFloat(),
                            y = center.y + (innerTickR * sin(angleRad)).toFloat()
                        )
                        val end = Offset(
                            x = center.x + (outerRadius * cos(angleRad)).toFloat(),
                            y = center.y + (outerRadius * sin(angleRad)).toFloat()
                        )
                        drawLine(
                            color = if (isMajor) completeColor.copy(alpha = 0.6f) else tickColor,
                            start = start,
                            end = end,
                            strokeWidth = if (isMajor) 1.8.dp.toPx() else 1.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Donut arc track & 3D extruded animated completion sweep
                    val ringInset = 11.dp.toPx()
                    val strokeWidth = 10.5.dp.toPx()
                    val arcTopLeft = Offset(ringInset, ringInset)
                    val arcSize = Size(diameter - ringInset * 2f, diameter - ringInset * 2f)

                    // Extruded 3D track shadow
                    drawArc(
                        color = Color.Black.copy(alpha = 0.28f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = arcTopLeft + Offset(0f, 2.5.dp.toPx()),
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )

                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )

                    if (animatedRatio > 0.005f) {
                        val sweep = (animatedRatio * 360f).coerceIn(4f, 360f)
                        // Outer glow bloom
                        drawArc(
                            color = completeColor.copy(alpha = 0.24f),
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth * 1.45f, cap = StrokeCap.Round)
                        )
                        // Main 3D arc
                        drawArc(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    completeColor.copy(alpha = 0.85f),
                                    completeColor,
                                    Color(0xFF10B981)
                                ),
                                center = center
                            ),
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                        // Glossy 3D specular highlight ridge
                        drawArc(
                            color = Color.White.copy(alpha = 0.42f),
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = arcTopLeft + Offset(0f, -0.8.dp.toPx()),
                            size = arcSize,
                            style = Stroke(width = strokeWidth * 0.25f, cap = StrokeCap.Round)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ThreeDInlineEmoji(
                        emoji = if (totalTasks > 0 && completedTasks == totalTasks) "🏆" else if (percentInt >= 50) "🔥" else "⚡",
                        fontSize = 15.sp
                    )
                    ThreeDAnimatedText(
                        text = "$percentInt%",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = completeColor,
                        depthColor = completeColor.copy(alpha = 0.42f),
                        extrusionDepthDp = 1.4f,
                        enableShimmer = true,
                        modifier = Modifier.testTag("daily_progress_percentage")
                    )
                    Text(
                        text = "DONE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Summary Metrics + Stacked Bar Chart
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val headerTitle = when {
                            selectedDayIso == null -> "All Weekly Tasks"
                            selectedDayIso == todayIso -> "Today's Tasks"
                            else -> "${ScheduleWeekday.fromIso(selectedDayIso)?.fullName ?: "Day"} Tasks"
                        }
                        val headerSub = when {
                            selectedDayIso == null -> "Every day combined"
                            selectedDayIso == todayIso -> formattedToday
                            else -> ScheduleWeekday.fromIso(selectedDayIso)?.shortName ?: formattedToday
                        }
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = headerSub,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        onClick = { showSectionOnly = !showSectionOnly },
                        shape = RoundedCornerShape(10.dp),
                        color = completeColor.copy(alpha = 0.14f),
                        modifier = Modifier.testTag("daily_progress_scope_toggle")
                    ) {
                        Text(
                            text = if (showSectionOnly) activeTagName else "All Sections",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = completeColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.Bottom) {
                    ThreeDAnimatedText(
                        text = "$completedTasks",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = completeColor,
                        depthColor = completeColor.copy(alpha = 0.38f),
                        extrusionDepthDp = 1.6f
                    )
                    Text(
                        text = " / $totalTasks completed",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }

                // Native Compose Stacked Proportion Bar
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                ) {
                    val corner = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(
                        color = trackColor,
                        size = size,
                        cornerRadius = corner
                    )
                    val filledWidth = (size.width * animatedRatio).coerceIn(0f, size.width)
                    if (filledWidth > 0f) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(completeColor, Color(0xFF10B981))
                            ),
                            size = Size(filledWidth, size.height),
                            cornerRadius = corner
                        )
                    }
                }

                // Compact Legend
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendStatPill(
                        dotColor = completeColor,
                        label = "Done: $completedTasks"
                    )
                    LegendStatPill(
                        dotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        label = "Left: $remainingTasks"
                    )
                }

                if (totalTasks > 0 && completedTasks == 0) {
                    Text(
                        text = "Tap the checkmark on any task to log today's progress",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendStatPill(
    dotColor: Color,
    label: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
