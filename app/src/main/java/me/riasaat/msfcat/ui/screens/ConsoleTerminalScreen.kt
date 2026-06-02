package me.riasaat.msfcat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.riasaat.msfcat.data.*
import kotlinx.coroutines.launch

@Composable
fun ConsoleTerminalScreen(
    consoles: List<MsfConsoleInstance>,
    selectedConsoleId: String,
    onSelectConsole: (String) -> Unit,
    onCreateConsole: (String, Int) -> Unit,
    onDeleteConsole: (String) -> Unit,
    onSendConsoleCommand: (String, String) -> Unit,

    sessions: List<ActiveSession>,
    selectedSessionId: String,
    onSelectSession: (String) -> Unit,
    onSendCommand: (String, String) -> Unit,
    onAskAiToSummarizeLogs: (String) -> Unit
) {
    // We will track whether we current focus on a CONSOLE or a SESSION
    var focusedIsConsole by remember { mutableStateOf(true) }
    var spawnType by remember { mutableStateOf("Standard") }
    var spawnCount by remember { mutableStateOf(1) }
    var showMultiplexerInCompact by remember { mutableStateOf(false) }

    val activeConsole = consoles.find { it.id == selectedConsoleId }
    val activeSession = sessions.find { it.id == selectedSessionId }

    // Auto-align focus if something changes or is initial
    LaunchedEffect(consoles, sessions) {
        if (focusedIsConsole) {
            if (activeConsole == null && consoles.isNotEmpty()) {
                onSelectConsole(consoles.first().id)
            }
        } else {
            if (activeSession == null && sessions.isNotEmpty()) {
                onSelectSession(sessions.first().id)
            }
        }
    }

    val consoleScrollState = rememberLazyListState()
    val sessionScrollState = rememberLazyListState()

    // Auto-scroll msfconsole
    LaunchedEffect(activeConsole?.logs?.size) {
        if (activeConsole != null && activeConsole.logs.isNotEmpty()) {
            consoleScrollState.animateScrollToItem(activeConsole.logs.size - 1)
        }
    }

    // Auto-scroll session
    LaunchedEffect(activeSession?.logs?.size) {
        if (activeSession != null && activeSession.logs.isNotEmpty()) {
            sessionScrollState.animateScrollToItem(activeSession.logs.size - 1)
        }
    }

    val isCompact = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600

    val leftMultiplexerPanel = @Composable { modifier: Modifier ->
        Card(
            modifier = modifier,
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp))
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header standard consoles
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "METASPLOIT FRAMEWORK",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Consoles CLI (msfconsole)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = { onCreateConsole("Standard", 1) },
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                contentColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add New Console", modifier = Modifier.size(16.dp))
                        }
                    }
                }

                // List of Consoles
                items(consoles) { console ->
                    val isSelected = focusedIsConsole && console.id == selectedConsoleId
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                            )
                            .border(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                focusedIsConsole = true
                                showMultiplexerInCompact = false
                                onSelectConsole(console.id)
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Laptop,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = console.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (console.activeModulePath != null) "Selected: ${console.activeModulePath.substringAfterLast("/")}" else "Ready (Idle prompt)",
                                        fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (consoles.size > 1) {
                                IconButton(
                                    onClick = { onDeleteConsole(console.id) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Close Console",
                                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // ==================== MULTI-CONSOLE PROVISIONING HUB ====================
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), RoundedCornerShape(12.dp)),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp).copy(alpha = 0.5f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    "PROVISIONING OPTIONS",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            
                            Spacer(modifier = Modifier.height(6.dp))
                            
                            Text("CONSOLE ROLE / PRESET TYPE:", fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf("Standard", "Exploit", "Scanner", "Post").forEach { type ->
                                    val isSelected = spawnType == type
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(
                                                if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                                            )
                                            .border(
                                                1.dp,
                                                if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                                RoundedCornerShape(6.dp)
                                            )
                                            .clickable { spawnType = type }
                                            .padding(vertical = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = type,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("SPAWN COUNT:", fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(top = 2.dp)
                                    ) {
                                        listOf(1, 2, 3, 5).forEach { cnt ->
                                            val isSelected = spawnCount == cnt
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 24.dp, height = 18.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(
                                                        if (isSelected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)
                                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (isSelected) MaterialTheme.colorScheme.secondary else Color.Transparent,
                                                        RoundedCornerShape(4.dp)
                                                    )
                                                    .clickable { spawnCount = cnt },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "x$cnt",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }

                                Button(
                                    onClick = { 
                                        onCreateConsole(spawnType, spawnCount) 
                                        showMultiplexerInCompact = false
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(10.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("Spawn", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Interactive targets titles
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "POST-EXPLOITATION SHIELDS",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF00E676),
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Interactive Tunnels (${sessions.size})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (sessions.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color(0xFF263238).copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF030407))
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    Icons.Default.Security,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "0 Compromised Post-Exploit Tunnels Open",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Type 'exploit' in an exploit console to spin up interactive meterpreter tunnels.",
                                    fontSize = 8.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                        }
                    }
                } else {
                    items(sessions) { sess ->
                        val isSelected = !focusedIsConsole && sess.id == selectedSessionId
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.secondary else Color.Transparent,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    focusedIsConsole = false
                                    showMultiplexerInCompact = false
                                    onSelectSession(sess.id)
                                }
                                .padding(10.dp)
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (sess.type == "meterpreter") Icons.Default.BugReport else Icons.Default.Terminal,
                                            contentDescription = null,
                                            tint = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Session ${sess.id}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(
                                                if (sess.type == "meterpreter") Color(0xFF2E7D32)
                                                else Color(0xFF1565C0)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = sess.type.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 7.sp,
                                            color = Color.White
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Target IP: ${sess.targetHostIp}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Telemetry at bottom
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .background(Color(0xFF00E676))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("LAB SECURITY STATUS: SECURE", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color(0xFF00E676))
                        }
                        Text(
                            "DISCOVERED: ${MsfRepository.workspaces.value.sumOf { it.hosts.size }} HOSTS",
                            fontSize = 8.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    val rightTerminalCanvas = @Composable { modifier: Modifier ->
        Column(modifier = modifier) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .border(1.dp, Color(0xFF242A39), RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF07090F))
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Armitage Console Multiplexer Tab Bar
                    val totalConsolesCount = consoles.size
                    val activeConsoleIndex = consoles.indexOfFirst { it.id == selectedConsoleId }
                    val activeSessionIndex = sessions.indexOfFirst { it.id == selectedSessionId }

                    // Safety checks to ensure we never have an index-out-of-bounds selection
                    var isFocusedConsole = focusedIsConsole
                    if (!isFocusedConsole && (sessions.isEmpty() || activeSessionIndex == -1)) {
                        isFocusedConsole = true
                    }
                    if (isFocusedConsole && (consoles.isEmpty() || activeConsoleIndex == -1)) {
                        if (consoles.isNotEmpty()) {
                            isFocusedConsole = true
                        } else if (sessions.isNotEmpty()) {
                            isFocusedConsole = false
                        }
                    }

                    val totalTabs = consoles.size + sessions.size
                    val selectedIndex = if (isFocusedConsole) {
                        if (activeConsoleIndex >= 0) activeConsoleIndex else 0
                    } else {
                        if (activeSessionIndex >= 0) totalConsolesCount + activeSessionIndex else 0
                    }.coerceIn(0, (totalTabs - 1).coerceAtLeast(0))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF030407)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isCompact) {
                            IconButton(
                                onClick = { showMultiplexerInCompact = true },
                                modifier = Modifier.padding(start = 6.dp).size(36.dp)
                            ) {
                                Icon(
                                    Icons.Default.Menu,
                                    contentDescription = "Show Multiplexer Layout",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        ScrollableTabRow(
                            selectedTabIndex = selectedIndex,
                            modifier = Modifier.weight(1f),
                            containerColor = Color.Transparent,
                            contentColor = MaterialTheme.colorScheme.primary,
                            edgePadding = 6.dp,
                            divider = {},
                            indicator = { tabPositions ->
                                if (tabPositions.isNotEmpty()) {
                                    val safeIndex = selectedIndex.coerceIn(0, tabPositions.lastIndex)
                                    TabRowDefaults.SecondaryIndicator(
                                        modifier = Modifier.then(
                                            with(TabRowDefaults) {
                                                Modifier.tabIndicatorOffset(tabPositions[safeIndex])
                                            }
                                        )
                                    )
                                }
                            }
                        ) {
                            consoles.forEachIndexed { idx, console ->
                                val selected = isFocusedConsole && console.id == selectedConsoleId
                                Tab(
                                    selected = selected,
                                    onClick = {
                                        focusedIsConsole = true
                                        onSelectConsole(console.id)
                                    },
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Terminal,
                                                contentDescription = null,
                                                modifier = Modifier.size(12.dp),
                                                tint = if (selected) MaterialTheme.colorScheme.primary else Color.Gray
                                            )
                                            Text(
                                                text = console.name,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (selected) Color.White else Color.Gray
                                            )
                                            if (consoles.size > 1) {
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = "Close Module",
                                                    modifier = Modifier
                                                        .size(12.dp)
                                                        .clickable { onDeleteConsole(console.id) },
                                                    tint = if (selected) Color.White.copy(alpha = 0.6f) else Color.Gray.copy(alpha = 0.4f)
                                                )
                                            }
                                        }
                                    }
                                )
                            }
                            sessions.forEachIndexed { idx, sess ->
                                val selected = !isFocusedConsole && sess.id == selectedSessionId
                                Tab(
                                    selected = selected,
                                    onClick = {
                                        focusedIsConsole = false
                                        onSelectSession(sess.id)
                                    },
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.BugReport,
                                                contentDescription = null,
                                                modifier = Modifier.size(12.dp),
                                                tint = if (selected) MaterialTheme.colorScheme.secondary else Color.Gray
                                            )
                                            Text(
                                                text = "Sess ${sess.id}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (selected) Color.White else Color.Gray
                                            )
                                        }
                                    }
                                )
                            }
                        }

                        // Tab Spawner Button (Armitage-style quick-preset spinup)
                        var creatorExpanded by remember { mutableStateOf(false) }
                        Box(modifier = Modifier.padding(end = 8.dp)) {
                            IconButton(
                                onClick = { creatorExpanded = true },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.AddCircle,
                                    contentDescription = "Provision New Console Instance",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = creatorExpanded,
                                onDismissRequest = { creatorExpanded = false },
                                modifier = Modifier.background(Color(0xFF0C101F)).border(1.dp, Color(0xFF1E2841), RoundedCornerShape(8.dp))
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Standard msfconsole", fontSize = 11.sp, color = Color.White) },
                                    leadingIcon = { Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary) },
                                    onClick = {
                                        onCreateConsole("Standard", 1)
                                        creatorExpanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Exploit Runner Console", fontSize = 11.sp, color = Color.White) },
                                    leadingIcon = { Icon(Icons.Default.BugReport, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFFEF5350)) },
                                    onClick = {
                                        onCreateConsole("Exploit", 1)
                                        creatorExpanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Network Scanner Console", fontSize = 11.sp, color = Color.White) },
                                    leadingIcon = { Icon(Icons.Default.Dns, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFF29B6F6)) },
                                    onClick = {
                                        onCreateConsole("Scanner", 1)
                                        creatorExpanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Post-Exploit Console", fontSize = 11.sp, color = Color.White) },
                                    leadingIcon = { Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFF00E676)) },
                                    onClick = {
                                        onCreateConsole("Post", 1)
                                        creatorExpanded = false
                                    }
                                )
                                HorizontalDivider(color = Color(0xFF1E2841))
                                DropdownMenuItem(
                                    text = { Text("Spawn 3x Consoles", fontSize = 11.sp, color = Color.White) },
                                    leadingIcon = { Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFFCE93D8)) },
                                    onClick = {
                                        onCreateConsole("Standard", 3)
                                        creatorExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = Color(0xFF141A29), thickness = 1.dp)

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (focusedIsConsole && activeConsole != null) {
                    // ============================== RENDER MSFCONSOLE TERMINAL ==============================
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                    ) {
                        if (isCompact) {
                            TextButton(
                                onClick = { showMultiplexerInCompact = true },
                                modifier = Modifier.padding(bottom = 4.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFF00E676))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Back to Multiplexer", color = Color(0xFF00E676))
                            }
                        }

                        // msfconsole top bar details
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "METASPLOIT FRAMEWORK CLIENT CONSOLE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (activeConsole.activeModulePath != null) "Selected: ${activeConsole.activeModulePath}" else "No active module loaded. Use 'search' / 'use'.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF90A4AE),
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            
                            Button(
                                onClick = {
                                    val logStr = activeConsole.logs.joinToString("\n") { it.text }
                                    onAskAiToSummarizeLogs("analyze console logs:\n" + logStr)
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Analyze", fontSize = 10.sp)
                            }
                        }

                        // Terminal Log Stream content
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .background(Color(0xFF030407), RoundedCornerShape(12.dp))
                                .border(1.dp, Color(0xFF141A29), RoundedCornerShape(12.dp))
                                .padding(10.dp)
                        ) {
                            LazyColumn(
                                state = consoleScrollState,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(activeConsole.logs) { line ->
                                    Text(
                                        text = line.text,
                                        style = androidx.compose.ui.text.TextStyle(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            lineHeight = 14.sp,
                                            fontWeight = if (line.type == ConsoleLineType.INPUT) FontWeight.Bold else FontWeight.Normal,
                                            color = when (line.type) {
                                                ConsoleLineType.SUCCESS -> Color(0xFF00E676)
                                                ConsoleLineType.ERROR -> Color(0xFFEF5350)
                                                ConsoleLineType.INPUT -> Color(0xFF29B6F6)
                                                ConsoleLineType.SYSTEM -> Color(0xFFFFEE58)
                                                else -> Color(0xFFECEFF1)
                                            }
                                        ),
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // msfconsole Prompt input row
                        var consoleInput by remember(activeConsole.id) { mutableStateOf("") }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = activeConsole.currentPrompt,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = if (activeConsole.activeModulePath != null) Color(0xFFEF5350) else Color(0xFFECEFF1)
                            )

                            OutlinedTextField(
                                value = consoleInput,
                                onValueChange = { consoleInput = it },
                                modifier = Modifier.weight(1f),
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = Color.White
                                ),
                                placeholder = {
                                    Text(
                                        "try: 'help', 'search eternalblue', 'use 0', 'set RHOSTS', 'run'",
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(8.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    unfocusedContainerColor = Color(0xFF030407),
                                    focusedContainerColor = Color(0xFF030407),
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = Color(0xFF141A29)
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = {
                                    if (consoleInput.isNotBlank()) {
                                        onSendConsoleCommand(activeConsole.id, consoleInput)
                                        consoleInput = ""
                                    }
                                })
                            )

                            IconButton(
                                onClick = {
                                    if (consoleInput.isNotBlank()) {
                                        onSendConsoleCommand(activeConsole.id, consoleInput)
                                        consoleInput = ""
                                    }
                                },
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                                    .size(40.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                } else if (!focusedIsConsole && activeSession != null) {
                    // ============================== RENDER INTERACTIVE SESSION TERMINAL (METERPRETER) ==============================
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                    ) {
                        if (isCompact) {
                            TextButton(
                                onClick = { showMultiplexerInCompact = true },
                                modifier = Modifier.padding(bottom = 4.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFF00E676))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Back to Multiplexer", color = Color(0xFF00E676))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "SECURE INTERACTIVE SHELL - OPT_SESSION ${activeSession.id}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF00E676),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Tunnel: ${activeSession.tunnelString}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF90A4AE),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp
                                )
                            }
                            
                            Button(
                                onClick = {
                                    val fullLog = activeSession.logs.joinToString("\n") { it.text }
                                    onAskAiToSummarizeLogs("analyze remote session logs:\n" + fullLog)
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Analyze Logs", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                            }
                        }

                        // Terminal Log stream container
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .background(Color(0xFF030407), RoundedCornerShape(12.dp))
                                .border(1.dp, Color(0xFF141A29), RoundedCornerShape(12.dp))
                                .padding(10.dp)
                        ) {
                            LazyColumn(
                                state = sessionScrollState,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(activeSession.logs) { line ->
                                    Text(
                                        text = line.text,
                                        style = androidx.compose.ui.text.TextStyle(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            lineHeight = 14.sp,
                                            fontWeight = if (line.type == ConsoleLineType.INPUT) FontWeight.Bold else FontWeight.Normal,
                                            color = when (line.type) {
                                                ConsoleLineType.SUCCESS -> Color(0xFF00E676)
                                                ConsoleLineType.ERROR -> Color(0xFFEF5350)
                                                ConsoleLineType.INPUT -> Color(0xFF29B6F6)
                                                ConsoleLineType.SYSTEM -> Color(0xFFFFEE58)
                                                else -> Color(0xFFECEFF1)
                                            }
                                        ),
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Input field for session
                        var sessCmdInput by remember(activeSession.id) { mutableStateOf("") }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "meterpreter >",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF29B6F6)
                            )

                            OutlinedTextField(
                                value = sessCmdInput,
                                onValueChange = { sessCmdInput = it },
                                modifier = Modifier.weight(1f),
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = Color.White
                                ),
                                placeholder = {
                                    Text(
                                        "try: 'help', 'sysinfo', 'getuid', 'hashdump', 'screenshot'",
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(8.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    unfocusedContainerColor = Color(0xFF030407),
                                    focusedContainerColor = Color(0xFF030407),
                                    focusedBorderColor = MaterialTheme.colorScheme.secondary,
                                    unfocusedBorderColor = Color(0xFF141A29)
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = {
                                    if (sessCmdInput.isNotBlank()) {
                                        onSendCommand(activeSession.id, sessCmdInput)
                                        sessCmdInput = ""
                                    }
                                })
                            )

                            IconButton(
                                onClick = {
                                    if (sessCmdInput.isNotBlank()) {
                                        onSendCommand(activeSession.id, sessCmdInput)
                                        sessCmdInput = ""
                                    }
                                },
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.secondary)
                                    .size(40.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                } else {
                    // Empty focused state placeholder
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.Terminal,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = Color(0xFF263238)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Select an active console on the left multiplexer panel to begin testing.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF546E7A)
                            )
                        }
                    }
                }
            }
        }
    }
}
}

    if (isCompact) {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            if (showMultiplexerInCompact) {
                leftMultiplexerPanel(
                    Modifier
                        .fillMaxSize()
                        .padding(10.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                )
            } else {
                rightTerminalCanvas(
                    Modifier
                        .fillMaxSize()
                        .padding(10.dp)
                )
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            leftMultiplexerPanel(
                Modifier
                    .width(330.dp)
                    .fillMaxHeight()
                    .padding(10.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            )
            rightTerminalCanvas(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(vertical = 10.dp, horizontal = 4.dp)
            )
        }
    }
}

