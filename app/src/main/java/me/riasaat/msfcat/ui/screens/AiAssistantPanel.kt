package me.riasaat.msfcat.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.riasaat.msfcat.data.*

@Composable
fun AiAssistantPanel(
    aiResponse: String,
    isGenerating: Boolean,
    onPromptSubmit: (String) -> Unit,
    localNanoMode: Boolean,
    onLocalNanoModeToggle: (Boolean) -> Unit,
    models: List<OnDeviceModel> = emptyList(),
    selectedModelId: String? = null,
    onSelectModel: (String) -> Unit = {},
    onRefreshModels: () -> Unit = {},
    downloadState: ModelDownloadState = ModelDownloadState.Idle,
    onDownloadModel: (String) -> Unit = {}
) {
    var promptInput by remember { mutableStateOf("") }

    // Probe AICore for which on-device model variants are downloaded, once on entry.
    LaunchedEffect(Unit) { onRefreshModels() }

    val quickPrompts = listOf(
        "Explain SMB Buffer Overflows",
        "Explain Pass-the-Hash Pivots",
        "IDS Rules to intercept SMB exploits",
        "Remediation checklist windows host"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(12.dp)
    ) {
        // TOP CONTROL BAR: HYBRID CLOUD / NANO OPERATION SELECTION BOX
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp))
        ) {
            val isCompact = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600
            if (isCompact) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = "AI Core",
                            tint = if (localNanoMode) Color(0xFF64FFDA) else Color(0xFFFFB74D),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = if (localNanoMode) "On-Device Gemma 4 Â· AICore NPU" else "Offline Lab Templates",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (localNanoMode) 
                            "Runs Gemma 4 (E2B) on the device NPU via Android AICore. Prompts never leave the device."
                        else 
                            "Using bundled offline educational templates â€” no model inference.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "On-Device AI: ",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Switch(
                            checked = localNanoMode,
                            onCheckedChange = { onLocalNanoModeToggle(it) }
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1.5f)) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = "AI Core",
                            tint = if (localNanoMode) Color(0xFF64FFDA) else Color(0xFFFFB74D),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (localNanoMode) "On-Device Gemma 4 Â· AICore NPU" else "Offline Lab Templates",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (localNanoMode) 
                                    "Runs Gemma 4 (E2B) on the device NPU via Android AICore. Prompts never leave the device."
                                else 
                                    "Using bundled offline educational templates â€” no model inference.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    
                    // Switch button
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            "On-Device AI: ",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Switch(
                            checked = localNanoMode,
                            onCheckedChange = { onLocalNanoModeToggle(it) }
                        )
                    }
                }
            }
        }

        // ON-DEVICE MODEL PICKER â€” list downloaded + downloadable variants, with live download UI.
        val visibleModels = models.filter { !it.isUnavailable }
        Spacer(modifier = Modifier.height(12.dp))
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp))
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "ON-DEVICE MODELS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = { onRefreshModels() }, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Re-scan AICore models",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (visibleModels.isEmpty()) {
                    Text(
                        "No on-device models available. Enroll this device in the AICore Developer Preview (Galaxy S25/S26) to download Gemma 4.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val anyDownloading = downloadState is ModelDownloadState.Downloading
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        visibleModels.forEach { m ->
                            val ds = downloadState
                            val isThisDownloading = ds is ModelDownloadState.Downloading && ds.modelId == m.id
                            val isThisFailed = ds is ModelDownloadState.Failed && ds.modelId == m.id
                            val selected = m.id == selectedModelId

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.label, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Text(
                                        m.statusLabel,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                when {
                                    m.isDownloaded -> FilterChip(
                                        selected = selected,
                                        onClick = { onSelectModel(m.id) },
                                        label = { Text(if (selected) "Active" else "Select", fontSize = 11.sp) },
                                        leadingIcon = if (selected) {
                                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                        } else null
                                    )
                                    isThisDownloading -> Text(
                                        "Downloadingâ€¦",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    m.isDownloadable -> Button(
                                        onClick = { onDownloadModel(m.id) },
                                        enabled = !anyDownloading,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Download", fontSize = 11.sp)
                                    }
                                }
                            }

                            if (isThisDownloading) {
                                val mb = (ds as ModelDownloadState.Downloading).downloadedBytes / 1_000_000.0
                                Spacer(modifier = Modifier.height(4.dp))
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text(
                                    String.format("%.1f MB downloaded", mb),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isThisFailed) {
                                Text(
                                    "Download failed: ${(ds as ModelDownloadState.Failed).message}",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // CENTER COLUMN: RENDER SCREEN (Markdown Styled Console Tutor Card Layout)
        Card(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                Text(
                    text = "ADELAIDE CYBER TUTOR FEEDBACK",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(
                            brush = androidx.compose.ui.graphics.Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF1E2530),
                                    Color(0xFF121212)
                                )
                            ),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    if (isGenerating) {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "Thinking...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (aiResponse.isBlank()) {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "Ask Adelaide Lab Companion a question or explain a module to build study highlights.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            item {
                                // Super basic Markdown styled visual blocks render
                                val paragraphs = aiResponse.split("\n")
                                paragraphs.forEach { p ->
                                    val cleanText = p.trim()
                                    if (cleanText.isNotBlank()) {
                                        when {
                                            cleanText.startsWith("### ") -> {
                                                Text(
                                                    text = cleanText.removePrefix("### "),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                                                )
                                            }
                                            cleanText.startsWith("## ") || cleanText.startsWith("# ") -> {
                                                Text(
                                                    text = cleanText.removePrefix("## ").removePrefix("# "),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(top = 16.dp, bottom = 6.dp)
                                                )
                                            }
                                            cleanText.startsWith("- ") || cleanText.startsWith("* ") -> {
                                                Row(modifier = Modifier.padding(start = 8.dp, top = 2.dp, bottom = 2.dp)) {
                                                    Text("â€¢ ", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                                    Text(
                                                        text = cleanText.substring(2),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            else -> {
                                                Text(
                                                    text = cleanText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.padding(vertical = 4.dp),
                                                    lineHeight = 17.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // QUICK CHEAT PACKET SELECTIONS ROW
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(quickPrompts) { q ->
                AssistChip(
                    onClick = {
                        onPromptSubmit(q)
                    },
                    label = { Text(q, fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Help, contentDescription = null, modifier = Modifier.size(12.dp)) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // PROMPT INPUT AND SEND BAR
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = promptInput,
                onValueChange = { promptInput = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Ask about cybersecurity concepts, exploits or defense mitigations...") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedContainerColor = MaterialTheme.colorScheme.surface
                )
            )

            IconButton(
                onClick = {
                    if (promptInput.isNotBlank()) {
                        onPromptSubmit(promptInput)
                        promptInput = ""
                    }
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary)
                    .size(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

