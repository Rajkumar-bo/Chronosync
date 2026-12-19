package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.data.ScheduleWeekday
import com.example.data.formatRepeatDaysLabel
import com.example.data.normalizeRepeatDays
import com.example.data.todayWeekdayIso
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSectionColors
import com.example.ui.theme.NamedColorPalette
import com.example.viewmodel.ScheduledMultiTimerPlanner

@Composable
fun StreamlinedScheduleHeader(
    selectedTagId: String,
    activeTagName: String,
    activeSectionColor: Color,
    isHistorySection: Boolean,
    isDrawerExpanded: Boolean,
    onToggleDrawer: () -> Unit,
    onAddClick: () -> Unit,
    selectedDayIso: Int?,
    visibleItemCount: Int,
    historyCount: Int,
    isViewingActiveSessionTag: Boolean,
    isViewingInactiveTag: Boolean,
    searchQuery: String,
    undoCount: Int,
    modifier: Modifier = Modifier
) {
    val sectionColors = LocalSectionColors.current
    val onActiveColor = NamedColorPalette.onColorFor(activeSectionColor)
    val activeTagIcon = when (selectedTagId) {
        BuiltInTags.COLLEGE -> Icons.Filled.School
        BuiltInTags.VACATION -> Icons.Filled.BeachAccess
        BuiltInTags.CALL_LIST -> Icons.Filled.Call
        SCHEDULE_HISTORY_SECTION_ID -> Icons.Filled.History
        else -> Icons.Filled.Label
    }
    val chevronRotation by animateFloatAsState(
        targetValue = if (isDrawerExpanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "drawer_chevron_rotation"
    )
    val todayIso = todayWeekdayIso()
    val daySummary = when {
        isHistorySection -> "$historyCount saved changes"
        selectedDayIso == null -> "All Days • $visibleItemCount items"
        selectedDayIso == todayIso -> {
            val dayName = ScheduleWeekday.fromIso(selectedDayIso)?.shortName ?: "Today"
            "Today ($dayName) • $visibleItemCount"
        }
        else -> {
            val dayName = ScheduleWeekday.fromIso(selectedDayIso)?.shortName ?: "Day"
            "$dayName • $visibleItemCount items"
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = onToggleDrawer,
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            border = BorderStroke(
                width = 1.dp,
                color = activeSectionColor.copy(alpha = if (isDrawerExpanded) 0.72f else 0.38f)
            ),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 52.dp)
                .threeDDepthCard(
                    accentColor = activeSectionColor,
                    cornerRadius = 20.dp,
                    elevation = if (isDrawerExpanded) 12.dp else 9.dp,
                    floating = false,
                    specularSweep = isViewingActiveSessionTag
                )
                .alpha(if (isViewingInactiveTag) 0.78f else 1f)
                .testTag("schedule_header_drawer_toggle")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                activeSectionColor.copy(alpha = 0.14f),
                                MaterialTheme.colorScheme.surface
                            )
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ThreeDAnimatedEmoji(
                    emoji = sectionEmojiForTag(selectedTagId, isHistorySection),
                    accentColor = activeSectionColor,
                    contentDescription = activeTagName,
                    size = 40.dp,
                    emojiFontSize = 20.sp,
                    enableOrbitRing = isViewingActiveSessionTag
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AnimatedContent(
                            targetState = activeTagName,
                            transitionSpec = {
                                (fadeIn(tween(180)) togetherWith fadeOut(tween(120)))
                                    .using(SizeTransform(clip = false))
                            },
                            label = "streamlined_header_title",
                            modifier = Modifier.weight(1f, fill = false)
                        ) { titleText ->
                            ThreeDAnimatedText(
                                text = titleText,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                depthColor = activeSectionColor.copy(alpha = 0.42f),
                                extrusionDepthDp = 1.4f,
                                enableShimmer = true,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isViewingActiveSessionTag) {
                            ActiveSessionBadge(
                                compact = true,
                                onColoredBanner = false,
                                testTagName = "compact_active_tag_badge"
                            )
                        }
                    }
                    Text(
                        text = daySummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isViewingActiveSessionTag) activeSectionColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (searchQuery.isNotBlank() || undoCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = activeSectionColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (searchQuery.isNotBlank()) "Filtered" else "${undoCount}↺",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            color = activeSectionColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }

                ThreeDAnimatedIcon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (isDrawerExpanded) "Close header drawer" else "Open header drawer",
                    tint = activeSectionColor,
                    size = 22.dp,
                    modifier = Modifier.graphicsLayer { rotationZ = chevronRotation }
                )
            }
        }

        // Primary 3D Add Button (always 1 tap away)
        Surface(
            onClick = onAddClick,
            shape = RoundedCornerShape(18.dp),
            color = sectionColors.addItem,
            modifier = Modifier
                .size(52.dp)
                .threeDDepthCard(
                    accentColor = sectionColors.addItem,
                    cornerRadius = 18.dp,
                    elevation = 10.dp,
                    floating = true,
                    specularSweep = true
                )
                .testTag("add_schedule_fab")
        ) {
            Box(contentAlignment = Alignment.Center) {
                ThreeDAnimatedIcon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Add schedule item",
                    tint = NamedColorPalette.onColorFor(sectionColors.addItem),
                    size = 26.dp,
                    spinGentle = true
                )
            }
        }
    }
}

