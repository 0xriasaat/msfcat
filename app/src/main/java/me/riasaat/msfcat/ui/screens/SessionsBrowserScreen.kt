package me.riasaat.msfcat.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.riasaat.msfcat.data.*
import kotlinx.coroutines.launch

@Composable
fun SessionsBrowserScreen(
    sessions: List<ActiveSession>,
    selectedSessionId: String,
    onSessionSelect: (String) -> Unit,
    onSendCommand: (String, String) -> Unit,
    onSwitchToTerminal: (String) -> Unit,
    onImportNmapContent: (String) -> Unit,
    savedScripts: List<RcScript> = emptyList(),
    onRunResource: suspend (sessionId: String, body: String) -> String = { _, _ -> "" }
) {
    val coroutineScope = rememberCoroutineScope()
    val activeSession = sessions.find { it.id == selectedSessionId }
    // MSF reports the type as e.g. "meterpreter" / "shell"; match loosely so casing or
    // extra qualifiers (and the repo's own contains-based logic) stay consistent.
    fun isMeterpreterType(type: String) = type.contains("meterpreter", ignoreCase = true)

    var selectedBrowseTab by remember { mutableStateOf(0) } // 0: SysInfo, 1: File Browser, 2: Processes, 3: Micro-Console
    var showNmapImportDialog by remember { mutableStateOf(false) }

    val isCompact = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600

    // Real Meterpreter-backed filesystem + process browser state.
    val sessionId = activeSession?.id
    val isMeterpreterSession = activeSession?.let { isMeterpreterType(it.type) } == true
    var currentPath by remember(sessionId) { mutableStateOf("") }
    var fsEntries by remember(sessionId) { mutableStateOf<List<FsEntry>>(emptyList()) }
    var fsBusy by remember(sessionId) { mutableStateOf(false) }
    var processes by remember(sessionId) { mutableStateOf<List<ProcEntry>>(emptyList()) }
    var procBusy by remember(sessionId) { mutableStateOf(false) }

    var migrationStatusMsg by remember { mutableStateOf("") }
    var fileActionMsg by remember { mutableStateOf("") }

    // Run-resource-script-on-session dialog state.
    var showRcDialog by remember { mutableStateOf(false) }
    var rcRunning by remember { mutableStateOf(false) }
    var rcOutput by remember { mutableStateOf<String?>(null) }

    fun loadFiles(path: String) {
        val id = sessionId ?: return
        coroutineScope.launch {
            fsBusy = true
            if (path.isBlank()) {
                val pwd = MsfRepository.runSessionCommand(id, "pwd").lines()
                    .map { it.trim() }.lastOrNull { it.isNotEmpty() && !it.startsWith("[-]") }
                if (!pwd.isNullOrBlank()) currentPath = pwd
            }
            val target = currentPath
            val arg = if (target.isBlank()) "" else " \"$target\""
            val out = MsfRepository.runSessionCommand(id, "ls$arg")
            fsEntries = parseLsOutput(out)
            fsBusy = false
        }
    }

    fun loadProcesses() {
        val id = sessionId ?: return
        coroutineScope.launch {
            procBusy = true
            processes = parsePsOutput(MsfRepository.runSessionCommand(id, "ps"))
            procBusy = false
        }
    }

    // Auto-load the active tab's data from the live session.
    LaunchedEffect(sessionId, selectedBrowseTab, isMeterpreterSession) {
        if (sessionId != null && isMeterpreterSession) {
            when (selectedBrowseTab) {
                1 -> loadFiles(currentPath)
                2 -> loadProcesses()
            }
        }
    }

    // Left navigation card - lists active sockets
    val sessionsListCard = @Composable { modifier: Modifier ->
        Card(
            modifier = modifier,
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111422))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "ACTIVE INTERACTIVE GATEWAYS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "COMPROMISED SESSIONS",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }

                    // Nmap import trigger button
                    Button(
                        onClick = { showNmapImportDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Lan,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Nmap Import", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (sessions.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No active sessions yet.\nSessions opened here or directly in msfconsole appear automatically (refreshed every few seconds while connected).",
                            color = Color.Gray,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(sessions) { sess ->
                            val isSelected = sess.id == selectedSessionId
                            val isMeterpreter = isMeterpreterType(sess.type)

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                        else Color(0xFF1E2235).copy(alpha = 0.4f)
                                    )
                                    .border(
                                        1.dp,
                                        if (isSelected) MaterialTheme.colorScheme.primary else Color(0xFF262A3F),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { onSessionSelect(sess.id) }
                                    .padding(12.dp)
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = if (isMeterpreter) Icons.Default.BugReport else Icons.Default.Terminal,
                                                contentDescription = null,
                                                tint = if (isMeterpreter) Color(0xFF81C784) else Color(0xFF64B5F6),
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Session #${sess.id}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(
                                                    if (isMeterpreter) Color(0xFF2E7D32)
                                                    else Color(0xFF1565C0)
                                                )
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = sess.type.uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 8.sp,
                                                color = Color.White
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    Text(
                                        text = "Target Address: ${sess.targetHostIp}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.LightGray
                                    )

                                    Text(
                                        text = "Tunnel Route: ${sess.tunnelString}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 8.sp,
                                        color = Color.Gray
                                    )

                                    Spacer(modifier = Modifier.height(10.dp))

                                    // Session action button
                                    Button(
                                        onClick = {
                                            if (isMeterpreter) {
                                                onSessionSelect(sess.id)
                                            } else {
                                                // Automatically select in console terminal and redirect
                                                onSwitchToTerminal(sess.id)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isMeterpreter) Color(0xFF1B5E20) else Color(0xFF0D47A1)
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                        contentPadding = PaddingValues(vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isMeterpreter) Icons.Default.FolderOpen else Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = Color.White
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isMeterpreter) "Browse Meterpreter Session" else "Multiplex Terminal Shell",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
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

    // Right Meterpreter interactive dashboard card
    val meterpreterDetailsCard = @Composable { modifier: Modifier ->
        Card(
            modifier = modifier,
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0C0E17))
        ) {
            if (activeSession == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Icon(
                            Icons.Default.Dns,
                            contentDescription = null,
                            tint = Color.DarkGray,
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "SELECT AN ACTIVE METERPRETER GATEWAY",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.Gray,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Meterpreter provides PhD students complete GUI filesystem discovery, credential exfiltration, and telemetry control interfaces.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.DarkGray,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            } else if (!isMeterpreterType(activeSession.type)) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.Terminal,
                            contentDescription = null,
                            tint = Color(0xFF1565C0),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "STANDARD RETRO REVERSE SHELL ACTIVE",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Standard reverse TCP shells do not support visual file explorer dashboards. Please click 'Multiplex Terminal Shell' to run console payloads.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray,
                            modifier = Modifier.padding(horizontal = 24.dp).padding(top = 4.dp),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { onSwitchToTerminal(activeSession.id) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1565C0))
                        ) {
                            Text("Spawn Session terminal console")
                        }
                    }
                }
            } else {
                // Interactive Meterpreter payload manager layout
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header detail info
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF141829))
                            .padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2E7D32).copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.BugReport,
                                    contentDescription = null,
                                    tint = Color(0xFF4CAF50),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Meterpreter Session: #${activeSession.id}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Text(
                                    text = "Endpoint target: ${activeSession.targetHostIp} â€¢ socket: ${activeSession.tunnelString}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.LightGray,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            OutlinedButton(
                                onClick = { showRcDialog = true },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.PlaylistPlay, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Run Script", fontSize = 11.sp)
                            }
                        }
                    }

                    // Modern selector Tabs
                    TabRow(
                        selectedTabIndex = selectedBrowseTab,
                        containerColor = Color(0xFF101322),
                        contentColor = MaterialTheme.colorScheme.primary
                    ) {
                        listOf(
                            Triple("SysInfo", Icons.Default.Computer, 0),
                            Triple("Filesystem", Icons.Default.FolderOpen, 1),
                            Triple("Processes", Icons.Default.FormatListNumbered, 2),
                            Triple("Payload Console", Icons.Default.Terminal, 3)
                        ).forEach { (label, icon, idx) ->
                            Tab(
                                selected = selectedBrowseTab == idx,
                                onClick = { selectedBrowseTab = idx },
                                icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                text = { Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }

                    // Main tab details content
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        when (selectedBrowseTab) {
                            0 -> {
                                // System Information panel
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        text = "TARGET SYSTEMS CONFIG telemetry",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF80DEEA),
                                        fontWeight = FontWeight.Bold
                                    )

                                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                        Card(
                                            modifier = Modifier.weight(1f),
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFF161A2A))
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Text("Target Endpoint", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                                                Text(
                                                    activeSession.targetHostIp.ifBlank { "Unknown host" },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                                Text(
                                                    "Session #${activeSession.id} Â· ${activeSession.type}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.LightGray
                                                )
                                            }
                                        }

                                        Card(
                                            modifier = Modifier.weight(1.5f),
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFF161A2A))
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Text("Live Tunnel", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = Color(0xFF4CAF50), modifier = Modifier.size(14.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        activeSession.tunnelString.ifBlank { activeSession.localHostInfo },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF81C784),
                                                        fontFamily = FontFamily.Monospace
                                                    )
                                                }
                                                Text(
                                                    "Run sysinfo / getuid in the console below for full host & privilege details.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.LightGray
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "INTERACTIVE METERPRETER PAYLOAD MACROS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF80DEEA),
                                        fontWeight = FontWeight.Bold
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                onSendCommand(activeSession.id, "hashdump")
                                                migrationStatusMsg = "Sent 'hashdump' to session #${activeSession.id}. Output appears in the Payload Console tab."
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE57373)),
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Dump Hashes", fontSize = 11.sp)
                                        }

                                        Button(
                                            onClick = {
                                                onSendCommand(activeSession.id, "screenshot")
                                                migrationStatusMsg = "Sent 'screenshot' to session #${activeSession.id}. Output appears in the Payload Console tab."
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4DB6AC)),
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Screenshot", fontSize = 11.sp)
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                onSendCommand(activeSession.id, "run autoroute -p")
                                                migrationStatusMsg = "Sent 'run autoroute -p' (print pivot routes). Output appears in the Payload Console tab."
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD4E157)),
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Icon(Icons.Default.Hub, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.Black)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Pivot Routes", fontSize = 11.sp, color = Color.Black)
                                        }

                                        Button(
                                            onClick = {
                                                onSendCommand(activeSession.id, "getuid")
                                                migrationStatusMsg = "Sent 'getuid'. Output appears in the Payload Console tab."
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF78909C)),
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Icon(Icons.Default.AssignmentTurnedIn, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Get UID", fontSize = 11.sp)
                                        }
                                    }

                                    if (migrationStatusMsg.isNotEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF263238))
                                                .padding(10.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFF81D4FA), modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = migrationStatusMsg,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color(0xFFB3E5FC)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            1 -> {
                                // Filesystem tab â€” live Meterpreter `ls` of the target.
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            IconButton(
                                                onClick = {
                                                    val parent = currentPath.trimEnd('/', '\\')
                                                        .substringBeforeLast('/').substringBeforeLast('\\')
                                                    currentPath = if (parent.isBlank()) currentPath else parent
                                                    loadFiles(currentPath)
                                                },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(Icons.Default.ArrowUpward, contentDescription = "Up", tint = Color(0xFFFFD54F), modifier = Modifier.size(16.dp))
                                            }
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = currentPath.ifBlank { "(loadingâ€¦)" },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                color = Color.White,
                                                maxLines = 1
                                            )
                                        }

                                        if (fsBusy) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        } else {
                                            Button(
                                                onClick = { loadFiles(currentPath) },
                                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(12.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Refresh", fontSize = 10.sp)
                                            }
                                        }
                                    }

                                    HorizontalDivider()

                                    if (fsEntries.isEmpty() && !fsBusy) {
                                        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                            Text("No entries (or non-listable path). Tap Refresh.",
                                                style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                                        }
                                    } else {
                                        LazyColumn(
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f).padding(top = 8.dp)
                                        ) {
                                            items(fsEntries) { entry ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .border(1.dp, Color(0xFF1E2235), RoundedCornerShape(8.dp))
                                                        .background(Color(0xFF07090F))
                                                        .clickable(enabled = entry.isDir) {
                                                            val sep = if (currentPath.contains('\\')) "\\" else "/"
                                                            currentPath = currentPath.trimEnd('/', '\\') + sep + entry.name
                                                            loadFiles(currentPath)
                                                        }
                                                        .padding(10.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                        Icon(
                                                            imageVector = if (entry.isDir) Icons.Default.Folder else Icons.Default.Description,
                                                            contentDescription = null,
                                                            tint = if (entry.isDir) Color(0xFFFFD54F) else Color.LightGray,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(entry.name, style = MaterialTheme.typography.bodySmall, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                                                            Text(
                                                                if (entry.isDir) "directory" else "${entry.size} bytes",
                                                                style = MaterialTheme.typography.labelSmall, color = Color.Gray
                                                            )
                                                        }
                                                    }

                                                    if (!entry.isDir) {
                                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                            Button(
                                                                onClick = {
                                                                    val id = sessionId ?: return@Button
                                                                    val sep = if (currentPath.contains('\\')) "\\" else "/"
                                                                    val full = currentPath.trimEnd('/', '\\') + sep + entry.name
                                                                    coroutineScope.launch {
                                                                        fileActionMsg = "Downloading ${entry.name} to MSF hostâ€¦"
                                                                        val out = MsfRepository.runSessionCommand(id, "download \"$full\"")
                                                                        fileActionMsg = out.lines().lastOrNull { it.isNotBlank() } ?: "download sent."
                                                                    }
                                                                },
                                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                                                                contentPadding = PaddingValues(horizontal = 8.dp),
                                                                shape = RoundedCornerShape(4.dp)
                                                            ) {
                                                                Text("Download", fontSize = 9.sp)
                                                            }

                                                            IconButton(
                                                                onClick = {
                                                                    val id = sessionId ?: return@IconButton
                                                                    val sep = if (currentPath.contains('\\')) "\\" else "/"
                                                                    val full = currentPath.trimEnd('/', '\\') + sep + entry.name
                                                                    coroutineScope.launch {
                                                                        val out = MsfRepository.runSessionCommand(id, "rm \"$full\"")
                                                                        fileActionMsg = out.lines().lastOrNull { it.isNotBlank() } ?: "Deleted ${entry.name}."
                                                                        loadFiles(currentPath)
                                                                    }
                                                                },
                                                                modifier = Modifier.size(24.dp)
                                                            ) {
                                                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF5350), modifier = Modifier.size(14.dp))
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (fileActionMsg.isNotEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 6.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color(0xFF2E3B1B))
                                                .padding(8.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF99CC33), modifier = Modifier.size(12.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(fileActionMsg, style = MaterialTheme.typography.labelSmall, color = Color(0xFFE6F2CC))
                                            }
                                        }
                                    }
                                }
                            }

                            2 -> {
                                // Processes manager tab â€” live Meterpreter `ps`.
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "LIVE REMOTE PROCESS LIST",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF80DEEA),
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (procBusy) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        } else {
                                            Button(
                                                onClick = { loadProcesses() },
                                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(12.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Refresh", fontSize = 10.sp)
                                            }
                                        }
                                    }

                                    if (processes.isEmpty() && !procBusy) {
                                        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                            Text("No process data. Tap Refresh.",
                                                style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                                        }
                                    } else {
                                        LazyColumn(
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            items(processes) { proc ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .border(1.dp, Color(0xFF1E2235), RoundedCornerShape(8.dp))
                                                        .background(Color(0xFF0A0C16))
                                                        .padding(8.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "PID: ${proc.pid}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontFamily = FontFamily.Monospace,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFF80DEEA),
                                                            modifier = Modifier.width(64.dp)
                                                        )
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(proc.name.ifBlank { "(unknown)" }, style = MaterialTheme.typography.bodySmall, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                                                            if (proc.user.isNotBlank())
                                                                Text("Owner: ${proc.user}", style = MaterialTheme.typography.labelSmall, color = Color.LightGray, maxLines = 1)
                                                        }
                                                    }

                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Button(
                                                            onClick = {
                                                                val id = sessionId ?: return@Button
                                                                coroutineScope.launch {
                                                                    val out = MsfRepository.runSessionCommand(id, "kill ${proc.pid}")
                                                                    migrationStatusMsg = out.lines().lastOrNull { it.isNotBlank() } ?: "Sent kill ${proc.pid}."
                                                                    loadProcesses()
                                                                }
                                                            },
                                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF5350)),
                                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                                            shape = RoundedCornerShape(4.dp)
                                                        ) {
                                                            Text("Kill", fontSize = 9.sp)
                                                        }

                                                        if (proc.pid != "0" && proc.pid != "4") {
                                                            Button(
                                                                onClick = {
                                                                    val id = sessionId ?: return@Button
                                                                    coroutineScope.launch {
                                                                        migrationStatusMsg = "Migrating into PID ${proc.pid} (${proc.name})â€¦"
                                                                        val out = MsfRepository.runSessionCommand(id, "migrate ${proc.pid}")
                                                                        migrationStatusMsg = out.lines().lastOrNull { it.isNotBlank() } ?: "Sent migrate ${proc.pid}."
                                                                    }
                                                                },
                                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3F51B5)),
                                                                contentPadding = PaddingValues(horizontal = 8.dp),
                                                                shape = RoundedCornerShape(4.dp)
                                                            ) {
                                                                Text("Migrate", fontSize = 9.sp)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            3 -> {
                                // Micro session terminal console inputs
                                var customCmd by remember { mutableStateOf("") }
                                Column {
                                    LazyColumn(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .background(Color(0xFF04060A), RoundedCornerShape(8.dp))
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        items(activeSession.logs.takeLast(15)) { line ->
                                            Text(
                                                text = line.text,
                                                color = when (line.type) {
                                                    ConsoleLineType.SYSTEM -> Color(0xFFE2B0FF)
                                                    ConsoleLineType.SUCCESS -> Color(0xFF81C784)
                                                    ConsoleLineType.ERROR -> Color(0xFFEF5350)
                                                    ConsoleLineType.INPUT -> Color(0xFFFFF176)
                                                    else -> Color(0xFFB0BEC5)
                                                },
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = customCmd,
                                            onValueChange = { customCmd = it },
                                            modifier = Modifier.weight(1f),
                                            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                                            placeholder = { Text("meterpreter > help", fontSize = 11.sp) },
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedTextColor = Color.White,
                                                unfocusedTextColor = Color.LightGray
                                            )
                                        )

                                        Button(
                                            onClick = {
                                                if (customCmd.isNotBlank()) {
                                                    onSendCommand(activeSession.id, customCmd)
                                                    customCmd = ""
                                                }
                                            }
                                        ) {
                                            Text("Send")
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF08090E))
    ) {
        if (isCompact) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f)) {
                    sessionsListCard(Modifier.fillMaxSize().padding(12.dp))
                }
                Box(modifier = Modifier.weight(1.3f)) {
                    meterpreterDetailsCard(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp))
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                sessionsListCard(Modifier.weight(1f).fillMaxHeight())
                meterpreterDetailsCard(Modifier.weight(1.5f).fillMaxHeight())
            }
        }

        // Animated Dialog for Nmap raw importing
        if (showNmapImportDialog) {
            var nmapLog by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showNmapImportDialog = false },
                title = { Text("Import Nmap Scan Results") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Paste raw Nmap XML (nmap -oX) here. It is sent to the connected MSF database via db.import_data, which extracts hosts, OS, ports and services into the current workspace.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = nmapLog,
                            onValueChange = { nmapLog = it },
                            modifier = Modifier.fillMaxWidth().height(150.dp),
                            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                            placeholder = { Text("Paste XML or raw text reports here...") }
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (nmapLog.isNotBlank()) {
                                onImportNmapContent(nmapLog)
                                showNmapImportDialog = false
                            }
                        }
                    ) {
                        Text("Parse & Import")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showNmapImportDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Run-resource-script-on-session dialog.
        if (showRcDialog && activeSession != null) {
            var rcBody by remember { mutableStateOf("") }
            var scriptMenu by remember { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { showRcDialog = false },
                title = { Text("Run Script on #${activeSession.id}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Each line runs as a Meterpreter command on this session.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (savedScripts.isNotEmpty()) {
                            Box {
                                OutlinedButton(onClick = { scriptMenu = true }) {
                                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp)); Text("Load saved script", fontSize = 11.sp)
                                }
                                DropdownMenu(expanded = scriptMenu, onDismissRequest = { scriptMenu = false }) {
                                    savedScripts.forEach { s ->
                                        DropdownMenuItem(text = { Text(s.name) }, onClick = { rcBody = s.body; scriptMenu = false })
                                    }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = rcBody, onValueChange = { rcBody = it },
                            label = { Text("commands (one per line)") },
                            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                            modifier = Modifier.fillMaxWidth().height(180.dp)
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !rcRunning && rcBody.isNotBlank(),
                        onClick = {
                            rcRunning = true
                            val sid = activeSession.id
                            val body = rcBody
                            coroutineScope.launch {
                                val out = onRunResource(sid, body)
                                rcRunning = false
                                showRcDialog = false
                                rcOutput = out
                            }
                        }
                    ) {
                        if (rcRunning) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White); Spacer(Modifier.width(8.dp)) }
                        Text("Run")
                    }
                },
                dismissButton = { TextButton(onClick = { showRcDialog = false }) { Text("Cancel") } }
            )
        }

        rcOutput?.let { out ->
            AlertDialog(
                onDismissRequest = { rcOutput = null },
                title = { Text("Script Output") },
                text = {
                    Text(out, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace,
                        modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()))
                },
                confirmButton = { TextButton(onClick = { rcOutput = null }) { Text("Close") } }
            )
        }
    }
}

