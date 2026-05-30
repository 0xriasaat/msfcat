package com.example.ui.screens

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
import com.example.data.Listener

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListenersScreen(
    listeners: List<Listener>,
    onCreateListener: (name: String, payload: String, port: Int) -> Unit,
    onToggleListener: (String) -> Unit,
    onDeleteListener: (String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }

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

                Button(
                    onClick = { showCreateDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.wrapContentWidth()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Listener", fontSize = 11.sp, fontWeight = FontWeight.Bold)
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

            if (listeners.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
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
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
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
                                                        text = "PORT: ${listener.port}/${listener.protocol.uppercase()}",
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
            var listenerName by remember { mutableStateOf("exploit/multi/handler") }
            var payloadSelected by remember { mutableStateOf("windows/meterpreter/reverse_tcp") }
            var portInput by remember { mutableStateOf("4444") }

            AlertDialog(
                onDismissRequest = { showCreateDialog = false },
                title = { Text("Deploy Multi-Handler Network Listener") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Define the network socket specs below. This handler will listen on local ports and auto-spawn session consoles on compromise.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = listenerName,
                            onValueChange = { listenerName = it },
                            label = { Text("Handler Name (e.g. exploit/multi/handler)") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text(
                            text = "Payload Selection Matrix:",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(
                                "windows/meterpreter/reverse_tcp",
                                "linux/meterpreter/reverse_tcp",
                                "php/meterpreter/reverse_tcp",
                                "generic/shell_reverse_tcp"
                            ).forEach { pay ->
                                val selected = payloadSelected == pay
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary
                                            else Color(0xFF263238)
                                        )
                                        .clickable { payloadSelected = pay }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = pay,
                                        fontSize = 10.sp,
                                        color = if (selected) Color.White else Color.LightGray,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = portInput,
                            onValueChange = { portInput = it },
                            label = { Text("Local Port Binding (LPORT)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val port = portInput.toIntOrNull() ?: 4444
                            onCreateListener(listenerName, payloadSelected, port)
                            showCreateDialog = false
                        }
                    ) {
                        Text("Deploy Socket")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCreateDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}