/**
 * Synthesizes virtual [CustomTag] entries for any [ScheduleItem.tagId] that is neither built-in
 * nor present in [customTags], ensuring orphaned schedules can never disappear from the UI.
 */
fun extractOrphanScheduleTags(
    allSchedules: List<ScheduleItem>,
    customTags: List<CustomTag>,
    defaultColorName: String = "Magenta"
): List<CustomTag> {
    if (allSchedules.isEmpty()) return emptyList()
    val knownNorms = mutableSetOf<String>()
    fun norm(raw: String): String = raw.trim().lowercase(java.util.Locale.US).replace(Regex("[^a-z0-9]"), "")
    knownNorms.add(norm(BuiltInTags.COLLEGE))
    knownNorms.add(norm(BuiltInTags.VACATION))
    knownNorms.add(norm(BuiltInTags.CALL_LIST))
    customTags.forEach { tag ->
        if (tag.id.isNotBlank()) knownNorms.add(norm(tag.id))
        if (tag.name.isNotBlank()) knownNorms.add(norm(tag.name))
    }

    val seen = linkedMapOf<String, CustomTag>()
    val paletteNames = listOf("Magenta", "Cyan", "Amber", "Coral", "Emerald", "Violet")
    var colorIdx = 0
    allSchedules.forEach { item ->
        val rawTag = item.tagId.trim()
        if (rawTag.isEmpty()) return@forEach
        val key = norm(rawTag)
        if (key.isEmpty() || key in knownNorms || key in seen) return@forEach
        val display = rawTag
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(java.util.Locale.US) else ch.toString()
                }
            }
            .ifBlank { rawTag }
        seen[key] = CustomTag(
            id = rawTag,
            name = display,
            colorName = paletteNames.getOrElse(colorIdx % paletteNames.size) { defaultColorName },
            permanent = true,
            sortOrder = (customTags.maxOfOrNull { it.sortOrder } ?: 0L) + 1L + colorIdx
        )
        colorIdx++
    }
    return seen.values.toList()
}

/**
 * Always-visible horizontal section & custom tag strip restored to its previous position right
 * below the top header so College, Vacation, Call List, custom tags (and any recovered tags)
 * are always 1 tap away without needing to open the drawer.
 */
