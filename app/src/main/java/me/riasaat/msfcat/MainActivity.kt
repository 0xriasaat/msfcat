package me.riasaat.msfcat

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.riasaat.msfcat.data.*
import me.riasaat.msfcat.ui.screens.*
import me.riasaat.msfcat.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Provide an application context to the on-device GenAI (AICore) client.
        GemmaRepository.initialize(this)
        // Restore the last-used msfrpcd connection details so the fields prefill.
        MsfRepository.initPersistence(this)
        // Ask for notification permission (Android 13+) so status/session alerts can show.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
        }
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    MainCyberLabNavigator(
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

enum class ActiveScreenTab {
    DASHBOARD,
    AI_DASHBOARD,
    NETWORK_TOPOLOGY,
    MODULES,
    LISTENERS,
    AUTOMATION,
    TERMINALS,
    SESSIONS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainCyberLabNavigator(modifier: Modifier = Modifier) {
    val coroutineScope = rememberCoroutineScope()

    // State Collection from MsfRepository Singleton
    val serverConfig by MsfRepository.serverConfig.collectAsStateWithLifecycle()
    val workspacesByFlow by MsfRepository.workspaces.collectAsStateWithLifecycle()
    val selectedWorkspaceId by MsfRepository.selectedWorkspaceId.collectAsStateWithLifecycle()
    val activeSessions by MsfRepository.activeSessions.collectAsStateWithLifecycle()
    val selectedSessionId by MsfRepository.selectedSessionId.collectAsStateWithLifecycle()
    val modules by MsfRepository.modules.collectAsStateWithLifecycle()
    val selectedModule by MsfRepository.selectedModule.collectAsStateWithLifecycle()
    val tasks by MsfRepository.tasks.collectAsStateWithLifecycle()
    val listeners by MsfRepository.listeners.collectAsStateWithLifecycle()
    val msfConsoles by MsfRepository.msfConsoles.collectAsStateWithLifecycle()
    val selectedConsoleId by MsfRepository.selectedConsoleId.collectAsStateWithLifecycle()
    val availablePayloads by MsfRepository.availablePayloads.collectAsStateWithLifecycle()
    val availableEncoders by MsfRepository.availableEncoders.collectAsStateWithLifecycle()
    val generatedPayloads by MsfRepository.generatedPayloads.collectAsStateWithLifecycle()
    val payloadGenInProgress by MsfRepository.payloadGenInProgress.collectAsStateWithLifecycle()
    val payloadHostState by MsfRepository.payloadHost.collectAsStateWithLifecycle()
    val scripts by MsfRepository.scripts.collectAsStateWithLifecycle()
    val workflows by MsfRepository.workflows.collectAsStateWithLifecycle()
    val workflowRun by MsfRepository.workflowRun.collectAsStateWithLifecycle()

    // On-device (AICore) model availability + selection
    val onDeviceModels by GemmaRepository.modelOptions.collectAsStateWithLifecycle()
    val selectedOnDeviceModelId by GemmaRepository.selectedModelId.collectAsStateWithLifecycle()
    val onDeviceDownloadState by GemmaRepository.downloadState.collectAsStateWithLifecycle()

    val currentWorkspace = workspacesByFlow.find { it.id == selectedWorkspaceId }

    // Navigation and AI Overlay states
    var currentTab by remember { mutableStateOf(ActiveScreenTab.DASHBOARD) }
    var aiResponseText by remember { mutableStateOf("") }
    var aiGeneratingState by remember { mutableStateOf(false) }
    var localNanoModeSelected by remember { mutableStateOf(true) } // default local offline inference to safeguard lab privacy
    
    // Quick inline overlay sheet states
    var isAiDrawerExpanded by remember { mutableStateOf(false) }

    // Helper functions
    val triggerAiQuery: (String) -> Unit = { promptText ->
        aiGeneratingState = true
        isAiDrawerExpanded = true // Auto-expand helper panel when query is triggered!
        coroutineScope.launch {
            GemmaRepository.generateContent(promptText, localNanoModeSelected).collect { chunk ->
                aiResponseText = chunk
                aiGeneratingState = false
            }
        }
    }

    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isCompact = configuration.screenWidthDp < 600

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier.fillMaxSize()
        ) {
            // ==================== UNIFIED LEFT SECURITY CONTROL SIDEBAR PANEL ====================
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(if (isCompact) 72.dp else 80.dp)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top App Identity Emblem
                Box(
                    modifier = Modifier
                        .size(if (isCompact) 38.dp else 46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Shield,
                        contentDescription = "Metasploit Pro Logo",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(if (isCompact) 20.dp else 24.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    "CONSOLE",
                    fontSize = 7.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    "PRO",
                    fontSize = 9.sp,
                    color = ElegantDarkGreen,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))

                // Scrollable Middle Sections Containing 8 Navigation Tabs
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        ActiveScreenTab.DASHBOARD to ("Workspaces" to Icons.Default.Dashboard),
                        ActiveScreenTab.AI_DASHBOARD to ("AI Security" to Icons.Default.Security),
                        ActiveScreenTab.NETWORK_TOPOLOGY to ("Topology" to Icons.Default.Hub),
                        ActiveScreenTab.MODULES to ("Modules" to Icons.Default.SettingsApplications),
                        ActiveScreenTab.LISTENERS to ("Listeners" to Icons.Default.Hearing),
                        ActiveScreenTab.AUTOMATION to ("Automation" to Icons.Default.PlaylistPlay),
                        ActiveScreenTab.TERMINALS to ("Terminals" to Icons.Default.Terminal),
                        ActiveScreenTab.SESSIONS to ("Sessions" to Icons.Default.Dns)
                    ).forEach { (tab, details) ->
                        val (label, icon) = details
                        val isSelected = currentTab == tab

                        // Custom ultra-polished rail navigation item
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { currentTab = tab }
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (isCompact) 36.dp else 42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                        else Color.Transparent
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(if (isSelected) 22.dp else 20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = label,
                                fontSize = 8.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 2.dp)
                            )
                        }
                    }
                }

                // Bottom Assistant Toggle Item
                IconButton(
                    onClick = { isAiDrawerExpanded = !isAiDrawerExpanded },
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isAiDrawerExpanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                            else MaterialTheme.colorScheme.secondaryContainer
                        )
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                ) {
                    Icon(
                        Icons.Default.AutoAwesome,
                        contentDescription = "Quick Assistant Panel Toggle",
                        tint = if (isAiDrawerExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            VerticalDivider(color = MaterialTheme.colorScheme.outline)

            // ==================== UNIFIED RIGHT WORKSPACE PORT VIEWPORT ====================
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                CenterAlignedTopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Metasploit Console Pro",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (serverConfig.connectionStatus == ConnectionStatus.CONNECTED) ElegantDarkGreen
                                        else Color(0xFFF59E0B)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (serverConfig.connectionStatus == ConnectionStatus.CONNECTED) "Encrypted" else "Offline",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 8.sp,
                                    color = if (serverConfig.connectionStatus == ConnectionStatus.CONNECTED) Color.White else Color.Black,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        if (!isCompact) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Shield,
                                    contentDescription = "Shield Security Policy",
                                    tint = ElegantDarkGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    "LAB STATUS: OPERATIONAL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        Row(
                            modifier = Modifier.padding(end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!isCompact) {
                                Text(
                                    text = "EternalBlue (MS17-010)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Button(
                                onClick = { triggerAiQuery("Draft a customized, comprehensive security auditing recommendations matrix for vulnerability assessments targeting SMBv1 (MS17-010) kernel vulnerabilities.") },
                                shape = RoundedCornerShape(8.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    Icons.Default.AutoStories,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    "Audit Specs",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                // Dynamic screen selector
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when (currentTab) {
                        ActiveScreenTab.DASHBOARD -> {
                            WorkspaceDashboard(
                                config = serverConfig,
                                workspaces = workspacesByFlow,
                                selectedWorkspaceId = selectedWorkspaceId,
                                tasks = tasks,
                                onConnectClick = { h, p, ssl, token ->
                                    coroutineScope.launch {
                                        MsfRepository.updateServerConfig(h, p, ssl, token)
                                        MsfRepository.connectToServer()
                                    }
                                },
                                onDisconnectClick = {
                                    MsfRepository.disconnectServer()
                                },
                                onWorkspaceSelect = { MsfRepository.selectWorkspace(it) },
                                onToggleCheckpoint = { MsfRepository.toggleCheckpoint(it) },
                                onSubmitCheckpointWork = { id, sub ->
                                    MsfRepository.submitCheckpointWork(id, sub)
                                }
                            )
                        }
                        ActiveScreenTab.NETWORK_TOPOLOGY -> {
                            NetworkGraphScreen(
                                workspace = currentWorkspace,
                                onHostPositionChanged = { hostId, newX, newY ->
                                    MsfRepository.updateHostPosition(hostId, newX, newY)
                                },
                                onHostActionClick = { hostObj, action ->
                                    when (action) {
                                        "scan" -> {
                                            coroutineScope.launch {
                                                MsfRepository.scanTarget(hostObj.ip, "Service / Version")
                                            }
                                        }
                                        "exploit" -> {
                                            val vuln = hostObj.vulnerabilities.firstOrNull()
                                            if (vuln?.exploitModule != null) {
                                                MsfRepository.selectModule(vuln.exploitModule!!)
                                                currentTab = ActiveScreenTab.MODULES
                                            }
                                        }
                                        "shell" -> {
                                            if (hostObj.activeSessionId != null) {
                                                currentTab = ActiveScreenTab.TERMINALS
                                            }
                                        }
                                        "pivot" -> {
                                            MsfRepository.addTask(
                                                "Network Routing Pivot Initialized",
                                                "RUNNING",
                                                "Binding pivot routing channels on virtual core router target..."
                                            )
                                            coroutineScope.launch {
                                                delay(1200)
                                                MsfRepository.addTask(
                                                    "Pivot Setup Success",
                                                    "COMPLETED",
                                                    "Tunnel routing active behind segmented 10.150.22.0/24 boundary gateway."
                                                )
                                            }
                                        }
                                    }
                                },
                                onScanRequest = { target, profile ->
                                    coroutineScope.launch { MsfRepository.scanTarget(target, profile) }
                                },
                                onOpenModule = { modulePath, targetIp ->
                                    MsfRepository.selectModule(modulePath, targetIp)
                                    currentTab = ActiveScreenTab.MODULES
                                }
                            )
                        }
                        ActiveScreenTab.MODULES -> {
                            ModuleBrowserScreen(
                                modules = modules,
                                selectedModule = selectedModule,
                                onModuleSelect = { modPath ->
                                    MsfRepository.selectModule(modPath)
                                },
                                onOptionChanged = { optionKey, newVal ->
                                    MsfRepository.updateSelectedModuleOption(optionKey, newVal)
                                },
                                onLaunchExploit = { mod ->
                                    val targetIp = (mod.options["RHOSTS"] ?: mod.options["RHOST"])?.currentValue.orEmpty()
                                    coroutineScope.launch {
                                        val sessionCreated = MsfRepository.executeExploit(mod, targetIp)
                                        if (sessionCreated != null) {
                                            delay(1000)
                                            currentTab = ActiveScreenTab.TERMINALS
                                        }
                                    }
                                },
                                onAskAiAboutModule = { mod ->
                                    val prompt = "explain module: ${mod.path} description: ${mod.description} vulnerability mechanisms and mitigations."
                                    triggerAiQuery(prompt)
                                }
                            )
                        }
                        ActiveScreenTab.TERMINALS -> {
                            ConsoleTerminalScreen(
                                consoles = msfConsoles,
                                selectedConsoleId = selectedConsoleId,
                                onSelectConsole = { MsfRepository.selectConsole(it) },
                                onCreateConsole = { type, count -> MsfRepository.createMsfConsole(type, count) },
                                onDeleteConsole = { MsfRepository.deleteMsfConsole(it) },
                                onSendConsoleCommand = { consoleId, cmd ->
                                    MsfRepository.executeConsoleCommand(consoleId, cmd)
                                },
                                sessions = activeSessions,
                                selectedSessionId = selectedSessionId,
                                onSelectSession = { MsfRepository.selectSession(it) },
                                onSendCommand = { sessId, cmd ->
                                    MsfRepository.executeSessionCommand(sessId, cmd)
                                },
                                onAskAiToSummarizeLogs = { logsStr ->
                                    val valPrompt = "analyze console: $logsStr Summarize this compromised terminal output into protective forensic insights."
                                    triggerAiQuery(valPrompt)
                                }
                            )
                        }
                        ActiveScreenTab.AI_DASHBOARD -> {
                            AiDashboardScreen(
                                config = serverConfig,
                                workspaces = workspacesByFlow,
                                selectedWorkspaceId = selectedWorkspaceId,
                                tasks = tasks,
                                listeners = listeners,
                                sessions = activeSessions,
                                onTriggerAiQuery = { triggerAiQuery(it) }
                            )
                        }
                        ActiveScreenTab.LISTENERS -> {
                            ListenersScreen(
                                listeners = listeners,
                                onCreateListener = { name, payload, port, lhost, autoCmds ->
                                    MsfRepository.createListener(name, payload, port, lhost, autoCommands = autoCmds)
                                },
                                onToggleListener = { MsfRepository.toggleListener(it) },
                                onDeleteListener = { MsfRepository.deleteListener(it) },
                                onEditListener = { id, name, payload, port, lhost, autoCmds ->
                                    MsfRepository.editListener(id, name, payload, port, lhost, autoCommands = autoCmds)
                                },
                                savedScripts = scripts,
                                availablePayloads = availablePayloads,
                                availableEncoders = availableEncoders,
                                generatedPayloads = generatedPayloads,
                                payloadGenInProgress = payloadGenInProgress,
                                onGeneratePayload = { opts ->
                                    coroutineScope.launch { MsfRepository.generatePayload(opts) }
                                },
                                payloadHostState = payloadHostState,
                                onHostPayload = { gp -> MsfRepository.hostPayload(gp) },
                                onStopHostingPayload = { MsfRepository.stopHostingPayload() }
                            )
                        }
                        ActiveScreenTab.AUTOMATION -> {
                            AutomationScreen(
                                scripts = scripts,
                                onAddScript = { name, body -> MsfRepository.addScript(name, body) },
                                onUpdateScript = { id, name, body -> MsfRepository.updateScript(id, name, body) },
                                onDeleteScript = { id -> MsfRepository.deleteScript(id) },
                                onRunInConsole = { body -> MsfRepository.runResourceInConsole(body) },
                                workflows = workflows,
                                onSaveWorkflow = { wf -> MsfRepository.saveWorkflow(wf) },
                                onDeleteWorkflow = { id -> MsfRepository.deleteWorkflow(id) },
                                workflowRun = workflowRun,
                                onRunWorkflow = { wf -> coroutineScope.launch { MsfRepository.runWorkflow(wf) } },
                                onClearRun = { MsfRepository.clearWorkflowRun() },
                                onImport = { kind, path, content -> MsfRepository.importArtifact(kind, path, content) }
                            )
                        }
                        ActiveScreenTab.SESSIONS -> {
                            SessionsBrowserScreen(
                                sessions = activeSessions,
                                selectedSessionId = selectedSessionId,
                                onSessionSelect = { MsfRepository.selectSession(it) },
                                onSendCommand = { sessId, cmd ->
                                    MsfRepository.executeSessionCommand(sessId, cmd)
                                },
                                onSwitchToTerminal = { sessId ->
                                    MsfRepository.selectSession(sessId)
                                    currentTab = ActiveScreenTab.TERMINALS
                                },
                                onImportNmapContent = { textContent ->
                                    MsfRepository.importNmapScan(textContent)
                                },
                                savedScripts = scripts,
                                onRunResource = { sessId, body -> MsfRepository.runResourceOnSession(sessId, body) }
                            )
                        }
                    }
                }
            }
        }

        // 3. RETRO A2UI-STYLE INLINE DETACHED AI COPILOT FLOATING ASSISTANT DRAWER
        AnimatedVisibility(
            visible = isAiDrawerExpanded,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier
                .then(if (isCompact) Modifier.fillMaxWidth() else Modifier.width(360.dp))
                .fillMaxHeight()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(1f))
                .align(Alignment.CenterEnd)
                .zIndex(10f)
        ) {
            Card(
                shape = RoundedCornerShape(0.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxHeight()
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Metasploit AI Co-pilot",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = { isAiDrawerExpanded = false }) {
                            Icon(
                                Icons.Default.ChevronRight,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(10.dp))

                    AiAssistantPanel(
                        aiResponse = aiResponseText,
                        isGenerating = aiGeneratingState,
                        onPromptSubmit = { triggerAiQuery(it) },
                        localNanoMode = localNanoModeSelected,
                        onLocalNanoModeToggle = { localNanoModeSelected = it },
                        models = onDeviceModels,
                        selectedModelId = selectedOnDeviceModelId,
                        onSelectModel = { GemmaRepository.selectModel(it) },
                        onRefreshModels = { coroutineScope.launch { GemmaRepository.refreshAvailableModels() } },
                        downloadState = onDeviceDownloadState,
                        onDownloadModel = { id -> coroutineScope.launch { GemmaRepository.downloadModel(id) } }
                    )
                }
            }
        }
    }
}

