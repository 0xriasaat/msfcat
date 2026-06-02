package me.riasaat.msfcat.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import android.widget.Toast
import me.riasaat.msfcat.data.GeneratedPayload
import me.riasaat.msfcat.data.Listener
import me.riasaat.msfcat.data.MsfRepository
import me.riasaat.msfcat.data.PayloadGenOptions
import me.riasaat.msfcat.data.PayloadHostState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListenersScreen(
    listeners: List<Listener>,
    onCreateListener: (name: String, payload: String, port: Int, lhost: String, autoCommands: List<String>) -> Unit,
    onToggleListener: (String) -> Unit,
    onDeleteListener: (String) -> Unit,
    onEditListener: (id: String, name: String, payload: String, port: Int, lhost: String, autoCommands: List<String>) -> Unit = { _, _, _, _, _, _ -> },
    savedScripts: List<me.riasaat.msfcat.data.RcScript> = emptyList(),
    availablePayloads: List<String> = emptyList(),
    availableEncoders: List<String> = emptyList(),
    generatedPayloads: List<GeneratedPayload> = emptyList(),
    payloadGenInProgress: Boolean = false,
    onGeneratePayload: (PayloadGenOptions) -> Unit = {},
    payloadHostState: PayloadHostState = PayloadHostState(),
    onHostPayload: (GeneratedPayload) -> Unit = {},
    onStopHostingPayload: () -> Unit = {}
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var showPayloadDialog by remember { mutableStateOf(false) }
    var editingListener by remember { mutableStateOf<Listener?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F111A)) // Dark Obsidian Base
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // HEADER BANNER
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "MULTIPLEXED MULTI-HANDLERS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "ACTIVE INBOUND LISTENERS",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Button(
                        onClick = { showCreateDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.wrapContentWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Listener", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { showPayloadDialog = true },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.wrapContentWidth()
                    ) {
                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Generate Payload", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // STATS ROW OVERVIEW
            val (totalCount, activeCount) = remember(listeners) {
                Pair(listeners.size, listeners.count { it.isRunning })
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF161A2A)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color(0xFF2B314E), RoundedCornerShape(12.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("TOTAL HANDLERS", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        Text("$totalCount", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Box(modifier = Modifier.width(1.dp).height(32.dp).background(Color(0xFF2B314E)))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("RUNNING STATUS", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        Text("$activeCount RUNNING", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color(0xFF81C784))
                    }
                    Box(modifier = Modifier.width(1.dp).height(32.dp).background(Color(0xFF2B314E)))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("TOTAL ATTACHED", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        Text("${listeners.sumOf { it.activePayloadsCount }} PAYLOADS", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color(0xFF82B1FF))
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (generatedPayloads.isNotEmpty()) {
                    item {
                        GeneratedPayloadCard(
                            gp = generatedPayloads.first(),
                            hostState = payloadHostState,
                            onHost = { onHostPayload(generatedPayloads.first()) },
                            onStopHosting = onStopHostingPayload
                        )
                    }
                }

                if (listeners.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillParentMaxWidth()
                                .fillParentMaxHeight(if (generatedPayloads.isEmpty()) 1f else 0.5f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF141724))
                                .border(1.dp, Color(0xFF23273D), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            Icons.Default.SettingsVoice,
                            contentDescription = null,
                            tint = Color.DarkGray,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No Active Inbound Sockets Configured",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Spawn secondary ports or add a multi-handler payload to intercept inbound targets.",
                            color = Color.Gray,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                        }
                    }
                } else {
                    items(listeners) { listener ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    if (listener.isRunning) Color(0xFF4CAF50).copy(alpha = 0.4f) else Color(0xFF2D334C),
                                    RoundedCornerShape(12.dp)
                                ),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF131623))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(if (listener.isRunning) Color(0xFF81C784) else Color(0xFFE57373))
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = listener.name,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(Color(0xFF252A41))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = (if (listener.lhost.isNotBlank()) "${listener.lhost}:" else "PORT: ") +
                                                            "${listener.port}/${listener.protocol.uppercase()}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color(0xFF80DEEA),
                                                        fontFamily = FontFamily.Monospace,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "Payload: ${listener.payload}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.LightGray,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { editingListener = listener }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = "Edit listener",
                                                tint = Color(0xFF82B1FF)
                                            )
                                        }
                                        // Running switcher
                                        IconButton(
                                            onClick = { onToggleListener(listener.id) }
                                        ) {
                                            Icon(
                                                imageVector = if (listener.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                contentDescription = "Toggle status",
                                                tint = if (listener.isRunning) Color(0xFFFFB74D) else Color(0xFF81C784)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteListener(listener.id) }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Terminate",
                                                tint = Color(0xFFE57373)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                HorizontalDivider(color = Color(0xFF23273D))
                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "CONNECTED PAYLOADS",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${listener.activePayloadsCount} connected clients",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White
                                        )
                                    }

                                    if (listener.associatedSessionIds.isNotEmpty()) {
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "MAPPED SESSIONS",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.LightGray,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = listener.associatedSessionIds.joinToString(", ") { "#$it" },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF81C784)
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = "Waiting for reverse callback...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.Gray,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Dialog for creating active custom session listeners
        if (showCreateDialog) {
            ListenerConfigDialog(
                title = "Deploy Multi-Handler Network Listener",
                confirmLabel = "Deploy Socket",
                existing = null,
                availablePayloads = availablePayloads,
                savedScripts = savedScripts,
                onDismiss = { showCreateDialog = false },
                onConfirm = { name, payload, port, lhost, autoCmds ->
                    onCreateListener(name, payload, port, lhost, autoCmds)
                    showCreateDialog = false
                }
            )
        }

        editingListener?.let { lis ->
            ListenerConfigDialog(
                title = "Edit Listener",
                confirmLabel = "Update Listener",
                existing = lis,
                availablePayloads = availablePayloads,
                savedScripts = savedScripts,
                onDismiss = { editingListener = null },
                onConfirm = { name, payload, port, lhost, autoCmds ->
                    onEditListener(lis.id, name, payload, port, lhost, autoCmds)
                    editingListener = null
                }
            )
        }

        if (showPayloadDialog) {
            PayloadGenDialog(
                availablePayloads = availablePayloads,
                availableEncoders = availableEncoders,
                inProgress = payloadGenInProgress,
                onDismiss = { showPayloadDialog = false },
                onGenerate = { opts ->
                    onGeneratePayload(opts)
                    showPayloadDialog = false
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListenerConfigDialog(
    title: String,
    confirmLabel: String,
    existing: Listener?,
    availablePayloads: List<String>,
    savedScripts: List<me.riasaat.msfcat.data.RcScript>,
    onDismiss: () -> Unit,
    onConfirm: (name: String, payload: String, port: Int, lhost: String, autoCommands: List<String>) -> Unit
) {
    var listenerName by remember { mutableStateOf(existing?.name ?: "exploit/multi/handler") }
    var payloadSelected by remember { mutableStateOf(existing?.payload?.ifBlank { "windows/meterpreter/reverse_tcp" } ?: "windows/meterpreter/reverse_tcp") }
    var lhostInput by remember { mutableStateOf(existing?.lhost?.takeIf { it.isNotBlank() && it != "0.0.0.0" } ?: "") }
    var portInput by remember { mutableStateOf(existing?.port?.takeIf { it > 0 }?.toString() ?: "4444") }
    var autoCommandsText by remember { mutableStateOf(existing?.autoCommands?.joinToString("\n") ?: "") }
    var scriptMenuOpen by remember { mutableStateOf(false) }

    val payloadChoices = remember(availablePayloads) {
        val defaults = listOf(
            "windows/meterpreter/reverse_tcp",
            "windows/x64/meterpreter/reverse_tcp",
            "linux/x64/meterpreter/reverse_tcp",
            "php/meterpreter/reverse_tcp",
            "java/meterpreter/reverse_tcp",
            "android/meterpreter/reverse_tcp",
            "generic/shell_reverse_tcp"
        )
        if (availablePayloads.isNotEmpty()) availablePayloads else defaults
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Define the network socket specs below. The handler listens on LHOST:LPORT and auto-spawns sessions on compromise.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = listenerName,
                    onValueChange = { listenerName = it },
                    label = { Text("Handler Name (e.g. exploit/multi/handler)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Payload", style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                OutlinedTextField(
                    value = payloadSelected,
                    onValueChange = { payloadSelected = it },
                    label = { Text("PAYLOAD") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                SuggestionChipsRow(payloadChoices.take(12), payloadSelected) { payloadSelected = it }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = lhostInput,
                        onValueChange = { lhostInput = it },
                        label = { Text("LHOST (bind IP)") },
                        placeholder = { Text("0.0.0.0 (all)") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                    OutlinedTextField(
                        value = portInput,
                        onValueChange = { portInput = it.filter { c -> c.isDigit() } },
                        label = { Text("LPORT") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-run on session (rc)", style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    if (savedScripts.isNotEmpty()) {
                        Box {
                            TextButton(onClick = { scriptMenuOpen = true }) { Text("Load script", fontSize = 11.sp) }
                            DropdownMenu(expanded = scriptMenuOpen, onDismissRequest = { scriptMenuOpen = false }) {
                                savedScripts.forEach { s ->
                                    DropdownMenuItem(text = { Text(s.name) }, onClick = {
                                        autoCommandsText = s.body
                                        scriptMenuOpen = false
                                    })
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = autoCommandsText,
                    onValueChange = { autoCommandsText = it },
                    label = { Text("one command per line (meterpreter)") },
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    modifier = Modifier.fillMaxWidth().height(96.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val port = portInput.toIntOrNull() ?: 4444
                    val cmds = autoCommandsText.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
                    onConfirm(listenerName.trim(), payloadSelected.trim(), port, lhostInput.trim(), cmds)
                }
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeneratedPayloadCard(
    gp: GeneratedPayload,
    hostState: PayloadHostState,
    onHost: () -> Unit,
    onStopHosting: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val suggestedName = remember(gp.id) { MsfRepository.payloadFileName(gp) }
    val isHostingThis = hostState.active && hostState.payloadId == gp.id

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(MsfRepository.payloadBytes(gp)) }
                Toast.makeText(context, "Payload saved (${gp.sizeBytes} bytes)", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF80DEEA).copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF101A1C))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("LAST GENERATED PAYLOAD", style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF80DEEA), fontWeight = FontWeight.Bold)
                    Text(gp.payload, style = MaterialTheme.typography.bodyMedium,
                        color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = { clipboard.setText(AnnotatedString(gp.base64)) }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy Base64", tint = Color(0xFF80DEEA))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PayloadMetaChip("fmt: ${gp.format}")
                PayloadMetaChip("enc: ${gp.encoder}")
                PayloadMetaChip("${gp.sizeBytes} bytes")
                PayloadMetaChip(gp.timestamp)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0A0E0F))
                    .heightIn(max = 140.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp)
            ) {
                Text(
                    text = gp.preview,
                    color = Color(0xFF9CCC65),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { saveLauncher.launch(suggestedName) },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                if (isHostingThis) {
                    Button(
                        onClick = onStopHosting,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE57373)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Stop Hosting", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = onHost,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4DB6AC)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Host (HTTP)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (isHostingThis) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF0E2A22))
                        .border(1.dp, Color(0xFF4DB6AC).copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SERVING â€” target can download via:", fontSize = 9.sp,
                                color = Color(0xFF80CBC4), fontWeight = FontWeight.Bold)
                            Text(hostState.url, fontSize = 11.sp, color = Color.White,
                                fontFamily = FontFamily.Monospace)
                            Text("e.g.  wget ${hostState.url}", fontSize = 9.sp,
                                color = Color.Gray, fontFamily = FontFamily.Monospace)
                        }
                        IconButton(onClick = { clipboard.setText(AnnotatedString(hostState.url)) }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy URL", tint = Color(0xFF80CBC4))
                        }
                    }
                }
            } else if (hostState.error != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text("Host error: ${hostState.error}", fontSize = 10.sp, color = Color(0xFFE57373))
            }
        }
    }
}

@Composable
private fun PayloadMetaChip(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF1B2630))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, fontSize = 10.sp, color = Color(0xFF80DEEA), fontFamily = FontFamily.Monospace)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PayloadGenDialog(
    availablePayloads: List<String>,
    availableEncoders: List<String>,
    inProgress: Boolean,
    onDismiss: () -> Unit,
    onGenerate: (PayloadGenOptions) -> Unit
) {
    var payload by remember { mutableStateOf("windows/meterpreter/reverse_tcp") }
    var lhost by remember { mutableStateOf("") }
    var lport by remember { mutableStateOf("4444") }
    var format by remember { mutableStateOf("exe") }
    var encoder by remember { mutableStateOf("") }
    var iterations by remember { mutableStateOf("1") }
    var badChars by remember { mutableStateOf("") }
    var nopSled by remember { mutableStateOf("") }
    var template by remember { mutableStateOf("") }
    var keepTemplate by remember { mutableStateOf(false) }
    var extra by remember { mutableStateOf("") }

    val payloadSuggestions = remember(availablePayloads) {
        if (availablePayloads.isNotEmpty()) availablePayloads else listOf(
            "windows/meterpreter/reverse_tcp",
            "windows/x64/meterpreter/reverse_tcp",
            "linux/x86/meterpreter/reverse_tcp",
            "linux/x64/meterpreter/reverse_tcp",
            "php/meterpreter/reverse_tcp",
            "java/meterpreter/reverse_tcp",
            "android/meterpreter/reverse_tcp",
            "generic/shell_reverse_tcp"
        )
    }
    val formats = listOf("exe", "elf", "raw", "dll", "war", "psh", "python", "c", "hex", "vbscript", "macho", "apk", "jar")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Generate Payload (msfvenom)") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text("Datastore options are sent to the live msfrpcd via module.execute.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                OutlinedTextField(
                    value = payload, onValueChange = { payload = it },
                    label = { Text("PAYLOAD") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                SuggestionChipsRow(payloadSuggestions.take(12), payload) { payload = it }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = lhost, onValueChange = { lhost = it },
                        label = { Text("LHOST") }, singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lport, onValueChange = { lport = it },
                        label = { Text("LPORT") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Output Format", style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                SuggestionChipsRow(formats, format) { format = it }

                Text("Encoder (optional)", style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                OutlinedTextField(
                    value = encoder, onValueChange = { encoder = it },
                    label = { Text("Encoder e.g. x86/shikata_ga_nai") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (availableEncoders.isNotEmpty()) {
                    SuggestionChipsRow(availableEncoders.take(8), encoder) { encoder = it }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = iterations, onValueChange = { iterations = it },
                        label = { Text("Iterations") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = nopSled, onValueChange = { nopSled = it },
                        label = { Text("NOP Sled") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = badChars, onValueChange = { badChars = it },
                    label = { Text("Bad Chars e.g. \\x00\\x0a") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = template, onValueChange = { template = it },
                    label = { Text("Template path (on MSF host)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = keepTemplate, onCheckedChange = { keepTemplate = it })
                    Text("Keep template working", fontSize = 12.sp, color = Color.LightGray)
                }
                OutlinedTextField(
                    value = extra, onValueChange = { extra = it },
                    label = { Text("Extra KEY=VALUE (space separated)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !inProgress,
                onClick = {
                    onGenerate(
                        PayloadGenOptions(
                            payload = payload.trim(),
                            lhost = lhost.trim(),
                            lport = lport.trim(),
                            format = format.trim(),
                            encoder = encoder.trim(),
                            iterations = iterations.trim(),
                            badChars = badChars.trim(),
                            nopSledSize = nopSled.trim(),
                            template = template.trim(),
                            keepTemplate = keepTemplate,
                            extraOptions = extra.trim()
                        )
                    )
                }
            ) {
                if (inProgress) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text("Generate")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuggestionChipsRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        options.forEach { opt ->
            val isSel = selected == opt
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isSel) MaterialTheme.colorScheme.primary else Color(0xFF263238))
                    .clickable { onSelect(opt) }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(opt, fontSize = 10.sp, color = if (isSel) Color.White else Color.LightGray,
                    fontFamily = FontFamily.Monospace)
            }
        }
    }
}