@Composable
fun VisibleSectionTagsStrip(
    selectedTagId: String,
    customTags: List<CustomTag>,
    orphanTags: List<CustomTag>,
    allSchedules: List<ScheduleItem>,
    isHistorySection: Boolean,
    runningSessionTagId: String?,
    hasRunningSession: Boolean,
    scheduleChangeHistorySize: Int,
    onSelectTag: (String) -> Unit,
    onOpenCreateTag: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sectionColors = LocalSectionColors.current
    val combinedTags = customTags + orphanTags

    fun countForTag(tagId: String): Int =
        allSchedules.count { ScheduledMultiTimerPlanner.matchesTag(it.tagId, tagId, combinedTags) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val isCollegeRunning = !runningSessionTagId.isNullOrBlank() &&
            ScheduledMultiTimerPlanner.matchesTag(BuiltInTags.COLLEGE, runningSessionTagId, combinedTags)
        val collegeCount = countForTag(BuiltInTags.COLLEGE)
        DrawerTagChip(
            label = if (collegeCount > 0) "College ($collegeCount)" else "College",
            icon = Icons.Filled.School,
            selected = selectedTagId == BuiltInTags.COLLEGE,
            accentColor = sectionColors.college,
            isActiveSession = isCollegeRunning,
            isDimmed = hasRunningSession && !isCollegeRunning,
            testTagName = "tag_chip_college",
            onClick = { onSelectTag(BuiltInTags.COLLEGE) }
        )
        val isVacationRunning = !runningSessionTagId.isNullOrBlank() &&
            ScheduledMultiTimerPlanner.matchesTag(BuiltInTags.VACATION, runningSessionTagId, combinedTags)
        val vacationCount = countForTag(BuiltInTags.VACATION)
        DrawerTagChip(
            label = if (vacationCount > 0) "Vacation ($vacationCount)" else "Vacation",
            icon = Icons.Filled.BeachAccess,
            selected = selectedTagId == BuiltInTags.VACATION,
            accentColor = sectionColors.vacation,
            isActiveSession = isVacationRunning,
            isDimmed = hasRunningSession && !isVacationRunning,
            testTagName = "tag_chip_vacation",
            onClick = { onSelectTag(BuiltInTags.VACATION) }
        )
        val isCallListRunning = !runningSessionTagId.isNullOrBlank() &&
            ScheduledMultiTimerPlanner.matchesTag(BuiltInTags.CALL_LIST, runningSessionTagId, combinedTags)
        val callCount = countForTag(BuiltInTags.CALL_LIST)
        DrawerTagChip(
            label = if (callCount > 0) "Call List ($callCount)" else "Call List",
            icon = Icons.Filled.Call,
            selected = selectedTagId == BuiltInTags.CALL_LIST,
            accentColor = sectionColors.tags,
            isActiveSession = isCallListRunning,
            isDimmed = hasRunningSession && !isCallListRunning,
            testTagName = "tag_chip_call_list",
            onClick = { onSelectTag(BuiltInTags.CALL_LIST) }
        )
        customTags.forEach { tag ->
            val tagColor = NamedColorPalette.resolve(tag.colorName, sectionColors.tags).color
            val tagCount = countForTag(tag.id)
            val suffixParts = buildList {
                if (tagCount > 0) add("$tagCount")
                if (!tag.permanent) add(tag.remainingLabel())
            }
            val suffix = if (suffixParts.isEmpty()) "" else " (${suffixParts.joinToString(" • ")})"
            val isTagRunning = !runningSessionTagId.isNullOrBlank() &&
                ScheduledMultiTimerPlanner.matchesTag(tag.id, runningSessionTagId, combinedTags)
            DrawerTagChip(
                label = "${tag.name}$suffix",
                icon = Icons.Filled.Label,
                selected = selectedTagId == tag.id,
                accentColor = tagColor,
                isActiveSession = isTagRunning,
                isDimmed = hasRunningSession && !isTagRunning,
                testTagName = "tag_chip_${tag.id}",
                onClick = { onSelectTag(tag.id) }
            )
        }
        orphanTags.forEach { tag ->
            val tagColor = NamedColorPalette.resolve(tag.colorName, sectionColors.tags).color
            val tagCount = countForTag(tag.id)
            val isTagRunning = !runningSessionTagId.isNullOrBlank() &&
                ScheduledMultiTimerPlanner.matchesTag(tag.id, runningSessionTagId, combinedTags)
            DrawerTagChip(
                label = if (tagCount > 0) "${tag.name} ($tagCount)" else tag.name,
                icon = Icons.Filled.Label,
                selected = ScheduledMultiTimerPlanner.matchesTag(selectedTagId, tag.id, combinedTags),
                accentColor = tagColor,
                isActiveSession = isTagRunning,
                isDimmed = hasRunningSession && !isTagRunning,
                testTagName = "tag_chip_recovered_${tag.id}",
                onClick = { onSelectTag(tag.id) }
            )
        }
        DrawerTagChip(
            label = if (scheduleChangeHistorySize > 0) "History ($scheduleChangeHistorySize)" else "History",
            icon = Icons.Filled.History,
            selected = isHistorySection,
            accentColor = sectionColors.tags,
            testTagName = "tag_chip_macro_history",
            onClick = { onSelectTag(SCHEDULE_HISTORY_SECTION_ID) }
        )
        FilterChip(
            selected = false,
            onClick = onOpenCreateTag,
            label = { Text("+ Tag") },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("add_custom_tag_chip")
        )
    }
}

