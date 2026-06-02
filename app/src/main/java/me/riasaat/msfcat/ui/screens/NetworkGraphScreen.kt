package me.riasaat.msfcat.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.riasaat.msfcat.data.*
import kotlinx.coroutines.launch

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun NetworkGraphScreen(
    workspace: Workspace?,
    onHostPositionChanged: (String, Float, Float) -> Unit,
    onHostActionClick: (Host, String) -> Unit, // Actions: "scan", "exploit", "shell", "pivot"
    onScanRequest: (target: String, profile: String) -> Unit = { _, _ -> },
    onOpenModule: (modulePath: String, targetIp: String) -> Unit = { _, _ -> }
) {
    val coroutineScope = rememberCoroutineScope()
    var selectedHost by remember { mutableStateOf<Host?>(null) }
    var viewMode by remember { mutableStateOf(0) } // 0 = Map, 1 = List

    // Scan dialog + Find-Attacks dialog state.
    var showScanDialog by remember { mutableStateOf(false) }
    var attacksForHost by remember { mutableStateOf<Host?>(null) }
    var attackResults by remember { mutableStateOf<List<MetasploitModule>?>(null) } // null = loading
    
    // Track hosts coordinate list so we can draw connecting wires effortlessly
    val hostsList = workspace?.hosts ?: emptyList()

    val density = LocalDensity.current

    // Remember local positions to avoid flooding stateflow & recomposing during active drag
    val hostPositions = remember(hostsList) {
        mutableStateMapOf<String, Pair<Float, Float>>().apply {
            hostsList.forEach { host ->
                put(host.id, Pair(host.xPos, host.yPos))
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F111A)) // Dark Obsidian Base
    ) {
        if (viewMode == 0) {
            // RADIAL DEEP INTUITIVE CYBER GRID CANVAS BACKDROP
            Canvas(modifier = Modifier.fillMaxSize()) {
                val gridSpacing = 40.dp.toPx()
                val pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 8f), 0f)
                
                // Draw grid points
                for (x in 0..size.width.toInt() step gridSpacing.toInt()) {
                    for (y in 0..size.height.toInt() step gridSpacing.toInt()) {
                        drawCircle(
                            color = Color(0xFF1E2235),
                            radius = 2f,
                            center = Offset(x.toFloat(), y.toFloat())
                        )
                    }
                }

                // Draw Subnet network borders (e.g. 10.150.21.0/24 subnet loop)
                drawCircle(
                    color = Color(0xFF00E676).copy(alpha = 0.05f),
                    radius = 360f,
                    center = Offset(size.width / 2.2f, size.height / 2f),
                    style = Stroke(
                        width = 2f,
                        pathEffect = pathEffect
                    )
                )

                // Draw Armitage-style wires joining all active network nodes
                if (hostsList.size >= 2) {
                    for (i in 0 until hostsList.size - 1) {
                        val fromHost = hostsList[i]
                        val toHost = hostsList[i + 1]
                        
                        // Connected pivot checks
                        val hasPivotChannel = fromHost.isPivoted || toHost.isPivoted
                        val isLineCompromised = fromHost.activeSessionId != null && toHost.activeSessionId != null

                        val fromPos = hostPositions[fromHost.id] ?: Pair(fromHost.xPos, fromHost.yPos)
                        val toPos = hostPositions[toHost.id] ?: Pair(toHost.xPos, toHost.yPos)

                        // Draw wires perfectly aligned centered regardless of density
                        val startX = with(density) { (fromPos.first + 85f).dp.toPx() }
                        val startY = with(density) { (fromPos.second + 80f).dp.toPx() }
                        val endX = with(density) { (toPos.first + 85f).dp.toPx() }
                        val endY = with(density) { (toPos.second + 80f).dp.toPx() }

                        drawLine(
                            color = when {
                                isLineCompromised -> Color(0xFFE53935).copy(alpha = 0.6f) // compromised path
                                hasPivotChannel -> Color(0xFF00E676).copy(alpha = 0.8f) // routing pivot
                                else -> Color(0xFF3F51B5).copy(alpha = 0.4f) // standard scanned route
                            },
                            start = Offset(startX, startY),
                            end = Offset(endX, endY),
                            strokeWidth = if (hasPivotChannel) 5f else 3f,
                            pathEffect = if (hasPivotChannel) null else pathEffect
                        )
                    }
                }
            }

            // RE-DESIGNED UNIFIED HEADER CARD: Combines Subnet Indicator & View selectors into a single responsive container
            Card(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(12.dp)
                    .border(1.dp, Color(0xFF2B314E), RoundedCornerShape(12.dp)),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF161A2A).copy(alpha = 0.95f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "SUBNET WORKSPACE MATRIX",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF80DEEA),
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        )
                        Text(
                            text = "${workspace?.name ?: "(no workspace)"} Â· ${hostsList.size} host(s)",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = Color.White,
                            fontSize = 10.sp
                        )
                    }

                    Button(
                        onClick = { showScanDialog = true },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E3A8A), contentColor = Color.White),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Default.WifiTethering, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Scan", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier
                            .background(Color(0xFF0F111A), RoundedCornerShape(8.dp))
                            .border(1.dp, Color(0xFF2B314E), RoundedCornerShape(8.dp))
                            .padding(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (viewMode == 0) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .clickable { viewMode = 0 }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Topology Map",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (viewMode == 0) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (viewMode == 1) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .clickable { viewMode = 1 }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Node List",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (viewMode == 1) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }

            // Instruction badge
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
                    .background(Color(0xFF161A2A).copy(alpha = 0.9f), RoundedCornerShape(8.dp))
                    .border(1.dp, Color(0xFF2B314E), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    "Touch-Drag targets to arrange live network topology structure",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // DRAGGABLE HOSTS NODES VIEWPORTS
            hostsList.forEach { host ->
                val isHostCompromised = host.activeSessionId != null
                val isHostSelected = host.id == selectedHost?.id
                val currentPos = hostPositions[host.id] ?: Pair(host.xPos, host.yPos)

                Box(
                    modifier = Modifier
                        .offset(x = currentPos.first.dp, y = currentPos.second.dp)
                        .pointerInput(host.id) {
                            detectDragGestures(
                                onDragEnd = {
                                    val finalPos = hostPositions[host.id] ?: Pair(host.xPos, host.yPos)
                                    onHostPositionChanged(host.id, finalPos.first, finalPos.second)
                                },
                                onDragCancel = {
                                    val finalPos = hostPositions[host.id] ?: Pair(host.xPos, host.yPos)
                                    onHostPositionChanged(host.id, finalPos.first, finalPos.second)
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val existingPos = hostPositions[host.id] ?: Pair(host.xPos, host.yPos)
                                    // Precise conversion from pixels to dp based on density
                                    val dragAmountDpX = dragAmount.x / density.density
                                    val dragAmountDpY = dragAmount.y / density.density
                                    hostPositions[host.id] = Pair(existingPos.first + dragAmountDpX, existingPos.second + dragAmountDpY)
                                }
                            )
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    when {
                                        isHostCompromised -> Color(0xFF4A1010).copy(alpha = 0.95f) // high compromised alert
                                        host.threatLevel == ThreatLevel.MEDIUM -> Color(0xFF2C2216).copy(alpha = 0.95f)
                                        else -> Color(0xFF171B2B).copy(alpha = 0.95f)
                                    },
                                    Color(0xFF121420)
                                )
                            )
                        )
                        .border(
                            width = if (isHostSelected) 2.dp else 1.dp,
                            color = when {
                                isHostSelected -> Color(0xFF00B0FF) // neon selection
                                isHostCompromised -> Color(0xFFE53935) // compromised
                                host.isPivoted -> Color(0xFF00E676) // pivoted green ring
                                else -> Color(0xFF303F9F) // scanned
                            },
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable { selectedHost = if (isHostSelected) null else host }
                        .padding(12.dp)
                        .width(170.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        // Host Visual Node Header Layout
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            when {
                                                isHostCompromised -> Color(0xFFE53935).copy(alpha = 0.25f)
                                                host.isPivoted -> Color(0xFF00E676).copy(alpha = 0.25f)
                                                else -> Color(0xFF3F51B5).copy(alpha = 0.2f)
                                            },
                                            Color.Transparent
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when (host.osIcon) {
                                    "windows" -> Icons.Default.Computer
                                    "router" -> Icons.Default.Router
                                    else -> Icons.Default.Terminal
                                },
                                contentDescription = host.os,
                                tint = when {
                                    isHostCompromised -> Color(0xFFEF5350)
                                    host.isPivoted -> Color(0xFF69F0AE)
                                    else -> Color(0xFF82B1FF)
                                },
                                modifier = Modifier.size(24.dp)
                                )

                            // If host is active administrative gateway compromised, show electric skull
                            if (isHostCompromised) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFE53935)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.BugReport,
                                        contentDescription = "COMPROMISED",
                                        tint = Color.White,
                                        modifier = Modifier.size(10.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        
                        Text(
                            text = host.name,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                        
                        Text(
                            text = host.ip,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF80DEEA),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        // OS Tag pill info
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF21263E))
                                .padding(vertical = 2.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = host.os,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFB0BEC5),
                                fontSize = 8.sp,
                                maxLines = 1
                            )
                        }

                        // Threat Risk Badge
                        Text(
                            text = "Vulnerability: " + host.threatLevel.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = when (host.threatLevel) {
                                ThreatLevel.SAFE -> Color(0xFF81C784)
                                ThreatLevel.LOW -> Color(0xFFAED581)
                                ThreatLevel.MEDIUM -> Color(0xFFFFD54F)
                                ThreatLevel.HIGH -> Color(0xFFFF8A65)
                                ThreatLevel.CRITICAL -> Color(0xFFE57373)
                            },
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            // SELECTED TARGET EXPANDED INTERACTIVE ACTIONS SHEET (Renders elegantly at lower edge of tablet viewport)
            AnimatedVisibility(
                visible = selectedHost != null,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(20.dp)
                    .fillMaxWidth(0.9f)
            ) {
                val h = selectedHost
                if (h != null) {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF141724)),
                        modifier = Modifier
                            .shadow(16.dp, RoundedCornerShape(20.dp))
                            .border(1.dp, Color(0xFF2D334C), RoundedCornerShape(20.dp))
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (h.activeSessionId != null) Color(0xFFEF5350)
                                                else Color(0xFF00E676)
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "${h.name} (${h.ip})",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "Hardware MAC Bind: ${h.mac} â€¢ system: ${h.os}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(onClick = { selectedHost = null }) {
                                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = Color(0xFF262A3C))
                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                // Target service ports sub horizontal row
                                Column(modifier = Modifier.weight(1.2f)) {
                                    Text(
                                        "IDENTIFIED PORT PROTOCOLS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF80DEEA),
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    if (h.services.isEmpty()) {
                                        Text(
                                            "No open network services identified. Run subnet discovery swipe.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            items(h.services) { s ->
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Color(0xFF21263E))
                                                        .border(1.dp, Color(0xFF333A5E), RoundedCornerShape(8.dp))
                                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                                ) {
                                                    Text(
                                                        text = "port ${s.port}/${s.protocol}: ${s.name}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontFamily = FontFamily.Monospace,
                                                        color = Color.White
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(16.dp))

                                // Interactive action buttons
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = { onHostActionClick(h, "scan") },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E3A8A), contentColor = Color.White),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.WifiTethering, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Scan", fontSize = 11.sp)
                                    }

                                    if (h.vulnerabilities.isNotEmpty()) {
                                        Button(
                                            onClick = { onHostActionClick(h, "exploit") },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7F1D1D), contentColor = Color.White),
                                            modifier = Modifier.weight(1.2f)
                                        ) {
                                            Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Exploit", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            attacksForHost = h
                                            attackResults = null
                                            coroutineScope.launch { attackResults = MsfRepository.findAttacks(h) }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6A1B9A), contentColor = Color.White),
                                        modifier = Modifier.weight(1.3f)
                                    ) {
                                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Find Attacks", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }

                                    if (h.activeSessionId != null) {
                                        Button(
                                            onClick = { onHostActionClick(h, "shell") },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A), contentColor = Color.White),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Console", fontSize = 11.sp)
                                        }

                                        Button(
                                            onClick = { onHostActionClick(h, "pivot") },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF065F46), contentColor = Color.White),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.SettingsEthernet, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Pivot", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // LIST VIEW REPRESENTATION OF THE TARGET NODES IN THE WORKSPACE
            androidx.compose.foundation.lazy.LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 80.dp, start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Column(modifier = Modifier.padding(bottom = 8.dp)) {
                        Text(
                            text = "LIVE SCENARIO WORKSPACE TARGETS",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF80DEEA)
                        )
                        Text(
                            text = "Comprehensive PhD level target infrastructure nodes scanned and analyzed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(hostsList) { host ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (host.activeSessionId != null) Color(0xFFC5E1A5).copy(alpha = 0.5f) else Color(0xFF2D334C),
                                RoundedCornerShape(12.dp)
                            ),
                        colors = CardDefaults.cardColors(
                            containerColor = if (host.activeSessionId != null) Color(0xFF1B5E20).copy(alpha = 0.15f)
                            else Color(0xFF141724)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = when (host.osIcon) {
                                            "windows" -> Icons.Default.Computer
                                            "router" -> Icons.Default.Router
                                            else -> Icons.Default.Terminal
                                        },
                                        contentDescription = null,
                                        tint = if (host.activeSessionId != null) Color(0xFF81C784) else Color(0xFF82B1FF),
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = host.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "IP: ${host.ip} â€¢ MAC: ${host.mac} â€¢ OS: ${host.os}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            when (host.threatLevel) {
                                                ThreatLevel.SAFE -> Color(0xFF2E7D32)
                                                ThreatLevel.LOW -> Color(0xFF558B2F)
                                                ThreatLevel.MEDIUM -> Color(0xFFF9A825)
                                                ThreatLevel.HIGH -> Color(0xFFD84315)
                                                ThreatLevel.CRITICAL -> Color(0xFFC62828)
                                            }.copy(alpha = 0.2f)
                                        )
                                        .border(
                                            1.dp,
                                            when (host.threatLevel) {
                                                ThreatLevel.SAFE -> Color(0xFF81C784)
                                                ThreatLevel.LOW -> Color(0xFFAED581)
                                                ThreatLevel.MEDIUM -> Color(0xFFFFD54F)
                                                ThreatLevel.HIGH -> Color(0xFFFF8A65)
                                                ThreatLevel.CRITICAL -> Color(0xFFE57373)
                                            },
                                            RoundedCornerShape(6.dp)
                                        )
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = host.threatLevel.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = Color(0xFF2D334C))
                            Spacer(modifier = Modifier.height(12.dp))
                            
                            // Open services
                            Text(
                                text = "Discovered Exploitable Vectors / Ports:",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF80DEEA),
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            if (host.services.isEmpty()) {
                                Text(
                                    "No ports analyzed or host node targets mapped inside this workspace scope.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    host.services.forEach { service ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color(0xFF21263E))
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "port ${service.port}/${service.protocol}: ${service.name}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                            
                            if (host.vulnerabilities.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Vulnerabilities detected:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFFB300),
                                    fontWeight = FontWeight.Bold
                                )
                                host.vulnerabilities.forEach { vuln ->
                                    val moduleName = vuln.exploitModule ?: "None"
                                    Text(
                                        text = "â€¢ ${vuln.title} (CVE: ${vuln.cve}) -> recommended: $moduleName",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.LightGray,
                                        modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { onHostActionClick(host, "scan") },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E3A8A), contentColor = Color.White),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.padding(end = 8.dp)
                                ) {
                                    Icon(Icons.Default.WifiTethering, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Scan", fontSize = 11.sp)
                                }
                                if (host.vulnerabilities.isNotEmpty()) {
                                    Button(
                                        onClick = { onHostActionClick(host, "exploit") },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7F1D1D), contentColor = Color.White),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.padding(end = 8.dp)
                                    ) {
                                        Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Exploit", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Button(
                                    onClick = {
                                        attacksForHost = host
                                        attackResults = null
                                        coroutineScope.launch { attackResults = MsfRepository.findAttacks(host) }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6A1B9A), contentColor = Color.White),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.padding(end = 8.dp)
                                ) {
                                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Find Attacks", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                if (host.activeSessionId != null) {
                                    Button(
                                        onClick = { onHostActionClick(host, "shell") },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A), contentColor = Color.White),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.padding(end = 8.dp)
                                    ) {
                                        Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Console", fontSize = 11.sp)
                                    }
                                    Button(
                                        onClick = { onHostActionClick(host, "pivot") },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF065F46), contentColor = Color.White),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Default.SettingsEthernet, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Pivot", fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // View switch row is now integrated in the unified controller above to prevent overlaps.

        // ---- Scan dialog ----
        if (showScanDialog) {
            var target by remember { mutableStateOf("") }
            var profile by remember { mutableStateOf("Service / Version") }
            val profiles = listOf("Service / Version", "Quick (top ports)", "Ping sweep", "Full TCP", "Intense")
            AlertDialog(
                onDismissRequest = { showScanDialog = false },
                title = { Text("Nmap Scan") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Runs db_nmap on the connected MSF host; results are imported into the current workspace.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = target,
                            onValueChange = { target = it },
                            label = { Text("Target (IP, range, or CIDR)") },
                            placeholder = { Text("e.g. 10.114.220.0/24") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Profile", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            profiles.forEach { p ->
                                val sel = profile == p
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (sel) MaterialTheme.colorScheme.primary else Color(0xFF263238))
                                        .clickable { profile = p }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(p, fontSize = 10.sp, color = if (sel) Color.White else Color.LightGray)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = target.isNotBlank(),
                        onClick = { onScanRequest(target.trim(), profile); showScanDialog = false }
                    ) { Text("Start Scan") }
                },
                dismissButton = { TextButton(onClick = { showScanDialog = false }) { Text("Cancel") } }
            )
        }

        // ---- Find Attacks results dialog ----
        attacksForHost?.let { host ->
            AlertDialog(
                onDismissRequest = { attacksForHost = null; attackResults = null },
                title = { Text("Find Attacks Â· ${host.ip}") },
                text = {
                    val results = attackResults
                    when {
                        results == null -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Searching MSF for matching exploitsâ€¦")
                            }
                        }
                        results.isEmpty() -> Text("No matching exploit modules found for this host's services.")
                        else -> {
                            androidx.compose.foundation.lazy.LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.heightIn(max = 380.dp)
                            ) {
                                items(results) { mod ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF1A1F30))
                                            .clickable {
                                                onOpenModule(mod.path, host.ip)
                                                attacksForHost = null; attackResults = null
                                            }
                                            .padding(10.dp)
                                    ) {
                                        Text(mod.path, fontSize = 11.sp, color = Color.White,
                                            fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                        Text("rank: ${mod.rank}", fontSize = 9.sp, color = Color(0xFF80DEEA))
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { attacksForHost = null; attackResults = null }) { Text("Close") } }
            )
        }
    }
}

