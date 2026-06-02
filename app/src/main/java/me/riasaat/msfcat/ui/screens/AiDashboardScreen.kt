package me.riasaat.msfcat.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import me.riasaat.msfcat.data.*
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

@Composable
fun AiDashboardScreen(
    config: ServerConfig,
    workspaces: List<Workspace>,
    selectedWorkspaceId: String,
    tasks: List<TaskLog>,
    listeners: List<Listener>,
    sessions: List<ActiveSession>,
    onTriggerAiQuery: (String) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val activeWorkspace = workspaces.find { it.id == selectedWorkspaceId }
    val hostsCount = activeWorkspace?.hosts?.size ?: 0
    val compromisedHosts = activeWorkspace?.hosts?.count { it.activeSessionId != null } ?: 0

    // State parameters for dashboard overview
    var aiReportText by remember { mutableStateOf("") }
    var runningReportGeneration by remember { mutableStateOf(false) }

    // State for authorized guidelines ("Don't suggest what to do next at first")
    var hasRequestedNextSteps by remember { mutableStateOf(false) }
    var dynamicNextStepsAiText by remember { mutableStateOf("") }
    var runningNextStepsGeneration by remember { mutableStateOf(false) }

    // Auto-generate high-level summary brief on initial load or workspace change
    LaunchedEffect(selectedWorkspaceId) {
        if (aiReportText.isEmpty()) {
            runningReportGeneration = true
            val prompt = """
                Generate a concise, high-level universal cybersecurity analytical brief for this research laboratory workspace context:
                - Target Hosts Registered: $hostsCount ($compromisedHosts compromisedNT AUTHORITY SYSTEM).
                - Active Open Listening Ports: ${listeners.filter { it.isRunning }.joinToString(", ") { "${it.port}/${it.payload}" }}
                - compromised Sessions Session details active: ${sessions.joinToString(", ") { "#${it.id} (${it.type} payload active on host ${it.targetHostIp})" }}
                - Audit Tasks: ${tasks.take(4).joinToString(", ") { "${it.name} (${it.status})" }}
                
                Please summarize:
                1. System connections posture.
                2. Running module progression assessment.
                3. Historical/Action audits brief.
                
                Keep it highly structured, clean, and professional for PhD students.
                
                CRITICAL INSTRUCTION: Do NOT suggest tactical recommendations or what to proceed with next in this overview! Maintain strict diagnosis mode.
            """.trimIndent()

            me.riasaat.msfcat.data.GemmaRepository.generateContent(prompt, true).collect { chunk ->
                aiReportText = chunk
                runningReportGeneration = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F111A)) // Dark Obsidian Base
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header block
            item {
                Column {
                    Text(
                        text = "REAL-TIME SEC OPS ASSESSMENT",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "AI SECURITY COGNITIVE DASHBOARD",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Text(
                        text = "Autonomous analytical telemetry, telemetry mapping, module state diagnosis, and LLM posture diagnostics.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                }
            }

            // Stats grid
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Host statistics card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF141724)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).border(1.dp, Color(0xFF23273D), RoundedCornerShape(10.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Lan, contentDescription = null, tint = Color(0xFF82B1FF), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("HOSTS", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = Color.Gray, maxLines = 1)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("$compromisedHosts / $hostsCount", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                            Text("Compromised", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = Color.Gray, maxLines = 1)
                        }
                    }

                    // Listeners card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF141724)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).border(1.dp, Color(0xFF23273D), RoundedCornerShape(10.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Hearing, contentDescription = null, tint = Color(0xFF81C784), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("SOCKETS", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = Color.Gray, maxLines = 1)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            val runningCount = listeners.count { it.isRunning }
                            Text("$runningCount / ${listeners.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                            Text("Running", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = Color.Gray, maxLines = 1)
                        }
                    }

                    // Sessions card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF141724)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).border(1.dp, Color(0xFF23273D), RoundedCornerShape(10.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.BugReport, contentDescription = null, tint = Color(0xFFF48FB1), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("SESSIONS", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = Color.Gray, maxLines = 1)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("${sessions.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                            Text("Active Pipes", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = Color.Gray, maxLines = 1)
                        }
                    }
                }
            }

            // PRIMARY SYSTEM AI POSTURE REPORT WINDOW
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF111422)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = "AI Real-time overview",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "AI DIAGNOSTIC POSTURE BRIEFING",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 2,
                                modifier = Modifier.weight(1f)
                            )

                            if (runningReportGeneration) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF1B2E47))
                                        .clickable {
                                            runningReportGeneration = true
                                            coroutineScope.launch {
                                                val prompt = """
                                                    Generate an updated concise, high-level analytical brief for this cyber workspace segment:
                                                    - Target Hosts Scanned: $hostsCount ($compromisedHosts compromised).
                                                    - Inbound Listening sockets: ${listeners.filter { it.isRunning }.joinToString(", ") { "${it.port}/${it.payload}" }}
                                                    - Compromised Interactive pipes: ${sessions.joinToString(", ") { "#${it.id}" }}
                                                    Please structure this dynamically into server connections status, module progression, and logs sanity checks. Do NOT suggest next steps or actions under any circumstance.
                                                """.trimIndent()
                                                me.riasaat.msfcat.data.GemmaRepository.generateContent(prompt, true).collect { chunk ->
                                                    aiReportText = chunk
                                                    runningReportGeneration = false
                                                }
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color.White)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Re-compile", fontSize = 10.sp, color = Color.White, maxLines = 1)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = Color(0xFF2B314E))
                        Spacer(modifier = Modifier.height(10.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0C0E17).copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = if (aiReportText.isBlank()) "Assembling telemetry metadata frames..." else aiReportText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            }

            // SEGREGATED ACTION RECOMMENDATIONS CARD (STRICT SAFETY SEIL - NOT PROACTIVE BY DEFAULT)
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (hasRequestedNextSteps) Color(0xFFF59E0B).copy(alpha = 0.4f) else Color(0xFF1E2235),
                            RoundedCornerShape(12.dp)
                        ),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF141724)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (hasRequestedNextSteps) Color(0xFFF59E0B) else Color.Gray,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "SECURE STRATEGIC RECOMMENDER (AGENTIC CHANNELS)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (hasRequestedNextSteps) Color(0xFFF59E0B) else Color.Gray
                                )
                                Text(
                                    text = "OPERATIONAL TARGET PLANNING",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = Color(0xFF23273D))
                        Spacer(modifier = Modifier.height(12.dp))

                        if (!hasRequestedNextSteps) {
                            // Locked Safety UI Panel
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF0F111A))
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "Target Action Suggestions Suspended",
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "In compliance with structural lab safety operations, next-step recommendations are inactive until explicitly authorized for live execution.",
                                        color = Color.Gray,
                                        fontSize = 11.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp)
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Button(
                                        onClick = {
                                            hasRequestedNextSteps = true
                                            runningNextStepsGeneration = true
                                            coroutineScope.launch {
                                                val prompt = "what to do next based on active compromised sessions list and vulnerable network topology"
                                                me.riasaat.msfcat.data.GemmaRepository.generateContent(prompt, true).collect { chunk ->
                                                    dynamicNextStepsAiText = chunk
                                                    runningNextStepsGeneration = false
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.Black)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Authorize Recommender & View Next Steps", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                        } else {
                            // Unlocked Suggestions Panel
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF0F111A).copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                    .padding(12.dp)
                            ) {
                                if (runningNextStepsGeneration) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color(0xFFF59E0B))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text("Drafting targeted threat recommendations safely...", color = Color.LightGray, fontSize = 12.sp)
                                    }
                                } else {
                                    Column {
                                        Text(
                                            text = dynamicNextStepsAiText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            lineHeight = 18.sp
                                        )

                                        Spacer(modifier = Modifier.height(12.dp))

                                        Button(
                                            onClick = {
                                                // Ask copilot panel directly
                                                onTriggerAiQuery("Draft a comprehensive operational next step roadmap detailing pivot routes.")
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text("Ask Copilot in Side Panel for Complete Analysis", fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
}