/** One entry from a Meterpreter `ls` listing. */
data class FsEntry(val name: String, val size: String, val isDir: Boolean)

/** One row from a Meterpreter `ps` listing. */
data class ProcEntry(val pid: String, val name: String, val user: String)

/**
 * Parse Meterpreter `ls` output. Format is roughly:
 *   Mode              Size   Type  Last modified              Name
 *   100666/rw-rw-rw-  262144 fil   2020-01-01 00:00:00 +0000  sam
 * We locate the first all-digit token (Size), read the Type token after it, and take the
 * last whitespace token as the Name. Robust enough for lab listings.
 */
fun parseLsOutput(out: String): List<FsEntry> =
    out.lines().mapNotNull { raw ->
        val line = raw.trim()
        if (line.isEmpty()) return@mapNotNull null
        if (line.startsWith("Listing:") || line.startsWith("===") || line.startsWith("---")) return@mapNotNull null
        if (line.startsWith("Mode") && line.contains("Name")) return@mapNotNull null
        if (line.startsWith("[-]") || line.startsWith("[*]")) return@mapNotNull null
        val tokens = line.split(Regex("\\s+"))
        if (tokens.size < 3) return@mapNotNull null
        val sizeIdx = tokens.indexOfFirst { it.toLongOrNull() != null }
        if (sizeIdx < 0) return@mapNotNull null
        val type = tokens.getOrNull(sizeIdx + 1)?.lowercase() ?: ""
        val isDir = type.startsWith("dir")
        val name = tokens.last()
        if (name == "." || name == "..") return@mapNotNull null
        FsEntry(name = name, size = tokens[sizeIdx], isDir = isDir)
    }

/**
 * Parse Meterpreter `ps` output. Columns: PID PPID Name Arch Session User Path.
 * Name and User can be absent/contain spaces, so we take PID = first numeric token,
 * Name = 3rd token (best effort), User = a token containing a domain separator or the 6th.
 */
fun parsePsOutput(out: String): List<ProcEntry> =
    out.lines().mapNotNull { raw ->
        val line = raw.trim()
        if (line.isEmpty()) return@mapNotNull null
        if (line.startsWith("Process") || line.startsWith("===") || line.startsWith("---")) return@mapNotNull null
        if (line.startsWith("[-]") || line.startsWith("[*]")) return@mapNotNull null
        val tokens = line.split(Regex("\\s+"))
        val pid = tokens.getOrNull(0) ?: return@mapNotNull null
        if (pid.toIntOrNull() == null) return@mapNotNull null
        val name = tokens.getOrNull(2) ?: ""
        val user = tokens.firstOrNull { it.contains('\\') }
            ?: tokens.drop(3).firstOrNull { it.toIntOrNull() == null && !it.startsWith("x") } ?: ""
        ProcEntry(pid = pid, name = name, user = user)
    }

