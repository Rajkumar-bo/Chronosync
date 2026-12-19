package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.AiProviderConfig
import com.example.data.AiProviderType
import com.example.ui.theme.NamedColorPalette

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiProviderSetupSheet(
    currentConfig: AiProviderConfig,
    accentColor: Color,
    isTestingConnection: Boolean,
    connectionTestStatus: Pair<Boolean, String>?,
    onSaveConfig: (AiProviderConfig) -> Unit,
    onTestConnection: (AiProviderConfig) -> Unit,
    onClearConnectionTest: () -> Unit,
    onBuildBridgePrompt: (String) -> String,
    onApplyExternalJson: (rawJson: String, onDone: (Boolean, String) -> Unit) -> Unit,
    onShowNotice: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberChronoHaptics()
    val clipboard = LocalClipboardManager.current
    val onAccent = NamedColorPalette.onColorFor(accentColor)

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Live AI Engines, 1 = External AI App Bridge
    var draft by remember(currentConfig) { mutableStateOf(currentConfig) }
    var showApiKey by remember { mutableStateOf(false) }

    // External AI Copy/Paste Bridge state
    var bridgeRequest by remember { mutableStateOf("") }
    var bridgeReplyJson by remember { mutableStateOf("") }
    var showRawLargeJsonEditor by remember { mutableStateOf(false) }
    var bridgeStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var isApplyingBridge by remember { mutableStateOf(false) }

    fun triggerApplyJson(rawText: String) {
        if (rawText.trim().isEmpty() || isApplyingBridge) return
        isApplyingBridge = true
        bridgeStatus = null
        onApplyExternalJson(rawText) { ok, msg ->
            isApplyingBridge = false
            bridgeStatus = ok to msg
            if (ok) {
                bridgeReplyJson = ""
                showRawLargeJsonEditor = false
                onDismiss()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            onClearConnectionTest()
            onDismiss()
        },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Connect Any AI",
                        style = MaterialTheme.typography.headlineSmall,
                        color = accentColor,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Use Built-in Gemini Cloud, your own API key, or any external AI app",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Mode Switcher Tabs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = {
                        haptics.tick()
                        selectedTab = 0
                    },
                    label = { Text("Live AI / API Keys") },
                    leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("ai_tab_live_providers")
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = {
                        haptics.tick()
                        selectedTab = 1
                    },
                    label = { Text("Any AI App (No Key)") },
                    leadingIcon = { Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("ai_tab_external_bridge")
                )
            }

            if (selectedTab == 0) {
                // Provider Picker Pills
                Text(
                    text = "Choose AI Engine",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AiProviderType.entries.forEach { provider ->
                        val isSelected = draft.activeProvider == provider
                        val ready = draft.isConfigured(provider)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                haptics.tick()
                                onClearConnectionTest()
                                draft = draft.copy(activeProvider = provider)
                            },
                            label = { Text(provider.shortLabel) },
                            trailingIcon = if (ready) {
                                {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF10B981))
                                    )
                                }
                            } else null,
                            modifier = Modifier.testTag("provider_chip_${provider.name.lowercase()}")
                        )
                    }
                }

                // Active provider description card
                val selected = draft.activeProvider
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = accentColor.copy(alpha = 0.1f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = selected.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = accentColor,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = selected.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (selected == AiProviderType.FIREBASE_GEMINI) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-Fallback to Saved API Key",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "If Built-in Gemini is blocked on a sideloaded APK, automatically switch to your configured Gemini/OpenAI/Groq/Claude key.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = draft.autoFallbackToCustomAi,
                                onCheckedChange = { enabled ->
                                    haptics.toggle(enabled)
                                    draft = draft.copy(autoFallbackToCustomAi = enabled)
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = accentColor),
                                modifier = Modifier.testTag("ai_auto_fallback_switch")
                            )
                        }
                    }
                } else {
                    if (selected == AiProviderType.CUSTOM_OPENAI) {
                        OutlinedTextField(
                            value = draft.customBaseUrl,
                            onValueChange = { draft = draft.copy(customBaseUrl = it) },
                            label = { Text("Endpoint URL (OpenAI-compatible)") },
                            placeholder = { Text("https://api.deepseek.com/v1/chat/completions") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_custom_url_input")
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "DeepSeek" to ("https://api.deepseek.com/v1/chat/completions" to "deepseek-chat"),
                                "Mistral" to ("https://api.mistral.ai/v1/chat/completions" to "mistral-small-latest"),
                                "Local Ollama" to ("http://10.0.2.2:11434/v1/chat/completions" to "llama3.2")
                            ).forEach { (presetLabel, pair) ->
                                FilterChip(
                                    selected = draft.customBaseUrl.equals(pair.first, ignoreCase = true),
                                    onClick = {
                                        haptics.tick()
                                        draft = draft.copy(customBaseUrl = pair.first, customModel = pair.second)
                                    },
                                    label = { Text(presetLabel) }
                                )
                            }
                        }
                    }

                    // API Key input (stored privately on device)
                    val currentKey = draft.apiKeyFor(selected)
                    OutlinedTextField(
                        value = currentKey,
                        onValueChange = { newVal ->
                            draft = when (selected) {
                                AiProviderType.GEMINI_API_KEY -> draft.copy(geminiApiKey = newVal)
                                AiProviderType.OPENAI -> draft.copy(openAiApiKey = newVal)
                                AiProviderType.ANTHROPIC -> draft.copy(anthropicApiKey = newVal)
                                AiProviderType.GROQ -> draft.copy(groqApiKey = newVal)
                                AiProviderType.OPENROUTER -> draft.copy(openRouterApiKey = newVal)
                                AiProviderType.CUSTOM_OPENAI -> draft.copy(customApiKey = newVal)
                                AiProviderType.FIREBASE_GEMINI -> draft
                            }
                        },
                        label = {
                            Text(
                                if (selected == AiProviderType.CUSTOM_OPENAI) "API Key (optional for local AI)"
                                else "${selected.shortLabel} API Key"
                            )
                        },
                        placeholder = { Text("Stored privately on this device only") },
                        singleLine = true,
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showApiKey = !showApiKey }) {
                                Icon(
                                    imageVector = if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showApiKey) "Hide API key" else "Show API key"
                                )
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_api_key_input")
                    )

                    // Model Name input + quick preset chips
                    val currentModel = when (selected) {
                        AiProviderType.GEMINI_API_KEY -> draft.geminiModel
                        AiProviderType.OPENAI -> draft.openAiModel
                        AiProviderType.ANTHROPIC -> draft.anthropicModel
                        AiProviderType.GROQ -> draft.groqModel
                        AiProviderType.OPENROUTER -> draft.openRouterModel
                        AiProviderType.CUSTOM_OPENAI -> draft.customModel
                        AiProviderType.FIREBASE_GEMINI -> selected.defaultModel
                    }
                    OutlinedTextField(
                        value = currentModel,
                        onValueChange = { newModel ->
                            draft = when (selected) {
                                AiProviderType.GEMINI_API_KEY -> draft.copy(geminiModel = newModel)
                                AiProviderType.OPENAI -> draft.copy(openAiModel = newModel)
                                AiProviderType.ANTHROPIC -> draft.copy(anthropicModel = newModel)
                                AiProviderType.GROQ -> draft.copy(groqModel = newModel)
                                AiProviderType.OPENROUTER -> draft.copy(openRouterModel = newModel)
                                AiProviderType.CUSTOM_OPENAI -> draft.copy(customModel = newModel)
                                AiProviderType.FIREBASE_GEMINI -> draft
                            }
                        },
                        label = { Text("Model ID") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_model_input")
                    )

                    val presets = modelPresetsFor(selected)
                    if (presets.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            presets.forEach { preset ->
                                FilterChip(
                                    selected = currentModel.trim().equals(preset, ignoreCase = true),
                                    onClick = {
                                        haptics.tick()
                                        draft = when (selected) {
                                            AiProviderType.GEMINI_API_KEY -> draft.copy(geminiModel = preset)
                                            AiProviderType.OPENAI -> draft.copy(openAiModel = preset)
                                            AiProviderType.ANTHROPIC -> draft.copy(anthropicModel = preset)
                                            AiProviderType.GROQ -> draft.copy(groqModel = preset)
                                            AiProviderType.OPENROUTER -> draft.copy(openRouterModel = preset)
                                            AiProviderType.CUSTOM_OPENAI -> draft.copy(customModel = preset)
                                            AiProviderType.FIREBASE_GEMINI -> draft
                                        }
                                    },
                                    label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }

                // Connection test status banner
                connectionTestStatus?.let { (ok, msg) ->
                    StatusBanner(ok = ok, message = msg)
                }

                // Test + Save Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.tick()
                            onTestConnection(draft)
                        },
                        enabled = !isTestingConnection && draft.isConfigured(draft.activeProvider),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("test_ai_connection_button")
                    ) {
                        if (isTestingConnection) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("Testing...")
                        } else {
                            Text("Test")
                        }
                    }

                    Button(
                        onClick = {
                            haptics.confirm()
                            onSaveConfig(draft)
                            onDismiss()
                        },
                        enabled = draft.isConfigured(draft.activeProvider),
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        modifier = Modifier
                            .weight(1.4f)
                            .heightIn(min = 48.dp)
                            .testTag("save_ai_provider_button")
                    ) {
                        Text("Save & Use AI", color = onAccent, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                // TAB 1: External AI Copy/Paste Bridge (Works with ANY AI app with zero API key!)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = accentColor.copy(alpha = 0.1f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Use ChatGPT, Gemini, Claude, or Any AI App",
                            style = MaterialTheme.typography.titleSmall,
                            color = accentColor,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "No API key required! 1) Copy your live ChronoSync prompt below. 2) Paste it into any AI app. 3) Paste the AI's JSON reply back here to edit anything in ChronoSync.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = bridgeRequest,
                    onValueChange = { bridgeRequest = it },
                    label = { Text("What do you want the external AI to change?") },
                    placeholder = { Text("e.g., Switch to dark mode, set College to Emerald, add Exam tomorrow 10 AM") },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bridge_request_input")
                )

                FilledTonalButton(
                    onClick = {
                        haptics.confirm()
                        val prompt = onBuildBridgePrompt(bridgeRequest)
                        clipboard.setText(AnnotatedString(prompt))
                        onShowNotice("Copied ChronoSync AI prompt! Paste into any AI app.")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("copy_external_ai_prompt_button")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("1. Copy Live Prompt for Any AI")
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "2. Paste AI JSON Reply",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                haptics.confirm()
                                val clipText = clipboard.getText()?.text.orEmpty()
                                if (clipText.isNotBlank()) {
                                    bridgeReplyJson = clipText
                                    showRawLargeJsonEditor = false
                                    triggerApplyJson(clipText)
                                } else {
                                    onShowNotice("Clipboard is empty")
                                }
                            },
                            enabled = !isApplyingBridge,
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                            modifier = Modifier
                                .weight(1.35f)
                                .heightIn(min = 48.dp)
                                .testTag("paste_and_apply_external_ai_json_button")
                        ) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = null, tint = onAccent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isApplyingBridge) "Applying..." else "Paste & Apply",
                                color = onAccent,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                haptics.tick()
                                val clipText = clipboard.getText()?.text.orEmpty()
                                if (clipText.isNotBlank()) {
                                    bridgeReplyJson = clipText
                                    showRawLargeJsonEditor = false
                                    bridgeStatus = null
                                } else {
                                    onShowNotice("Clipboard is empty")
                                }
                            },
                            enabled = !isApplyingBridge,
                            modifier = Modifier
                                .weight(0.95f)
                                .heightIn(min = 48.dp)
                                .testTag("paste_external_ai_json_button")
                        ) {
                            Text("Paste", maxLines = 1, softWrap = false)
                        }
                        if (bridgeReplyJson.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    haptics.tick()
                                    bridgeReplyJson = ""
                                    showRawLargeJsonEditor = false
                                    bridgeStatus = null
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("clear_external_ai_json_button")
                            ) {
                                Text("Clear", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                val isLargePayload = bridgeReplyJson.length > 1_200
                if (isLargePayload && !showRawLargeJsonEditor) {
                    val lineCount = remember(bridgeReplyJson) { bridgeReplyJson.count { it == '\n' } + 1 }
                    val sizeKb = remember(bridgeReplyJson) {
                        val kb = bridgeReplyJson.length / 1024.0
                        if (kb >= 1.0) "%.1f KB".format(kb) else "${bridgeReplyJson.length} chars"
                    }
                    val snippet = remember(bridgeReplyJson) {
                        bridgeReplyJson.trim().take(240).let {
                            if (bridgeReplyJson.trim().length > 240) "$it…" else it
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .testTag("bridge_large_json_preview_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Ready to apply ($sizeKb • $lineCount lines)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accentColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                                OutlinedButton(
                                    onClick = { showRawLargeJsonEditor = true },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("bridge_edit_raw_json_button")
                                ) {
                                    Text("Edit Raw", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Text(
                                text = snippet,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 4
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = bridgeReplyJson,
                        onValueChange = {
                            bridgeReplyJson = it
                            bridgeStatus = null
                        },
                        placeholder = { Text("{\"reply\": \"...\", \"actions\": [...]}") },
                        minLines = 4,
                        maxLines = 8,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bridge_paste_json_input")
                    )
                }

                bridgeStatus?.let { (ok, msg) ->
                    StatusBanner(ok = ok, message = msg)
                }

                Button(
                    onClick = {
                        haptics.confirm()
                        triggerApplyJson(bridgeReplyJson)
                    },
                    enabled = bridgeReplyJson.trim().isNotEmpty() && !isApplyingBridge,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("apply_external_ai_json_button")
                ) {
                    if (isApplyingBridge) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = onAccent, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Applying...", color = onAccent)
                    } else {
                        Text("Apply AI Changes Now", color = onAccent, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StatusBanner(ok: Boolean, message: String) {
    val color = if (ok) Color(0xFF10B981) else MaterialTheme.colorScheme.error
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.14f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = color
            )
        }
    }
}

private fun modelPresetsFor(provider: AiProviderType): List<String> = when (provider) {
    AiProviderType.FIREBASE_GEMINI -> emptyList()
    AiProviderType.GEMINI_API_KEY -> listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash")
    AiProviderType.OPENAI -> listOf("gpt-4o-mini", "gpt-4.1-mini", "gpt-4o")
    AiProviderType.ANTHROPIC -> listOf("claude-3-5-sonnet-latest", "claude-3-5-haiku-latest")
    AiProviderType.GROQ -> listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant")
    AiProviderType.OPENROUTER -> listOf(
        "google/gemini-2.5-flash",
        "openai/gpt-4o-mini",
        "anthropic/claude-3.5-sonnet",
        "deepseek/deepseek-chat"
    )
    AiProviderType.CUSTOM_OPENAI -> listOf("deepseek-chat", "mistral-small-latest", "llama3.2")
}
