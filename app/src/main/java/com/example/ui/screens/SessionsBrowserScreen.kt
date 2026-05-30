package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import com.example.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun SessionsBrowserScreen(
    sessions: List<ActiveSession>,
    selectedSessionId: String,
    onSessionSelect: (String) -> Unit,
    onSendCommand: (String, String) -> Unit,
    onSwitchToTerminal: (String) -> Unit,
    onImportNmapContent: (String) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val activeSession = sessions.find { it.id == selectedSessionId }

    var selectedBrowseTab by remember { mutableStateOf(0) } // 0: SysInfo, 1: File Browser, 2: Processes, 3: Micro-Console
    var showNmapImportDialog by remember { mutableStateOf(false) }

    val isCompact = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600

    // Simulated file explorer state
    var currentPath by remember { mutableStateOf("C:\\Windows\\System32\\config") }
    val simulatedFiles = remember {
        mutableStateListOf(
            "sam.hive" to "262 KB",
            "system.hive" to "4096 KB",
            "security.hive" to "512 KB",
            "passwords.txt" to "12 KB",
            "lsass_dump.dmp" to "41250 KB",
            "backdoor_payload.exe" to "1024 KB"
        )
    }

    // Simulated process list state
    val simulatedProcesses = remember {
        mutableStateListOf(
            Triple("0", "[System Process]", "SYSTEM"),
            Triple("4", "System", "SYSTEM"),
            Triple("420", "lsass.exe", "SYSTEM"),
            Triple("688", "svchost.exe", "SYSTEM"),
            Triple("1124", "explorer.exe", "Administrator"),
            Triple("3152", "httpd.exe", "SYSTEM"),
            Triple("4101", "cmd.exe", "Administrator")
        )
    }

    var migrationStatusMsg by remember { mutableStateOf("") }
    var fileActionMsg by remember { mutableStateOf("") }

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
                            text = "No active interactive sessions.\nLaunch exploit exploits on topology targets to obtain system gateways.",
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
                            val isMeterpreter = sess.type == "meterpreter"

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
            } else if (activeSession.type != "meterpreter") {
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
                            Column {
                                Text(
                                    text = "Meterpreter Session: #${activeSession.id}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Text(
                                    text = "Endpoint target: ${activeSession.targetHostIp} • socket: ${activeSession.tunnelString}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.LightGray,
                                    fontFamily = FontFamily.Monospace
                                )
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
                                                Text("OS Architecture", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                                                Text("Windows Server 2012 R2 Standard", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Color.White)
                                                Text("x64 kernel (6.2 Build 9200)", style = MaterialTheme.typography.labelSmall, color = Color.LightGray)
                                            }
                                        }

                                        Card(
                                            modifier = Modifier.weight(1.5f),
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFF161A2A))
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Text("Administrative Identity UID", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFF4CAF50), modifier = Modifier.size(14.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("NT AUTHORITY\\SYSTEM", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Color(0xFF81C784))
                                                }
                                                Text("Status: Escaled full administrative SYSTEM root privileges", style = MaterialTheme.typography.labelSmall, color = Color.LightGray)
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
                                                coroutineScope.launch {
                                                    migrationStatusMsg = "Executing simulated SAM registry hash extraction..."
                                                    delay(1200)
                                                    onSendCommand(activeSession.id, "hashdump")
                                                    migrationStatusMsg = "Decrypted administrator database! Credentials exfiltrated to workspace locker successfully."
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE57373)),
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Extract SAM Hashes", fontSize = 11.sp)
                                        }

                                        Button(
                                            onClick = {
                                                coroutineScope.launch {
                                                    migrationStatusMsg = "Querying graphic device buffers from target endpoint window managers..."
                                                    delay(1000)
                                                    onSendCommand(activeSession.id, "screenshot")
                                                    migrationStatusMsg = "Captured visual user desktop frames securely on Workspace Evidence Locker."
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4DB6AC)),
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Sniff Screenshot", fontSize = 11.sp)
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                coroutineScope.launch {
                                                    migrationStatusMsg = "Building Socks dynamic route forwarding via target gateway tunnel..."
                                                    delay(1000)
                                                    onSendCommand(activeSession.id, "pivoting")
                                                    migrationStatusMsg = "Subnet boundary compromised. Virtual core routes expanded on network matrix topology!"
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD4E157)),
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Icon(Icons.Default.Hub, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.Black)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Establish Pivot Tunnel", fontSize = 11.sp, color = Color.Black)
                                        }

                                        Button(
                                            onClick = {
                                                coroutineScope.launch {
                                                    migrationStatusMsg = "Initiating defensive audit report summarization of system vulnerabilities..."
                                                    delay(800)
                                                    migrationStatusMsg = "Syllabus summary compiled for reference. PhD Security Assessment updated."
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF78909C)),
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Icon(Icons.Default.AssignmentTurnedIn, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Forensic Audit summary", fontSize = 11.sp)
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
                                // Filesystem tab
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Icon(Icons.Default.Folder, contentDescription = null, tint = Color(0xFFFFD54F), modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = currentPath,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                color = Color.White,
                                                maxLines = 1
                                            )
                                        }

                                        Button(
                                            onClick = {
                                                simulatedFiles.add("phd_assessment_${UUID.randomUUID().toString().take(4)}.json" to "4.2 KB")
                                                fileActionMsg = "Payload injected successfully: uploaded file into directory $currentPath"
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(12.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Upload File", fontSize = 10.sp)
                                        }
                                    }

                                    HorizontalDivider()

                                    LazyColumn(
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f).padding(top = 8.dp)
                                    ) {
                                        items(simulatedFiles) { (filename, size) ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .border(1.dp, Color(0xFF1E2235), RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF07090F))
                                                    .padding(10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = if (filename.contains("hive") || filename.contains("dump")) Icons.Default.GridOn
                                                        else if (filename.contains("txt")) Icons.Default.Description
                                                        else Icons.Default.PlayForWork,
                                                        contentDescription = null,
                                                        tint = Color.LightGray,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Column {
                                                        Text(filename, style = MaterialTheme.typography.bodySmall, color = Color.White, fontWeight = FontWeight.Bold)
                                                        Text("File size: $size", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                                                    }
                                                }

                                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Button(
                                                        onClick = {
                                                            MsfRepository.addEvidence(
                                                                title = "Meterpreter file exfiltration: $filename",
                                                                type = "Shell Hash",
                                                                data = "Simulated Base64 payload block regarding target host configuration parameter.",
                                                                examinerNotes = "Visual exfiltrated database files inside node container paths."
                                                            )
                                                            fileActionMsg = "Successfully exfiltrated $filename. File downloaded to Workspace Evidence Locker!"
                                                        },
                                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                                        shape = RoundedCornerShape(4.dp)
                                                    ) {
                                                        Text("Download", fontSize = 9.sp)
                                                    }

                                                    IconButton(
                                                        onClick = {
                                                            simulatedFiles.removeIf { it.first == filename }
                                                            fileActionMsg = "Permanently deleted and wiped target file index: $filename"
                                                        },
                                                        modifier = Modifier.size(24.dp)
                                                    ) {
                                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF5350), modifier = Modifier.size(14.dp))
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
                                // Processes manager tab
                                Column {
                                    Text(
                                        text = "LIVE REMOTE RUNNING PROCESS LIST DATA",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF80DEEA),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(bottom = 6.dp)
                                    )

                                    LazyColumn(
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        items(simulatedProcesses) { (pid, name, u) ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .border(1.dp, Color(0xFF1E2235), RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF0A0C16))
                                                    .padding(8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = "PID: $pid",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontFamily = FontFamily.Monospace,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF80DEEA),
                                                        modifier = Modifier.width(60.dp)
                                                    )
                                                    Column {
                                                        Text(name, style = MaterialTheme.typography.bodySmall, color = Color.White, fontWeight = FontWeight.Bold)
                                                        Text("Owner: $u", style = MaterialTheme.typography.labelSmall, color = Color.LightGray)
                                                    }
                                                }

                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    // Kill Process CTA
                                                    Button(
                                                        onClick = {
                                                            simulatedProcesses.removeIf { it.first == pid }
                                                            migrationStatusMsg = "Terminated process $name successfully (SIGKILL PID #$pid)."
                                                        },
                                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF5350)),
                                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                                        shape = RoundedCornerShape(4.dp)
                                                    ) {
                                                        Text("Kill", fontSize = 9.sp)
                                                    }

                                                    // Migrate context to explorer/lsass
                                                    if (pid != "0" && pid != "4") {
                                                        Button(
                                                            onClick = {
                                                                coroutineScope.launch {
                                                                    migrationStatusMsg = "Injecting payload DLL into remote memory threads of $name ($pid)..."
                                                                    delay(1500)
                                                                    migrationStatusMsg = "Active migration complete! Operating securely inside hijacked remote thread matrix $name."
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
                            text = "Paste your raw Nmap CLI output or scan XML here. The PhD parser will automatically extract host nodes, OS types, CVE liabilities, and port protocols dynamically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            text = "Or choose a quick PHD-level simulation sweep template:",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    nmapLog = "Nmap scan report for PROD-APACHE-WEB\nPORT   STATE SERVICE VERSION\n80/tcp open  http    Apache HTTPD 2.4.48 (Debian)\nOS: Debian GNU/Linux"
                                },
                                shape = RoundedCornerShape(6.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263238))
                            ) {
                                Text("Web Server (Debian/Apache)", fontSize = 10.sp)
                            }

                            Button(
                                onClick = {
                                    nmapLog = "Nmap scan report for PROD-DB-WIN\nPORT    STATE SERVICE      VERSION\n445/tcp  open  microsoft-ds Active Directory SMB\n1433/tcp open  ms-sql-s     Microsoft SQL Server 2016\nOS: Windows Server 2016"
                                },
                                shape = RoundedCornerShape(6.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263238))
                            ) {
                                Text("AD & Database (Windows Server)", fontSize = 10.sp)
                            }
                        }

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
    }
}
