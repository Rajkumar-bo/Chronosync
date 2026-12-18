package com.example.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AiChatMessage
import com.example.data.AiChatSession
import com.example.data.AiProviderConfig
import com.example.data.UiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSectionColors
import com.example.ui.theme.NamedColorPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiCustomizerScreen(
    sessionsState: UiState<List<AiChatSession>>,
    activeSessionId: String?,
    messages: List<AiChatMessage>,
    isLoading: Boolean,
    errorMessage: String?,
    canRetry: Boolean = false,
    aiProviderConfig: AiProviderConfig = AiProviderConfig(),
    onOpenAiProviderSetup: () -> Unit = {},
    onOpenAiThemeDialog: () -> Unit = {},
    onNewChat: () -> Unit,
    onSelectSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onSendPrompt: (String) -> Unit,
    onRetryLastPrompt: () -> Unit = {},
    onCopiedNotice: (String) -> Unit
) {
    val sectionColors = LocalSectionColors.current
    val haptics = rememberChronoHaptics()
    val aiAccent = sectionColors.ai
    val onAiAccent = NamedColorPalette.onColorFor(aiAccent)
    val clipboardManager = LocalClipboardManager.current

    var promptInput by remember { mutableStateOf("") }
    var showHistorySheet by remember { mutableStateOf(false) }
    var copyTargetText by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()

    Column(modifier = Modifier.fillMaxSize()) {
        // AI Studio Living 3D Media Hero Banner with animated artwork + History & New Chat controls
        ThreeDAnimatedMediaStage(
            drawableRes = R.drawable.img_ai_customizer_art,
            contentDescription = "AI customizer banner",
            accentColor = aiAccent,
            cornerRadius = 24.dp,
            scrimColor = Color(0xD6080D1C),
            tintOverlayAlpha = 0.64f,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .height(122.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ThreeDAnimatedEmoji(
                        emoji = "🤖",
                        accentColor = aiAccent,
                        size = 46.dp,
                        emojiFontSize = 23.sp,
                        enableOrbitRing = true
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        ThreeDAnimatedText(
                            text = "AI App Customizer",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            depthColor = aiAccent.copy(alpha = 0.58f),
                            extrusionDepthDp = 1.6f,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "Edit schedules, colors, tags & timers by chat. Everything saves & supports Undo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        onClick = { showHistorySheet = true },
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.2f),
                        modifier = Modifier.testTag("ai_history_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ThreeDAnimatedIcon(
                                imageVector = Icons.Filled.History,
                                contentDescription = "Chat history",
                                tint = Color.White,
                                size = 16.dp
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("History (${sessions.size})", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }

                    Surface(
                        onClick = {
                            haptics.tick()
                            onNewChat()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        modifier = Modifier.testTag("new_chat_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ThreeDAnimatedIcon(
                                imageVector = Icons.Filled.AddComment,
                                contentDescription = "New chat",
                                tint = Color(0xFF0F172A),
                                size = 16.dp,
                                depthColor = aiAccent.copy(alpha = 0.3f)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("New Chat", style = MaterialTheme.typography.labelSmall, color = Color(0xFF0F172A), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Active AI Engine Switcher & Connect-Any-AI Bar
        Surface(
            onClick = {
                haptics.tick()
                onOpenAiProviderSetup()
            },
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp)
                .heightIn(min = 48.dp)
                .border(1.dp, aiAccent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                .testTag("open_ai_provider_sheet_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF10B981))
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Active AI: ${aiProviderConfig.activeDisplaySummary()}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Tap to add Gemini API key, switch to OpenAI/Claude/Groq/Custom, or use any AI app",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = aiAccent.copy(alpha = 0.16f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = "Configure AI provider",
                            tint = aiAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Connect AI",
                            style = MaterialTheme.typography.labelSmall,
                            color = aiAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 3D Firebase AI Logic Palette & Typography Studio launcher
        Surface(
            onClick = {
                haptics.tick()
                onOpenAiThemeDialog()
            },
            shape = RoundedCornerShape(16.dp),
            color = aiAccent.copy(alpha = 0.12f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .heightIn(min = 48.dp)
                .threeDDepthCard(
                    accentColor = aiAccent,
                    cornerRadius = 16.dp,
                    elevation = 6.dp,
                    specularSweep = false,
                    animateEntrance = false
                )
                .border(1.dp, aiAccent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                .testTag("open_ai_theme_dialog_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Palette,
                        contentDescription = "AI Palette & Typography Generator",
                        tint = aiAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "AI Palette & Typography Studio",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Generate custom 8-section colors & Google Font pairings with Gemini",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = aiAccent
                ) {
                    Text(
                        text = "Open Studio",
                        style = MaterialTheme.typography.labelSmall,
                        color = onAiAccent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Quick customization suggestion pills when starting a chat
        if (messages.isEmpty()) {
            val suggestions = listOf(
                "Add College Math at 9:30 AM for 60m & Physics Lab at 2:00 PM",
                "Change College color to Emerald and Vacation color to Coral",
                "Create a 7-day temporary tag called Exam Week in Crimson",
                "Add 25m Focus & 5m Break timers for 1-click multi-run"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                suggestions.forEach { idea ->
                    Surface(
                        onClick = {
                            haptics.confirm()
                            promptInput = idea
                            onSendPrompt(idea)
                            promptInput = ""
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = aiAccent.copy(alpha = 0.14f),
                        modifier = Modifier.border(1.dp, aiAccent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    ) {
                        Text(
                            text = idea,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }

        // Chat Feed
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty() && !isLoading) {
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .threeDDepthCard(
                                accentColor = aiAccent,
                                cornerRadius = 20.dp,
                                elevation = 10.dp,
                                specularSweep = true
                            )
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Ask Any AI to Customize Everything", style = MaterialTheme.typography.titleMedium, color = aiAccent)
                            Text(
                                text = "• Add, edit, complete, or clear schedules (permanent or temporary with time limits)\n" +
                                    "• Switch Dark / Light mode or recolor any section by name (e.g. \"Set Alarms to Gold\")\n" +
                                    "• Add, edit, delete, or auto-sync Alarms & 1-click Multi-Timers\n" +
                                    "• Create or remove custom permanent / temporary tags & automation rules\n" +
                                    "• Tap \"Connect AI\" above to use Built-in Gemini, your own API key (Gemini, OpenAI, Claude, Groq, OpenRouter, Custom), or paste from any AI app!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            items(messages, key = { it.id.ifBlank { "${it.role}_${it.text.hashCode()}" } }) { msg ->
                val isUser = msg.role == "user"
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
                ) {
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomStart = if (isUser) 18.dp else 4.dp,
                            bottomEnd = if (isUser) 4.dp else 18.dp
                        ),
                        color = if (isUser) aiAccent else MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth(0.9f)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            SelectionContainer {
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isUser) onAiAccent else MaterialTheme.colorScheme.onSurface
                                )
                            }

                            if (msg.appliedActions.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFF10B981).copy(alpha = 0.16f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = Color(0xFF10B981),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Applied: ${msg.appliedActions}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF10B981)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            // Copy actions row: Quick Copy All + Smart Copy (Keyword / Alphabet)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val actionTint = if (isUser) onAiAccent.copy(alpha = 0.85f) else aiAccent
                                Surface(
                                    onClick = {
                                        haptics.confirm()
                                        clipboardManager.setText(AnnotatedString(msg.text))
                                        onCopiedNotice("Copied full text")
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = actionTint.copy(alpha = 0.12f),
                                    modifier = Modifier.testTag("copy_all_message_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy whole text", tint = actionTint, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy All", style = MaterialTheme.typography.labelSmall, color = actionTint)
                                    }
                                }
                                Spacer(Modifier.width(6.dp))
                                Surface(
                                    onClick = { copyTargetText = msg.text },
                                    shape = RoundedCornerShape(8.dp),
                                    color = actionTint.copy(alpha = 0.18f),
                                    modifier = Modifier.testTag("smart_copy_button")
                                ) {
                                    Text(
                                        text = "Copy Word / Letters",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = actionTint,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isLoading) {
                item {
                    Row(
                        modifier = Modifier.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = aiAccent, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("ChronoSync AI is customizing your app...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (errorMessage != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        haptics.tick()
                                        onOpenAiProviderSetup()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = aiAccent),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("error_open_ai_provider_button")
                                ) {
                                    Text("Connect AI / Key", color = onAiAccent)
                                }
                                if (canRetry && !isLoading) {
                                    OutlinedButton(
                                        onClick = {
                                            haptics.confirm()
                                            onRetryLastPrompt()
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("retry_ai_prompt_button")
                                    ) {
                                        Text("Retry")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Composer Row with Send button
        Surface(
            tonalElevation = 4.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = promptInput,
                    onValueChange = { promptInput = it },
                    placeholder = { Text("Ask AI to change schedule time, colors, timers...") },
                    maxLines = 3,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_prompt_input")
                )
                IconButton(
                    onClick = {
                        val toSend = promptInput.trim()
                        if (toSend.isNotEmpty()) {
                            haptics.confirm()
                            promptInput = ""
                            onSendPrompt(toSend)
                        }
                    },
                    enabled = promptInput.trim().isNotEmpty() && !isLoading,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (promptInput.trim().isNotEmpty() && !isLoading) aiAccent else MaterialTheme.colorScheme.surfaceVariant)
                        .testTag("send_ai_message_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send AI prompt",
                        tint = if (promptInput.trim().isNotEmpty() && !isLoading) onAiAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // AI Chat History Bottom Sheet
    if (showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("AI Chat History", style = MaterialTheme.typography.headlineMedium, color = aiAccent)
                    Button(
                        onClick = {
                            onNewChat()
                            showHistorySheet = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = aiAccent)
                    ) {
                        Text("New Chat", color = onAiAccent)
                    }
                }

                if (sessions.isEmpty()) {
                    Text(
                        text = "No past AI conversations yet. Start chatting to build your synced history!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(sessions, key = { it.id }) { session ->
                            val isSelected = session.id == activeSessionId
                            Surface(
                                onClick = {
                                    onSelectSession(session.id)
                                    showHistorySheet = false
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) aiAccent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = session.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = session.lastMessagePreview.ifBlank { "${session.messageCount} messages" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            haptics.heavyAction()
                                            onDeleteSession(session.id)
                                        }
                                    ) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = "Delete chat session",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // Smart Copy Studio Sheet (Whole text / Keywords / Exact Character & Alphabet Slice)
    if (copyTargetText != null) {
        SmartCopySheet(
            sourceText = copyTargetText!!,
            accentColor = aiAccent,
            onDismiss = { copyTargetText = null },
            onCopy = { copied, label ->
                haptics.confirm()
                clipboardManager.setText(AnnotatedString(copied))
                onCopiedNotice("Copied $label")
                copyTargetText = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SmartCopySheet(
    sourceText: String,
    accentColor: Color,
    onDismiss: () -> Unit,
    onCopy: (text: String, label: String) -> Unit
) {
    val haptics = rememberChronoHaptics()
    var mode by remember { mutableIntStateOf(0) } // 0 = Whole, 1 = Keywords, 2 = Characters / Alphabets
    val words = remember(sourceText) {
        sourceText.split(Regex("\\s+")).filter { it.isNotBlank() }.take(80)
    }
    val selectedWordIndices = remember { mutableStateListOf<Int>() }
    val maxIdx = (sourceText.length).coerceAtLeast(1)
    var charRange by remember(sourceText) { mutableStateOf(0f..maxIdx.toFloat()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Smart Copy Studio", style = MaterialTheme.typography.headlineMedium, color = accentColor)
            Text(
                text = "Copy the entire response, tap specific keywords, or slice any exact alphabet/character range.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = mode == 0, onClick = { haptics.tick(); mode = 0 }, label = { Text("Whole Text") })
                FilterChip(selected = mode == 1, onClick = { haptics.tick(); mode = 1 }, label = { Text("Keywords") })
                FilterChip(selected = mode == 2, onClick = { haptics.tick(); mode = 2 }, label = { Text("Alphabets / Slice") })
            }

            when (mode) {
                0 -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SelectionContainer {
                            Text(
                                text = sourceText,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                    Button(
                        onClick = { onCopy(sourceText, "whole text (${sourceText.length} chars)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("copy_whole_confirm_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                    ) {
                        Text("Copy Whole Text", color = NamedColorPalette.onColorFor(accentColor))
                    }
                }

                1 -> {
                    Text(
                        text = "Tap any keyword(s) below to select and copy:",
                        style = MaterialTheme.typography.labelMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        words.forEachIndexed { idx, word ->
                            val picked = idx in selectedWordIndices
                            FilterChip(
                                selected = picked,
                                onClick = {
                                    haptics.toggle(!picked)
                                    if (picked) selectedWordIndices.remove(idx)
                                    else selectedWordIndices.add(idx)
                                },
                                label = { Text(word) }
                            )
                        }
                    }
                    val combined = selectedWordIndices.sorted().mapNotNull { words.getOrNull(it) }.joinToString(" ")
                    Button(
                        onClick = { onCopy(combined, "keywords \"$combined\"") },
                        enabled = combined.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("copy_keywords_confirm_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                    ) {
                        Text(
                            text = if (combined.isEmpty()) "Select Keywords Above" else "Copy Selected Keywords",
                            color = NamedColorPalette.onColorFor(accentColor)
                        )
                    }
                }

                else -> {
                    val start = charRange.start.toInt().coerceIn(0, sourceText.length)
                    val end = charRange.endInclusive.toInt().coerceIn(start, sourceText.length)
                    val slice = sourceText.substring(start, end)
                    Text(
                        text = "Character range: $start to $end (${slice.length} chars)",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelMedium,
                        color = accentColor
                    )
                    if (sourceText.length > 1) {
                        RangeSlider(
                            value = charRange,
                            onValueChange = { charRange = it },
                            valueRange = 0f..sourceText.length.toFloat()
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = accentColor.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SelectionContainer {
                            Text(
                                text = slice.ifEmpty { "(empty selection)" },
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                    Button(
                        onClick = { onCopy(slice, "exact selection (${slice.length} chars)") },
                        enabled = slice.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("copy_slice_confirm_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                    ) {
                        Text("Copy Exact Characters", color = NamedColorPalette.onColorFor(accentColor))
                    }
                }
            }

            OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text("Close")
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