@Composable
fun WeeklyDayFilterStrip(
    selectedDayIso: Int?,
    todayIso: Int,
    sectionSchedules: List<ScheduleItem>,
    accentColor: Color,
    onSelectDay: (Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    val onAccent = NamedColorPalette.onColorFor(accentColor)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val allSelected = selectedDayIso == null
        val allBg by animateColorAsState(
            targetValue = if (allSelected) accentColor else MaterialTheme.colorScheme.surface,
            animationSpec = tween(180),
            label = "day_all_bg"
        )
        Surface(
            onClick = { onSelectDay(null) },
            shape = RoundedCornerShape(14.dp),
            color = allBg,
            border = BorderStroke(
                width = 1.dp,
                color = if (allSelected) accentColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            ),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .then(
                    if (allSelected) {
                        Modifier.threeDDepthCard(
                            accentColor = accentColor,
                            cornerRadius = 14.dp,
                            elevation = 8.dp,
                            animateEntrance = false
                        )
                    } else Modifier
                )
                .testTag("day_filter_all")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                ThreeDInlineEmoji(emoji = weekdayEmojiForIso(null), fontSize = 14.sp)
                Text(
                    text = "All",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (allSelected) onAccent else MaterialTheme.colorScheme.onSurface
                )
                if (sectionSchedules.isNotEmpty()) {
                    Text(
                        text = "${sectionSchedules.size}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = if (allSelected) onAccent.copy(alpha = 0.88f) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        ScheduleWeekday.entries.forEach { day ->
            val isSelected = selectedDayIso == day.isoDay
            val isToday = day.isoDay == todayIso
            val dayCount = sectionSchedules.count { it.runsOnDay(day.isoDay) }
            val chipBg by animateColorAsState(
                targetValue = if (isSelected) accentColor else MaterialTheme.colorScheme.surface,
                animationSpec = tween(180),
                label = "day_chip_bg_${day.isoDay}"
            )
            val contentColor = if (isSelected) onAccent else MaterialTheme.colorScheme.onSurface

            Surface(
                onClick = { onSelectDay(day.isoDay) },
                shape = RoundedCornerShape(14.dp),
                color = chipBg,
                border = BorderStroke(
                    width = if (isToday && !isSelected) 1.4.dp else 1.dp,
                    color = when {
                        isSelected -> accentColor
                        isToday -> accentColor.copy(alpha = 0.65f)
                        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    }
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .then(
                        if (isSelected) {
                            Modifier.threeDDepthCard(
                                accentColor = accentColor,
                                cornerRadius = 14.dp,
                                elevation = 8.dp,
                                floating = true,
                                animateEntrance = false
                            )
                        } else Modifier
                    )
                    .testTag("day_filter_${day.isoDay}")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isSelected || isToday) {
                            ThreeDInlineEmoji(
                                emoji = weekdayEmojiForIso(day.isoDay),
                                fontSize = 12.sp,
                                phaseOffset = day.isoDay * 0.7f
                            )
                        }
                        Text(
                            text = day.shortName,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                            color = contentColor
                        )
                        if (isToday) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) onAccent else accentColor)
                            )
                        }
                    }
                    if (dayCount > 0) {
                        Text(
                            text = "$dayCount",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = if (isSelected) onAccent.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StreamlinedHeaderDrawer(
    visible: Boolean,
    selectedTagId: String,
    activeTagName: String,
    activeTagObj: CustomTag?,
    customTags: List<CustomTag>,
    activeSectionColor: Color,
    isHistorySection: Boolean,
    runningSessionTagId: String?,
    hasRunningSession: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    scheduleChangeHistorySize: Int,
    filteredSectionCount: Int,
    overlapCount: Int,
    undoCount: Int,
    darkTheme: Boolean,
    onSelectTag: (String) -> Unit,
    onOpenCreateTag: () -> Unit,
    onDeleteActiveCustomTag: (CustomTag) -> Unit,
    onOpenAdd: () -> Unit,
    onOpenBulkAdd: () -> Unit,
    onOpenSkippedShift: () -> Unit,
    onOpenMultiTimer: () -> Unit,
    onOpenConflicts: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenUndo: () -> Unit,
    onOpenAiTheme: () -> Unit,
    onOpenWorkspaceHub: () -> Unit,
    onToggleTheme: () -> Unit,
    onRequestDeleteAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sectionColors = LocalSectionColors.current

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(expandFrom = Alignment.Top, animationSpec = tween(220)) + fadeIn(tween(170)),
        exit = shrinkVertically(shrinkTowards = Alignment.Top, animationSpec = tween(190)) + fadeOut(tween(130)),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, activeSectionColor.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .threeDDepthCard(
                    accentColor = activeSectionColor,
                    cornerRadius = 22.dp,
                    elevation = 10.dp,
                    animateEntrance = false
                )
                .testTag("streamlined_header_drawer")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Search field inside the drawer
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = {
                        Text(
                            text = if (isHistorySection) {
                                "Search history by summary or class title..."
                            } else {
                                "Search $activeTagName by title or notes..."
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search schedules",
                            tint = activeSectionColor
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier.testTag("clear_schedule_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear search"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = activeSectionColor,
                        cursorColor = activeSectionColor,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("schedule_search_input")
                )

                // Sections & Custom Tags Strip
                Text(
                    text = "Sections & Tags",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isCollegeRunning = !runningSessionTagId.isNullOrBlank() &&
                        ScheduledMultiTimerPlanner.matchesTag(BuiltInTags.COLLEGE, runningSessionTagId, customTags)
                    DrawerTagChip(
                        label = "College",
                        icon = Icons.Filled.School,
                        selected = selectedTagId == BuiltInTags.COLLEGE,
                        accentColor = sectionColors.college,
                        isActiveSession = isCollegeRunning,
                        isDimmed = hasRunningSession && !isCollegeRunning,
                        testTagName = "drawer_tag_chip_college",
                        onClick = { onSelectTag(BuiltInTags.COLLEGE) }
                    )
                    val isVacationRunning = !runningSessionTagId.isNullOrBlank() &&
                        ScheduledMultiTimerPlanner.matchesTag(BuiltInTags.VACATION, runningSessionTagId, customTags)
                    DrawerTagChip(
                        label = "Vacation",
                        icon = Icons.Filled.BeachAccess,
                        selected = selectedTagId == BuiltInTags.VACATION,
                        accentColor = sectionColors.vacation,
                        isActiveSession = isVacationRunning,
                        isDimmed = hasRunningSession && !isVacationRunning,
                        testTagName = "drawer_tag_chip_vacation",
                        onClick = { onSelectTag(BuiltInTags.VACATION) }
                    )
                    val isCallListRunning = !runningSessionTagId.isNullOrBlank() &&
                        ScheduledMultiTimerPlanner.matchesTag(BuiltInTags.CALL_LIST, runningSessionTagId, customTags)
                    DrawerTagChip(
                        label = "Call List",
                        icon = Icons.Filled.Call,
                        selected = selectedTagId == BuiltInTags.CALL_LIST,
                        accentColor = sectionColors.tags,
                        isActiveSession = isCallListRunning,
                        isDimmed = hasRunningSession && !isCallListRunning,
                        testTagName = "drawer_tag_chip_call_list",
                        onClick = { onSelectTag(BuiltInTags.CALL_LIST) }
                    )
                    customTags.forEach { tag ->
                        val tagColor = NamedColorPalette.resolve(tag.colorName, sectionColors.tags).color
                        val suffix = if (tag.permanent) "" else " (${tag.remainingLabel()})"
                        val isTagRunning = !runningSessionTagId.isNullOrBlank() &&
                            ScheduledMultiTimerPlanner.matchesTag(tag.id, runningSessionTagId, customTags)
                        DrawerTagChip(
                            label = "${tag.name}$suffix",
                            icon = Icons.Filled.Label,
                            selected = selectedTagId == tag.id,
                            accentColor = tagColor,
                            isActiveSession = isTagRunning,
                            isDimmed = hasRunningSession && !isTagRunning,
                            testTagName = "drawer_tag_chip_${tag.id}",
                            onClick = { onSelectTag(tag.id) }
                        )
                    }
                    DrawerTagChip(
                        label = if (scheduleChangeHistorySize > 0) "History ($scheduleChangeHistorySize)" else "History",
                        icon = Icons.Filled.History,
                        selected = isHistorySection,
                        accentColor = sectionColors.tags,
                        testTagName = "drawer_tag_chip_macro_history",
                        onClick = { onSelectTag(SCHEDULE_HISTORY_SECTION_ID) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = onOpenCreateTag,
                        label = { Text("+ Tag") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("drawer_add_custom_tag_chip")
                    )
                }

                if (activeTagObj != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (activeTagObj.permanent) "Permanent Custom Tag"
                            else "Temporary Tag • ${activeTagObj.remainingLabel()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = activeSectionColor
                        )
                        TextButton(
                            onClick = { onDeleteActiveCustomTag(activeTagObj) }
                        ) {
                            Text("Remove Tag", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                // Quick Action Pills inside the drawer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DrawerActionPill(
                        label = "Add Item",
                        icon = Icons.Filled.Add,
                        accentColor = sectionColors.addItem,
                        filled = true,
                        testTagName = "add_schedule_item_button",
                        onClick = onOpenAdd
                    )
                    DrawerActionPill(
                        label = "Multi-Add",
                        icon = Icons.Filled.PlaylistAdd,
                        accentColor = activeSectionColor,
                        testTagName = "bulk_add_schedule_button",
                        onClick = onOpenBulkAdd
                    )
                    DrawerActionPill(
                        label = "Shift Skipped",
                        icon = Icons.Filled.ScheduleSend,
                        accentColor = activeSectionColor,
                        testTagName = "open_skipped_shift_button",
                        onClick = onOpenSkippedShift
                    )
                    DrawerActionPill(
                        label = "Multi-Timer",
                        icon = Icons.Filled.Timer,
                        accentColor = sectionColors.timers,
                        testTagName = "open_tag_multi_timer_button",
                        onClick = onOpenMultiTimer
                    )
                    DrawerActionPill(
                        label = if (overlapCount > 0) "Overlaps ($overlapCount)" else "Overlaps",
                        icon = Icons.Filled.WarningAmber,
                        accentColor = if (overlapCount > 0) MaterialTheme.colorScheme.error else activeSectionColor,
                        testTagName = "drawer_check_overlaps_button",
                        onClick = onOpenConflicts
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DrawerActionPill(
                        label = "Undo ($undoCount)",
                        icon = Icons.AutoMirrored.Filled.Undo,
                        accentColor = sectionColors.tags,
                        testTagName = "drawer_global_undo_button",
                        onClick = onOpenUndo
                    )
                    DrawerActionPill(
                        label = "AI Theme",
                        icon = Icons.Filled.Palette,
                        accentColor = sectionColors.ai,
                        testTagName = "drawer_ai_theme_button",
                        onClick = onOpenAiTheme
                    )
                    DrawerActionPill(
                        label = if (darkTheme) "Light Mode" else "Dark Mode",
                        icon = if (darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                        accentColor = activeSectionColor,
                        testTagName = "schedules_theme_toggle_button",
                        onClick = onToggleTheme
                    )
                    DrawerActionPill(
                        label = "Export",
                        icon = Icons.Filled.FileDownload,
                        accentColor = activeSectionColor,
                        testTagName = "export_schedule_button",
                        onClick = onOpenExport
                    )
                    DrawerActionPill(
                        label = "Tools",
                        icon = Icons.Filled.Tune,
                        accentColor = activeSectionColor,
                        testTagName = "custom_hub_button",
                        onClick = onOpenWorkspaceHub
                    )
                    if (filteredSectionCount > 0) {
                        DrawerActionPill(
                            label = "Clear Tab",
                            icon = Icons.Filled.DeleteSweep,
                            accentColor = MaterialTheme.colorScheme.error,
                            testTagName = "delete_all_schedules_button",
                            onClick = onRequestDeleteAll
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerActionPill(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    filled: Boolean = false,
    testTagName: String,
    onClick: () -> Unit
) {
    val bg = if (filled) accentColor else accentColor.copy(alpha = 0.13f)
    val fg = if (filled) NamedColorPalette.onColorFor(accentColor) else accentColor
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = if (filled) null else BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTagName)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ThreeDAnimatedIcon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                size = 18.dp,
                depthColor = Color.Black.copy(alpha = if (filled) 0.30f else 0.16f)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DrawerTagChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accentColor: Color,
    isActiveSession: Boolean = false,
    isDimmed: Boolean = false,
    testTagName: String,
    onClick: () -> Unit
) {
    val onAccent = NamedColorPalette.onColorFor(accentColor)
    val activeHighlight = LocalSectionColors.current.addItem
    val chipAlpha = when {
        isActiveSession -> 1f
        isDimmed && !selected -> 0.50f
        isDimmed && selected -> 0.85f
        else -> 1f
    }
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .alpha(chipAlpha)
            .testTag(testTagName),
        border = if (isActiveSession && !selected) {
            BorderStroke(1.5.dp, activeHighlight)
        } else {
            FilterChipDefaults.filterChipBorder(enabled = true, selected = selected)
        },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        },
        label = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (isActiveSession) {
                    ActiveSessionBadge(
                        compact = true,
                        onColoredBanner = selected,
                        testTagName = "${testTagName}_active_badge"
                    )
                }
            }
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = accentColor,
            selectedLabelColor = onAccent,
            selectedLeadingIconColor = onAccent
        )
    )
}

@Composable
fun WeekdayRepeatPickerRow(
    selectedDays: List<Int>,
    accentColor: Color,
    onDaysChange: (List<Int>) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "schedule"
) {
    val normalized = normalizeRepeatDays(selectedDays)
    val onAccent = NamedColorPalette.onColorFor(accentColor)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Class / Repeat Days", style = MaterialTheme.typography.labelLarge)
            Text(
                text = formatRepeatDaysLabel(normalized),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = accentColor
            )
        }

        // Quick weekday presets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val presets = listOf(
                emptyList<Int>() to "Every Day",
                ScheduleWeekday.WEEKDAYS to "Weekdays",
                ScheduleWeekday.MWF to "MWF",
                ScheduleWeekday.TTH to "TTh",
                ScheduleWeekday.WEEKEND to "Weekend"
            )
            presets.forEach { (presetDays, presetLabel) ->
                val isPresetSelected = normalized == presetDays
                FilterChip(
                    selected = isPresetSelected,
                    onClick = { onDaysChange(presetDays) },
                    label = { Text(presetLabel) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accentColor,
                        selectedLabelColor = onAccent
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${testTagPrefix}_preset_${presetLabel.lowercase().replace(" ", "_")}")
                )
            }
        }

        // Individual M T W T F S S day toggles (always reserve >= 48.dp touch target)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ScheduleWeekday.entries.forEach { day ->
                val dayActive = normalized.isEmpty() || day.isoDay in normalized
                val circleColor by animateColorAsState(
                    targetValue = if (dayActive) accentColor else MaterialTheme.colorScheme.surfaceVariant,
                    animationSpec = tween(160),
                    label = "weekday_circle_${day.isoDay}"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(circleColor)
                        .border(
                            width = 1.dp,
                            color = if (dayActive) accentColor else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape
                        )
                        .clickable(
                            role = Role.Checkbox,
                            onClick = {
                                val nextDays = if (normalized.isEmpty()) {
                                    // Transitioning from "Every Day" -> pick this specific day
                                    listOf(day.isoDay)
                                } else if (day.isoDay in normalized) {
                                    normalizeRepeatDays(normalized - day.isoDay)
                                } else {
                                    normalizeRepeatDays(normalized + day.isoDay)
                                }
                                onDaysChange(nextDays)
                            }
                        )
                        .semantics { contentDescription = "Toggle ${day.fullName}" }
                        .testTag("${testTagPrefix}_repeat_day_${day.isoDay}")
                ) {
                    Text(
                        text = day.initial,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (dayActive) onAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
