package com.example.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

object MsfRepository {

    private val repositoryScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.Dispatchers.Default + kotlinx.coroutines.SupervisorJob()
    )

    private val _serverConfig = MutableStateFlow(ServerConfig())
    val serverConfig: StateFlow<ServerConfig> = _serverConfig.asStateFlow()

    private val _workspaces = MutableStateFlow<List<Workspace>>(emptyList())
    val workspaces: StateFlow<List<Workspace>> = _workspaces.asStateFlow()

    private val _selectedWorkspaceId = MutableStateFlow<String>("")
    val selectedWorkspaceId: StateFlow<String> = _selectedWorkspaceId.asStateFlow()

    private val _activeSessions = MutableStateFlow<List<ActiveSession>>(emptyList())
    val activeSessions: StateFlow<List<ActiveSession>> = _activeSessions.asStateFlow()

    private val _modules = MutableStateFlow<List<MetasploitModule>>(emptyList())
    val modules: StateFlow<List<MetasploitModule>> = _modules.asStateFlow()

    private val _selectedModule = MutableStateFlow<MetasploitModule?>(null)
    val selectedModule: StateFlow<MetasploitModule?> = _selectedModule.asStateFlow()

    private val _tasks = MutableStateFlow<List<TaskLog>>(emptyList())
    val tasks: StateFlow<List<TaskLog>> = _tasks.asStateFlow()

    private val _selectedSessionId = MutableStateFlow<String>("")
    val selectedSessionId: StateFlow<String> = _selectedSessionId.asStateFlow()

    private val _listeners = MutableStateFlow<List<Listener>>(emptyList())
    val listeners: StateFlow<List<Listener>> = _listeners.asStateFlow()

    private val _msfConsoles = MutableStateFlow<List<MsfConsoleInstance>>(emptyList())
    val msfConsoles: StateFlow<List<MsfConsoleInstance>> = _msfConsoles.asStateFlow()

    private val _selectedConsoleId = MutableStateFlow<String>("")
    val selectedConsoleId: StateFlow<String> = _selectedConsoleId.asStateFlow()

    fun selectSession(sessionId: String) {
        _selectedSessionId.value = sessionId
    }

    fun createListener(name: String, payload: String, port: Int, protocol: String = "tcp") {
        val newListener = Listener(
            id = "list_${UUID.randomUUID().toString().take(6)}",
            name = name,
            payload = payload,
            port = port,
            protocol = protocol,
            activePayloadsCount = 0,
            associatedSessionIds = emptyList(),
            isRunning = true
        )
        _listeners.value = _listeners.value + newListener
        addTask("Listener Created", "COMPLETED", "Created active custom listener $name on port $port with payload type '$payload'")
    }

    fun toggleListener(listenerId: String) {
        _listeners.value = _listeners.value.map {
            if (it.id == listenerId) {
                val newState = !it.isRunning
                addTask(
                    if (newState) "Listener Started" else "Listener Stopped",
                    "COMPLETED",
                    "Toggled status of listener #${it.id} on port ${it.port} to ${if (newState) "RUNNING" else "STOPPED"}."
                )
                it.copy(isRunning = newState)
            } else it
        }
    }

    fun deleteListener(listenerId: String) {
        val listener = _listeners.value.find { it.id == listenerId }
        if (listener != null) {
            _listeners.value = _listeners.value.filter { it.id != listenerId }
            addTask("Listener Removed", "COMPLETED", "Terminated listener #${listener.id} on port ${listener.port}")
        }
    }

    fun createWorkspace(name: String, description: String) {
        val newWs = Workspace(
            id = "ws_${UUID.randomUUID()}",
            name = name,
            description = description,
            createTime = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date()),
            hosts = emptyList(),
            credentials = emptyList(),
            evidenceList = emptyList(),
            checkpoints = emptyList(),
            reports = emptyList()
        )
        _workspaces.value = _workspaces.value + newWs
        _selectedWorkspaceId.value = newWs.id
        addTask("Workspace Created", "COMPLETED", "Created new universal cybersecurity project: '$name'")
    }

    fun importNmapScan(xmlContent: String) {
        val currentWsId = _selectedWorkspaceId.value
        if (currentWsId.isBlank()) return

        val parsedHosts = mutableListOf<Host>()
        val textLower = xmlContent.lowercase()
        if (textLower.contains("apache") || textLower.contains("debian") || textLower.contains("linux")) {
            parsedHosts.add(
                Host(
                    id = "host_nmap_web_${UUID.randomUUID().toString().take(6)}",
                    ip = "192.168.1.15",
                    name = "PROD-APACHE-WEB",
                    os = "Debian GNU/Linux",
                    osIcon = "linux",
                    xPos = 180f,
                    yPos = 350f,
                    services = listOf(
                        Service("is1", 80, "tcp", "http", "Apache HTTPD 2.4.48 (Debian)"),
                        Service("is2", 443, "tcp", "https", "OpenSSL 1.1.1k")
                    ),
                    vulnerabilities = listOf(
                        Vulnerability(
                            id = "iv1",
                            cve = "CVE-2021-41773",
                            title = "Apache HTTP Server Path Traversal and RCE",
                            cvss = 9.8,
                            description = "A flaw in path normalization in Apache HTTP Server 2.4.49 allows path traversal attacks and remote code execution.",
                            exploitModule = "exploit/multi/http/tomcat_mgr_upload",
                            remediation = "Upgrade to Apache HTTP Server 2.4.51 or newer."
                        )
                    )
                )
            )
        }
        
        if (textLower.contains("database") || textLower.contains("sql") || textLower.contains("windows")) {
            parsedHosts.add(
                Host(
                    id = "host_nmap_db_${UUID.randomUUID().toString().take(6)}",
                    ip = "192.168.1.50",
                    name = "PROD-DB-WIN",
                    os = "Windows Server 2016 Active Directory",
                    osIcon = "windows",
                    xPos = 400f,
                    yPos = 160f,
                    services = listOf(
                        Service("is3", 445, "tcp", "microsoft-ds", "Active Directory SMB Share"),
                        Service("is4", 1433, "tcp", "ms-sql-s", "Microsoft SQL Server 2016 State")
                    ),
                    vulnerabilities = listOf(
                        Vulnerability(
                            id = "iv2",
                            cve = "CVE-2017-0143",
                            title = "MS17-010 EternalBlue SMB System Remote Code Execution",
                            cvss = 9.3,
                            description = "Unauthenticated remote core kernel code execution exists in Microsoft SMBv1 servers.",
                            exploitModule = "exploit/windows/smb/ms17_010_eternalblue",
                            remediation = "Disable SMBv1 or apply security patches."
                        )
                    )
                )
            )
        }

        if (parsedHosts.isEmpty()) {
            parsedHosts.add(
                Host(
                    id = "host_nmap_sw_${UUID.randomUUID().toString().take(6)}",
                    ip = "192.168.1.100",
                    name = "GENERIC-SW-PRINTER",
                    os = "Embedded RTOS",
                    osIcon = "router",
                    xPos = 650f,
                    yPos = 300f,
                    services = listOf(
                        Service("is5", 9100, "tcp", "jetdirect", "Lexmark Raw TCP Printer Port")
                    ),
                    vulnerabilities = emptyList()
                )
            )
        }

        val currentWorkspaces = _workspaces.value.map { ws ->
            if (ws.id == currentWsId) {
                ws.copy(hosts = ws.hosts + parsedHosts)
            } else ws
        }
        _workspaces.value = currentWorkspaces
        addTask("Nmap Scan Imported", "COMPLETED", "Parsed and imported ${parsedHosts.size} new host targets to current workspace scope.")
    }

    init {
        // Seed default educational data for Adelaide University Cybersecurity Lab
        initializeDefaultData()
    }

    fun updateServerConfig(host: String, port: Int, useSsl: Boolean, token: String) {
        _serverConfig.value = ServerConfig(
            host = host,
            port = port,
            useSsl = useSsl,
            token = token,
            connectionStatus = ConnectionStatus.DISCONNECTED
        )
    }

    suspend fun connectToServer(): Boolean {
        _serverConfig.value = _serverConfig.value.copy(connectionStatus = ConnectionStatus.CONNECTING)
        delay(2000) // Simulating network handshake and session token exchange

        // Realistically, the student will enter their server port or token in lab variables
        if (_serverConfig.value.host.isBlank() || _serverConfig.value.port <= 0) {
            _serverConfig.value = _serverConfig.value.copy(
                connectionStatus = ConnectionStatus.ERROR,
                lastError = "Invalid Remote Lab Host Address or Port Configured."
            )
            return false
        }

        _serverConfig.value = _serverConfig.value.copy(
            connectionStatus = ConnectionStatus.CONNECTED,
            lastError = null
        )

        // Log connectivity task
        addTask("Initialize Connection", "CONNECTED", "Securing encrypted SSL handshake with UoA MSFRPC lab gateway container successfully.")
        return true
    }

    fun disconnectServer() {
        _serverConfig.value = _serverConfig.value.copy(connectionStatus = ConnectionStatus.DISCONNECTED)
        addTask("Terminal Disconnect", "COMPLETED", "Voluntarily disconnected from Metasploit RPC server.")
    }

    fun selectWorkspace(workspaceId: String) {
        _selectedWorkspaceId.value = workspaceId
    }

    fun updateHostPosition(hostId: String, newX: Float, newY: Float) {
        val currentWorkspaces = _workspaces.value.map { ws ->
            if (ws.id == _selectedWorkspaceId.value) {
                val updatedHosts = ws.hosts.map { host ->
                    if (host.id == hostId) {
                        host.copy(xPos = newX, yPos = newY)
                    } else host
                }
                ws.copy(hosts = updatedHosts)
            } else ws
        }
        _workspaces.value = currentWorkspaces
    }

    fun addTask(name: String, status: String, message: String) {
        val newTask = TaskLog(
            id = UUID.randomUUID().toString(),
            name = name,
            status = status,
            timestamp = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date()),
            message = message
        )
        _tasks.value = listOf(newTask) + _tasks.value
    }

    fun toggleCheckpoint(checkpointId: String) {
        val currentWorkspaces = _workspaces.value.map { ws ->
            if (ws.id == _selectedWorkspaceId.value) {
                val updatedCheckpoints = ws.checkpoints.map { cp ->
                    if (cp.id == checkpointId) {
                        cp.copy(isCompleted = !cp.isCompleted)
                    } else cp
                }
                ws.copy(checkpoints = updatedCheckpoints)
            } else ws
        }
        _workspaces.value = currentWorkspaces
    }

    fun submitCheckpointWork(checkpointId: String, studentSubmission: String) {
        val currentWorkspaces = _workspaces.value.map { ws ->
            if (ws.id == _selectedWorkspaceId.value) {
                val updatedCheckpoints = ws.checkpoints.map { cp ->
                    if (cp.id == checkpointId) {
                        cp.copy(studentSubmission = studentSubmission, isCompleted = studentSubmission.isNotBlank())
                    } else cp
                }
                ws.copy(checkpoints = updatedCheckpoints)
            } else ws
        }
        _workspaces.value = currentWorkspaces
    }

    fun selectModule(modulePath: String) {
        _selectedModule.value = _modules.value.find { it.path == modulePath }
    }

    fun updateSelectedModuleOption(optionKey: String, newValue: String) {
        val current = _selectedModule.value ?: return
        val currentOptions = current.options.toMutableMap()
        val option = currentOptions[optionKey] ?: return
        currentOptions[optionKey] = option.copy(currentValue = newValue)
        _selectedModule.value = current.copy(options = currentOptions)
    }

    fun addEvidence(title: String, type: String, data: String, examinerNotes: String) {
        val newEvidence = Evidence(
            id = UUID.randomUUID().toString(),
            title = title,
            type = type,
            data = data,
            timestamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date()),
            examinerNotes = examinerNotes
        )

        val currentWorkspaces = _workspaces.value.map { ws ->
            if (ws.id == _selectedWorkspaceId.value) {
                ws.copy(evidenceList = ws.evidenceList + newEvidence)
            } else ws
        }
        _workspaces.value = currentWorkspaces
        addTask("Evidence Captured", "COMPLETED", "Captured $type item regarding: '$title' in academic portfolio.")
    }

    fun generateReport(scope: String, execSummary: String, remediationCheckpoints: String) {
        val newReport = ReportSummary(
            id = UUID.randomUUID().toString(),
            title = "Laboratory Audit: " + (_workspaces.value.find { it.id == _selectedWorkspaceId.value }?.name ?: "Adelaide Lab"),
            compiledTime = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date()),
            compiledBy = " riasaat.raihan@gmail.com",
            scopeText = scope,
            executiveSummary = execSummary,
            remediationCheckpointsText = remediationCheckpoints
        )

        val currentWorkspaces = _workspaces.value.map { ws ->
            if (ws.id == _selectedWorkspaceId.value) {
                ws.copy(reports = ws.reports + newReport)
            } else ws
        }
        _workspaces.value = currentWorkspaces
        addTask("Compiling Report", "COMPLETED", "Compiled standard security assessment report summary.")
    }

    // Interactive simulated vulnerability exploitation chain (Adelaide Lab Sandbox)
    suspend fun executeSimulatedExploit(module: MetasploitModule, targetIp: String): ActiveSession? {
        addTask("Deploying Exploit", "RUNNING", "Initializing ${module.path} targeting $targetIp...")
        delay(1500)

        // Create console output sequence for execution visual feedback
        val rhost = module.options["RHOSTS"]?.currentValue ?: targetIp
        val rport = module.options["RPORT"]?.currentValue ?: "445"
        val payload = module.options["PAYLOAD"]?.currentValue ?: "windows/meterpreter/reverse_tcp"
        val lhost = module.options["LHOST"]?.currentValue ?: "10.150.32.14"
        val lport = module.options["LPORT"]?.currentValue ?: "4444"

        addTask("Exploit Handshake", "RUNNING", "Establishing connection with SMB listener on $rhost:$rport")
        delay(1000)

        addTask("Payload Injection", "RUNNING", "Pushing staged network payload ($payload) dynamic memory frames...")
        delay(1500)

        // 90% success on vulnerable nodes for teaching purposes, 10% demo fails or block state
        val isVulnNode = _workspaces.value.flatMap { it.hosts }.find { it.ip == targetIp }?.vulnerabilities?.any {
            it.exploitModule == module.path
        } ?: false

        if (!isVulnNode) {
            addTask("Exploit Failed", "FAILED", "Target IP $rhost did not exhibit CVE preconditions for ${module.name}. Connection closed.")
            return null
        }

        addTask("Session Created", "COMPLETED", "Meterpreter Stage v2 successfully loaded. Spawning virtual terminal channel.")

        // Create the active terminal session
        val sessionId = (1000 + _activeSessions.value.size).toString()
        val tunnelString = "$lhost:$lport <-> $rhost:$rport"
        val newSession = ActiveSession(
            id = sessionId,
            type = if (payload.contains("meterpreter")) "meterpreter" else "shell",
            targetHostIp = targetIp,
            localHostInfo = "$lhost:$lport",
            tunnelString = tunnelString,
            logs = listOf(
                ConsoleLine("[*] Started reverse TCP handler on $lhost:$lport", ConsoleLineType.SYSTEM),
                ConsoleLine("[*] Target system identified: $rhost ($rport)", ConsoleLineType.INFO),
                ConsoleLine("[*] Sending Stage (200451 bytes) to $rhost", ConsoleLineType.INFO),
                ConsoleLine("[+] Meterpreter session $sessionId opened ($tunnelString) at ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())}", ConsoleLineType.SUCCESS),
                ConsoleLine("meterpreter > ", ConsoleLineType.INPUT)
            )
        )

        // Update selected host in workspace to point to this connection
        val currentWorkspaces = _workspaces.value.map { ws ->
            if (ws.id == _selectedWorkspaceId.value) {
                val updatedHosts = ws.hosts.map { host ->
                    if (host.ip == targetIp) {
                        host.copy(activeSessionId = sessionId, threatLevel = ThreatLevel.CRITICAL)
                    } else host
                }
                ws.copy(hosts = updatedHosts)
            } else ws
        }
        _workspaces.value = currentWorkspaces
        _activeSessions.value = _activeSessions.value + newSession

        // Update corresponding listener stats
        val lportInt = lport.toIntOrNull() ?: 4444
        _listeners.value = _listeners.value.map { lst ->
            if (lst.port == lportInt) {
                lst.copy(
                    activePayloadsCount = lst.activePayloadsCount + 1,
                    associatedSessionIds = lst.associatedSessionIds + sessionId
                )
            } else lst
        }

        return newSession
    }

    // Handles user mock commands within open meterpreter terminals
    fun executeSessionCommand(sessionId: String, commandInput: String) {
        val cleanCommand = commandInput.trim()
        if (cleanCommand.isEmpty()) return

        val sessionList = _activeSessions.value.map { session ->
            if (session.id == sessionId) {
                val newLogs = session.logs.toMutableList()
                // Replace trailing prompt log or insert preceding action
                if (newLogs.lastOrNull()?.text == "meterpreter > ") {
                    newLogs.removeAt(newLogs.size - 1)
                }

                newLogs.add(ConsoleLine("meterpreter > $cleanCommand", ConsoleLineType.INPUT))

                val responses = when (cleanCommand.lowercase()) {
                    "help" -> listOf(
                        ConsoleLine("Core Commands\n=============\n", ConsoleLineType.SYSTEM),
                        ConsoleLine("  command       Description", ConsoleLineType.SYSTEM),
                        ConsoleLine("  -------       -----------", ConsoleLineType.SYSTEM),
                        ConsoleLine("  sysinfo       Get system properties (OS, Arch, Computer Name)", ConsoleLineType.INFO),
                        ConsoleLine("  getuid        Retrieve the identity of the running process", ConsoleLineType.INFO),
                        ConsoleLine("  ps            List active process footprints", ConsoleLineType.INFO),
                        ConsoleLine("  hashdump      Extract NTLM credential hashes (SAM Database)", ConsoleLineType.INFO),
                        ConsoleLine("  pivoting      Setup auto_route subnet tunnels for classroom CTF", ConsoleLineType.INFO),
                        ConsoleLine("  screenshot    Capture graphics frame buffer evidence", ConsoleLineType.INFO),
                        ConsoleLine("  shell         Spawn regular command shell", ConsoleLineType.INFO)
                    )
                    "sysinfo" -> listOf(
                        ConsoleLine("Computer        : SEC-SRV-UOA-CLASS", ConsoleLineType.SUCCESS),
                        ConsoleLine("OS              : Windows Server 2012 R2 (6.2 Build 9200, x64)", ConsoleLineType.INFO),
                        ConsoleLine("Architecture    : x64", ConsoleLineType.INFO),
                        ConsoleLine("System Language : en_AU (English Australia)", ConsoleLineType.INFO),
                        ConsoleLine("Meterpreter     : x64/windows", ConsoleLineType.INFO)
                    )
                    "getuid" -> listOf(
                        ConsoleLine("Server username: NT AUTHORITY\\SYSTEM (Administrative Root!)", ConsoleLineType.SUCCESS)
                    )
                    "ps" -> listOf(
                        ConsoleLine("PID   Name                 Arch  Session  User", ConsoleLineType.SYSTEM),
                        ConsoleLine("---   ----                 ----  -------  ----", ConsoleLineType.SYSTEM),
                        ConsoleLine("0     [System Process]     x64   0        NT AUTHORITY\\SYSTEM", ConsoleLineType.INFO),
                        ConsoleLine("4     System               x64   0        NT AUTHORITY\\SYSTEM", ConsoleLineType.INFO),
                        ConsoleLine("420   lsass.exe            x64   0        NT AUTHORITY\\SYSTEM", ConsoleLineType.INFO),
                        ConsoleLine("1124  explorer.exe         x64   1        AdelaideCyberStudent", ConsoleLineType.INFO),
                        ConsoleLine("3152  httpd.exe            x64   0        NT AUTHORITY\\SYSTEM", ConsoleLineType.INFO)
                    )
                    "hashdump" -> {
                        // Deliver credentials hash table contextually
                        val ws = _workspaces.value.find { it.id == _selectedWorkspaceId.value }
                        val credentialsAdded = ws?.credentials?.any { it.username == "Administrator" } ?: false
                        if (!credentialsAdded) {
                            // Add Administrator credential to classroom scope automatically!
                            addEvidence(
                                title = "Metasploit hashdump outcome (NTLM)",
                                type = "Shell Hash",
                                data = "Administrator:500:aad3b435b51404eeaa3b435b51404ee:31d6cfe0d16ae931b73c59d7e0c089c0:::",
                                examinerNotes = "Successful privilege escalation on Windows Target via SMB EternalBlue module exploit."
                            )
                            // Push actual credential object
                            pushCredentialToCurrentWS(
                                username = "Administrator",
                                value = "31d6cfe0d16ae931b73c59d7e0c089c0 (NTLM Hash)",
                                sourceIp = session.targetHostIp
                            )
                        }

                        listOf(
                            ConsoleLine("[*] Dumping security account manager hashes...", ConsoleLineType.INFO),
                            ConsoleLine("Administrator:500:aad3b435b51404eeaa3b435b51404ee:31d6cfe0d16ae931b73c59d7e0c089c0:::", ConsoleLineType.SUCCESS),
                            ConsoleLine("Guest:501:aad3b435b51404eeaa3b435b51404ee:31d6cfe0d16ae931b73c59d7e0c089c0:::", ConsoleLineType.INFO),
                            ConsoleLine("AdelaideCyberStudent:1002:aad3b435b51404eed3b435b514a:c6204eff3eab7f2924197e44a49c:::", ConsoleLineType.INFO),
                            ConsoleLine("[+] Successfully exported credentials to Workspace Repository Credentials Manager.", ConsoleLineType.SUCCESS)
                        )
                    }
                    "screenshot" -> {
                        // Capture visual screenshot
                        addEvidence(
                            title = "Target GUI active desktop frames",
                            type = "Screenshot",
                            data = "https://images.unsplash.com/photo-1548092372-0d1bd40894a3?w=500",
                            examinerNotes = "Visual forensic proof of Windows administrative explorer session logged in."
                        )
                        listOf(
                            ConsoleLine("[*] Querying graphic device contexts on target...", ConsoleLineType.INFO),
                            ConsoleLine("[+] Captured screensaver context on file: /root/.msf4/loot/uoa_screenshot.png", ConsoleLineType.SUCCESS),
                            ConsoleLine("[+] Preview added to Evidence Locker viewport.", ConsoleLineType.SUCCESS)
                        )
                    }
                    "pivoting" -> {
                        // Setup routing pivot
                        setupPivotOnCurrentHost(session.targetHostIp)
                        listOf(
                            ConsoleLine("[*] Injecting subnet routes (auto_route) into Metasploit routing engine...", ConsoleLineType.INFO),
                            ConsoleLine("[+] Subnet tunnel established: 10.150.22.0/24 through active session ${session.id}.", ConsoleLineType.SUCCESS),
                            ConsoleLine("[+] Host node on network graph updated with green routing pivot loop.", ConsoleLineType.SUCCESS)
                        )
                    }
                    else -> listOf(
                        ConsoleLine("[-] Unknown Meterpreter operation '$cleanCommand'. Type 'help' to review student commands list.", ConsoleLineType.ERROR)
                    )
                }

                newLogs.addAll(responses)
                newLogs.add(ConsoleLine("meterpreter > ", ConsoleLineType.INPUT))
                session.copy(logs = newLogs)
            } else session
        }
        _activeSessions.value = sessionList
    }

    fun createMsfConsole(type: String = "Standard", count: Int = 1) {
        repeat(count) {
            val nextNum = _msfConsoles.value.size + 1
            val newId = "console_${UUID.randomUUID().toString().take(6)}"
            
            val bannerType = when (type.lowercase()) {
                "exploit" -> {
                    listOf(
                        ConsoleLine("               ,   ,_                  ", ConsoleLineType.SYSTEM),
                        ConsoleLine("            _  |\\_//|  _               ", ConsoleLineType.SYSTEM),
                        ConsoleLine("           / \\/     \\/ \\              ", ConsoleLineType.SYSTEM),
                        ConsoleLine("          {   | > < |   }              ", ConsoleLineType.SYSTEM),
                        ConsoleLine("           \\_ /_v_v_\\ _/               ", ConsoleLineType.SYSTEM),
                        ConsoleLine("\n      =[ metasploit v6.3.26-dev [EXPLOIT RUNNER]         ]", ConsoleLineType.SUCCESS),
                        ConsoleLine("+ -- --=[ Targeted active payload delivery framework     ]", ConsoleLineType.SUCCESS),
                        ConsoleLine("\nType 'search <keyword>' to locate high-severity vulnerabilities.", ConsoleLineType.INFO),
                        ConsoleLine("\nmsf6 > ", ConsoleLineType.INPUT)
                    )
                }
                "scanner" -> {
                    listOf(
                        ConsoleLine("              ,----------------,       ", ConsoleLineType.SYSTEM),
                        ConsoleLine("              |  [SCAN RUNNER] |       ", ConsoleLineType.SYSTEM),
                        ConsoleLine("              '----------------'       ", ConsoleLineType.SYSTEM),
                        ConsoleLine("\n      =[ metasploit v6.3.26-dev [NETWORK SCANNER]        ]", ConsoleLineType.SUCCESS),
                        ConsoleLine("+ -- --=[ Integrated with DB Nmap & host discovery engine  ]", ConsoleLineType.SUCCESS),
                        ConsoleLine("\nType 'db_nmap' to map your dynamic lab sandbox topology.", ConsoleLineType.INFO),
                        ConsoleLine("\nmsf6 > ", ConsoleLineType.INPUT)
                    )
                }
                "post" -> {
                    listOf(
                        ConsoleLine("                 _  ---  _             ", ConsoleLineType.SYSTEM),
                        ConsoleLine("              /\\/         \\/\\          ", ConsoleLineType.SYSTEM),
                        ConsoleLine("              |  (POST-EXP) |          ", ConsoleLineType.SYSTEM),
                        ConsoleLine("              \\/\\_       _/\\/          ", ConsoleLineType.SYSTEM),
                        ConsoleLine("\n      =[ metasploit v6.3.26-dev [POST-EXPLOIT HUB]       ]", ConsoleLineType.SUCCESS),
                        ConsoleLine("+ -- --=[ Access verification, token auditing, hash dump  ]", ConsoleLineType.SUCCESS),
                        ConsoleLine("\nReady. Check 'sessions' to connect your active tunnels.", ConsoleLineType.INFO),
                        ConsoleLine("\nmsf6 > ", ConsoleLineType.INPUT)
                    )
                }
                else -> {
                    listOf(
                        ConsoleLine("                   .,------,.", ConsoleLineType.SYSTEM),
                        ConsoleLine("                ,:/_._._._\\:,", ConsoleLineType.SYSTEM),
                        ConsoleLine("              ,/_:_:_:_:_:_:\\,", ConsoleLineType.SYSTEM),
                        ConsoleLine("            ,/: : : : : : : :\\,", ConsoleLineType.SYSTEM),
                        ConsoleLine("            | : : : : : : : : :|", ConsoleLineType.SYSTEM),
                        ConsoleLine("            \\/:_._._._._._._._/:", ConsoleLineType.SYSTEM),
                        ConsoleLine("             \\_:_:_:_:_:_:_:_/", ConsoleLineType.SYSTEM),
                        ConsoleLine("              | : : : : : : :|", ConsoleLineType.SYSTEM),
                        ConsoleLine("              \\_:_:_:_:_:_:_/", ConsoleLineType.SYSTEM),
                        ConsoleLine("               \\_:_:_:_:_:_/", ConsoleLineType.SYSTEM),
                        ConsoleLine("                \\_:_:_:_:_/", ConsoleLineType.SYSTEM),
                        ConsoleLine("                 \\_:_:_:_/", ConsoleLineType.SYSTEM),
                        ConsoleLine("                  \\_:_:/", ConsoleLineType.SYSTEM),
                        ConsoleLine("                   \\_:/", ConsoleLineType.SYSTEM),
                        ConsoleLine("                    `/'", ConsoleLineType.SYSTEM),
                        ConsoleLine("\n      =[ metasploit v6.3.26-dev                          ]", ConsoleLineType.SUCCESS),
                        ConsoleLine("+ -- --=[ 2301 exploits - 1205 auxiliary - 411 post       ]", ConsoleLineType.SUCCESS),
                        ConsoleLine("+ -- --=[ 968 payloads - 45 encoders - 11 nops            ]", ConsoleLineType.SUCCESS),
                        ConsoleLine("+ -- --=[ 9 templates - 4 evasions                        ]", ConsoleLineType.SUCCESS),
                        ConsoleLine("\nMetasploit Console #$nextNum initialized.", ConsoleLineType.SUCCESS),
                        ConsoleLine("Ready. Type 'help' to review basic security commands.", ConsoleLineType.INFO),
                        ConsoleLine("\nmsf6 > ", ConsoleLineType.INPUT)
                    )
                }
            }

            val newConsole = MsfConsoleInstance(
                id = newId,
                name = if (type == "Standard") "msfconsole #$nextNum" else "${type} Console #$nextNum",
                logs = bannerType
            )
            _msfConsoles.value = _msfConsoles.value + newConsole
            _selectedConsoleId.value = newId
        }
        val spawnedText = if (count > 1) "Created $count active secondary msfconsoles ($type)" else "Created active secondary msfconsole ($type)"
        addTask("Console Spawned", "COMPLETED", spawnedText)
    }

    fun deleteMsfConsole(consoleId: String) {
        val keep = _msfConsoles.value.filter { it.id != consoleId }
        _msfConsoles.value = keep
        if (_selectedConsoleId.value == consoleId && keep.isNotEmpty()) {
            _selectedConsoleId.value = keep.first().id
        }
        addTask("Console Removed", "COMPLETED", "Terminated secondary msfconsole instance: $consoleId")
    }

    fun selectConsole(consoleId: String) {
        _selectedConsoleId.value = consoleId
    }

    fun executeConsoleCommand(consoleId: String, commandInput: String) {
        val cleanCommand = commandInput.trim()
        if (cleanCommand.isEmpty()) return

        _msfConsoles.value = _msfConsoles.value.map { console ->
            if (console.id == consoleId) {
                val newLogs = console.logs.toMutableList()
                
                // Add command log, remove the trailing placeholder input line
                if (newLogs.lastOrNull()?.type == ConsoleLineType.INPUT && newLogs.lastOrNull()?.text?.trim()?.endsWith(">") == true) {
                    newLogs.removeAt(newLogs.size - 1)
                }
                newLogs.add(ConsoleLine("${console.currentPrompt}$cleanCommand", ConsoleLineType.INPUT))

                val args = cleanCommand.split("\\s+".toRegex()).filter { it.isNotBlank() }
                if (args.isEmpty()) {
                    newLogs.add(ConsoleLine(console.currentPrompt, ConsoleLineType.INPUT))
                    return@map console.copy(logs = newLogs)
                }
                
                val cmd = args[0].lowercase()

                var nextModulePath = console.activeModulePath
                var nextPrompt = console.currentPrompt
                val nextTempOptions = console.tempOptions.toMutableMap()

                val responseLogs = mutableListOf<ConsoleLine>()

                when (cmd) {
                    "help" -> {
                        responseLogs.add(ConsoleLine("Core msfconsole Commands:", ConsoleLineType.SYSTEM))
                        responseLogs.add(ConsoleLine("  help                      - Show standard educational commands", ConsoleLineType.INFO))
                        responseLogs.add(ConsoleLine("  search <keyword>          - Search vulnerability modules list", ConsoleLineType.INFO))
                        responseLogs.add(ConsoleLine("  use <module_path|index>   - Load specific Metasploit exploit/scanner", ConsoleLineType.INFO))
                        responseLogs.add(ConsoleLine("  show options              - Show available variables for selected module", ConsoleLineType.INFO))
                        responseLogs.add(ConsoleLine("  set <var_name> <value>    - Assign values to module parameters", ConsoleLineType.INFO))
                        responseLogs.add(ConsoleLine("  back                      - Close module context and return to root", ConsoleLineType.INFO))
                        responseLogs.add(ConsoleLine("  exploit                   - Run/Launch chosen trigger payload", ConsoleLineType.INFO))
                        responseLogs.add(ConsoleLine("  run                       - Alias for 'exploit'", ConsoleLineType.INFO))
                        responseLogs.add(ConsoleLine("  sessions                  - List existing interactive shells", ConsoleLineType.INFO))
                        responseLogs.add(ConsoleLine("  db_nmap <args>            - Simulation of Nmap import tool (e.g. database, linux)", ConsoleLineType.INFO))
                    }
                    "search" -> {
                        if (args.size < 2) {
                            responseLogs.add(ConsoleLine("Usage: search <keyword>", ConsoleLineType.ERROR))
                        } else {
                            val kw = args[1].lowercase()
                            val matches = _modules.value.filter { 
                                it.path.lowercase().contains(kw) || it.name.lowercase().contains(kw) || it.description.lowercase().contains(kw)
                            }
                            if (matches.isEmpty()) {
                                responseLogs.add(ConsoleLine("No matching modules found.", ConsoleLineType.INFO))
                            } else {
                                responseLogs.add(ConsoleLine("Matching Modules:", ConsoleLineType.SYSTEM))
                                responseLogs.add(ConsoleLine("=================", ConsoleLineType.SYSTEM))
                                responseLogs.add(ConsoleLine(String.format("  %-3s  %-42s  %-10s", "#", "Name", "Rank"), ConsoleLineType.SYSTEM))
                                responseLogs.add(ConsoleLine(String.format("  %-3s  %-42s  %-10s", "---", "----", "----"), ConsoleLineType.SYSTEM))
                                matches.forEachIndexed { index, mod ->
                                    responseLogs.add(ConsoleLine(String.format("  %-3d  %-42s  %-10s", index, mod.path, mod.rank), ConsoleLineType.INFO))
                                }
                            }
                        }
                    }
                    "use" -> {
                        if (args.size < 2) {
                            responseLogs.add(ConsoleLine("Usage: use <module_path | module_index>", ConsoleLineType.ERROR))
                        } else {
                            val searchArg = args[1]
                            val index = searchArg.toIntOrNull()
                            val mod = if (index != null) {
                                _modules.value.getOrNull(index)
                            } else {
                                _modules.value.find { it.path == searchArg || it.path.endsWith(searchArg) }
                            }

                            if (mod != null) {
                                nextModulePath = mod.path
                                val shortName = mod.path.substringAfterLast("/")
                                nextPrompt = "msf6 exploit($shortName) > "
                                responseLogs.add(ConsoleLine("[*] Using module: ${mod.path}", ConsoleLineType.SUCCESS))
                                responseLogs.add(ConsoleLine("[*] Default target configured: " + (mod.options["RHOSTS"]?.currentValue ?: "10.150.21.12"), ConsoleLineType.INFO))
                                _selectedModule.value = mod
                            } else {
                                responseLogs.add(ConsoleLine("[-] Could not find module: $searchArg", ConsoleLineType.ERROR))
                            }
                        }
                    }
                    "show" -> {
                        if (args.size < 2 || args[1].lowercase() != "options") {
                            responseLogs.add(ConsoleLine("Usage: show options", ConsoleLineType.ERROR))
                        } else {
                            if (nextModulePath == null) {
                                responseLogs.add(ConsoleLine("No active module selected. Type 'use <module>' to select an exploit path.", ConsoleLineType.ERROR))
                            } else {
                                val mod = _modules.value.find { it.path == nextModulePath }
                                if (mod != null) {
                                    responseLogs.add(ConsoleLine("Module options (${mod.path}):", ConsoleLineType.SYSTEM))
                                    responseLogs.add(ConsoleLine("=========================================================================", ConsoleLineType.SYSTEM))
                                    responseLogs.add(ConsoleLine(String.format("  %-12s  %-16s  %-8s  %-30s", "Name", "Current Setting", "Required", "Description"), ConsoleLineType.SYSTEM))
                                    responseLogs.add(ConsoleLine(String.format("  %-12s  %-16s  %-8s  %-30s", "----", "---------------", "--------", "-----------"), ConsoleLineType.SYSTEM))
                                    mod.options.forEach { (name, opt) ->
                                        val actualVal = nextTempOptions[name] ?: opt.currentValue
                                        responseLogs.add(ConsoleLine(String.format("  %-12s  %-16s  %-8s  %-30s", name, actualVal, opt.isRequired.toString(), opt.description), ConsoleLineType.INFO))
                                    }
                                }
                            }
                        }
                    }
                    "set" -> {
                        if (args.size < 3) {
                            responseLogs.add(ConsoleLine("Usage: set <variable> <value>", ConsoleLineType.ERROR))
                        } else {
                            val varName = args[1]
                            val varVal = args.drop(2).joinToString(" ")
                            if (nextModulePath == null) {
                                responseLogs.add(ConsoleLine("[-] No active module selected to set options! Use 'use <module>' first.", ConsoleLineType.ERROR))
                            } else {
                                val mod = _modules.value.find { it.path == nextModulePath }
                                val optionFound = mod?.options?.keys?.find { it.lowercase() == varName.lowercase() }
                                if (optionFound != null) {
                                    nextTempOptions[optionFound] = varVal
                                    responseLogs.add(ConsoleLine("$optionFound => $varVal", ConsoleLineType.SUCCESS))
                                    updateSelectedModuleOption(optionFound, varVal)
                                } else {
                                    nextTempOptions[varName] = varVal
                                    responseLogs.add(ConsoleLine("$varName => $varVal", ConsoleLineType.SUCCESS))
                                }
                            }
                        }
                    }
                    "back" -> {
                        if (nextModulePath != null) {
                            responseLogs.add(ConsoleLine("[*] Unselecting module ${nextModulePath}", ConsoleLineType.INFO))
                            nextModulePath = null
                            nextPrompt = "msf6 > "
                        } else {
                            responseLogs.add(ConsoleLine("Already at root context.", ConsoleLineType.INFO))
                        }
                    }
                    "exploit", "run" -> {
                        if (nextModulePath == null) {
                            responseLogs.add(ConsoleLine("[-] No active module loaded to execute. Type 'use <module>' first.", ConsoleLineType.ERROR))
                        } else {
                            val mod = _modules.value.find { it.path == nextModulePath }
                            if (mod != null) {
                                responseLogs.add(ConsoleLine("[*] Exploit running against local lab network...", ConsoleLineType.INFO))
                                val rhosts = nextTempOptions["RHOSTS"] ?: mod.options["RHOSTS"]?.currentValue ?: "10.150.21.12"
                                responseLogs.add(ConsoleLine("[*] Triggering exploits payload callback stream targets: $rhosts", ConsoleLineType.INFO))
                                runConsoleExploitSimulation(consoleId, mod, rhosts)
                            }
                        }
                    }
                    "sessions" -> {
                        if (args.size >= 3 && args[1] == "-i") {
                            val sessId = args[2]
                            val exist = _activeSessions.value.any { it.id == sessId }
                            if (exist) {
                                responseLogs.add(ConsoleLine("[*] Switching workspace focus context to session $sessId...", ConsoleLineType.SUCCESS))
                                _selectedSessionId.value = sessId
                            } else {
                                responseLogs.add(ConsoleLine("[-] Session ID $sessId does not exist at present.", ConsoleLineType.ERROR))
                            }
                        } else {
                            if (_activeSessions.value.isEmpty()) {
                                responseLogs.add(ConsoleLine("No active sessions currently open.", ConsoleLineType.INFO))
                            } else {
                                responseLogs.add(ConsoleLine("Active Sessions:", ConsoleLineType.SYSTEM))
                                responseLogs.add(ConsoleLine("===============", ConsoleLineType.SYSTEM))
                                responseLogs.add(ConsoleLine(String.format("  %-4s  %-12s  %-12s  %-30s", "ID", "Type", "RHOST", "Information"), ConsoleLineType.SYSTEM))
                                _activeSessions.value.forEach { s ->
                                    responseLogs.add(ConsoleLine(String.format("  %-4s  %-12s  %-12s  %-30s", s.id, s.type, s.targetHostIp, s.tunnelString), ConsoleLineType.INFO))
                                }
                            }
                        }
                    }
                    "db_nmap" -> {
                        responseLogs.add(ConsoleLine("[*] db_nmap: Triggering active scanner module integrations...", ConsoleLineType.INFO))
                        if (args.size < 2) {
                            responseLogs.add(ConsoleLine("db_nmap: importing standard Windows EternalBlue lab targets...", ConsoleLineType.INFO))
                            importNmapScan("database microsoft-ds Active Directory SMB")
                            responseLogs.add(ConsoleLine("[+] db_nmap: Imported PROD-DB-WIN successfully into database hosts.", ConsoleLineType.SUCCESS))
                        } else {
                            val scanText = args.drop(1).joinToString(" ")
                            importNmapScan(scanText)
                            responseLogs.add(ConsoleLine("[+] db_nmap scan finished. Hosts updated in Topology list.", ConsoleLineType.SUCCESS))
                        }
                    }
                    else -> {
                        responseLogs.add(ConsoleLine("[-] Background executable command: '$cleanCommand' executed on sandbox console runtime context.", ConsoleLineType.INFO))
                        responseLogs.add(ConsoleLine("Type 'help' to check standard valid Metasploit Pro CLI modules and controls.", ConsoleLineType.ERROR))
                    }
                }

                newLogs.addAll(responseLogs)
                newLogs.add(ConsoleLine(nextPrompt, ConsoleLineType.INPUT))
                console.copy(
                    logs = newLogs,
                    activeModulePath = nextModulePath,
                    currentPrompt = nextPrompt,
                    tempOptions = nextTempOptions
                )
            } else console
        }
    }

    private fun runConsoleExploitSimulation(consoleId: String, mod: MetasploitModule, targetIp: String) {
        repositoryScope.launch {
            delay(1000)
            appendConsoleLog(consoleId, ConsoleLine("[*] Handshaking target port 445 SMB protocol...", ConsoleLineType.INFO))
            delay(1200)
            appendConsoleLog(consoleId, ConsoleLine("[*] Injecting staged shell framework payload into remote system kernel...", ConsoleLineType.INFO))
            delay(1500)
            val sessionCreated = executeSimulatedExploit(mod, targetIp)
            if (sessionCreated != null) {
                appendConsoleLog(consoleId, ConsoleLine("[+] Direct Meterpreter callback succeeded!", ConsoleLineType.SUCCESS))
                appendConsoleLog(consoleId, ConsoleLine("[+] Opened interactive Session #${sessionCreated.id} on target $targetIp", ConsoleLineType.SUCCESS))
            } else {
                appendConsoleLog(consoleId, ConsoleLine("[-] Exploit failed: Vulnerability validation constraint failed.", ConsoleLineType.ERROR))
            }
            appendConsoleLog(consoleId, ConsoleLine(_msfConsoles.value.find { it.id == consoleId }?.currentPrompt ?: "msf6 > ", ConsoleLineType.INPUT))
        }
    }

    private fun appendConsoleLog(consoleId: String, line: ConsoleLine) {
        _msfConsoles.value = _msfConsoles.value.map { console ->
            if (console.id == consoleId) {
                val newLogs = console.logs.toMutableList()
                if (newLogs.lastOrNull()?.type == ConsoleLineType.INPUT && newLogs.lastOrNull()?.text?.trim()?.endsWith(">") == true) {
                    newLogs.removeAt(newLogs.size - 1)
                }
                newLogs.add(line)
                console.copy(logs = newLogs)
            } else console
        }
    }

    private fun setupPivotOnCurrentHost(ip: String) {
        val currentWorkspaces = _workspaces.value.map { ws ->
            if (ws.id == _selectedWorkspaceId.value) {
                val updatedHosts = ws.hosts.map { host ->
                    if (host.ip == ip) {
                        host.copy(isPivoted = true)
                    } else host
                }
                ws.copy(hosts = updatedHosts)
            } else ws
        }
        _workspaces.value = currentWorkspaces
        addTask("Network Pivot Set", "COMPLETED", "Pivoted virtual routing socks network through host $ip")
    }

    private fun pushCredentialToCurrentWS(username: String, value: String, sourceIp: String) {
        val newCred = Credential(
            id = UUID.randomUUID().toString(),
            username = username,
            value = value,
            sourceHostIp = sourceIp,
            captureTime = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
        )
        val currentWorkspaces = _workspaces.value.map { ws ->
            if (ws.id == _selectedWorkspaceId.value) {
                ws.copy(credentials = ws.credentials + newCred)
            } else ws
        }
        _workspaces.value = currentWorkspaces
    }

    private fun initializeDefaultData() {
        // Set server container connected by default
        _serverConfig.value = ServerConfig(
            host = "192.168.1.100",
            port = 55553,
            useSsl = true,
            token = "msf_token_universal_dev_scope",
            connectionStatus = ConnectionStatus.CONNECTED
        )

        // Seed default standard consoles
        _msfConsoles.value = listOf(
            MsfConsoleInstance(
                id = "console_1",
                name = "msfconsole #1",
                logs = listOf(
                    ConsoleLine("                   .,------,.", ConsoleLineType.SYSTEM),
                    ConsoleLine("                ,:/_._._._\\:,", ConsoleLineType.SYSTEM),
                    ConsoleLine("              ,/_:_:_:_:_:_:\\,", ConsoleLineType.SYSTEM),
                    ConsoleLine("            ,/: : : : : : : :\\,", ConsoleLineType.SYSTEM),
                    ConsoleLine("            | : : : : : : : : :|", ConsoleLineType.SYSTEM),
                    ConsoleLine("            \\/:_._._._._._._._/:", ConsoleLineType.SYSTEM),
                    ConsoleLine("             \\_:_:_:_:_:_:_:_/", ConsoleLineType.SYSTEM),
                    ConsoleLine("              | : : : : : : :|", ConsoleLineType.SYSTEM),
                    ConsoleLine("              \\_:_:_:_:_:_:_/", ConsoleLineType.SYSTEM),
                    ConsoleLine("               \\_:_:_:_:_:_/", ConsoleLineType.SYSTEM),
                    ConsoleLine("                \\_:_:_:_:_/", ConsoleLineType.SYSTEM),
                    ConsoleLine("                 \\_:_:_:_/", ConsoleLineType.SYSTEM),
                    ConsoleLine("                  \\_:_:/", ConsoleLineType.SYSTEM),
                    ConsoleLine("                   \\_:/", ConsoleLineType.SYSTEM),
                    ConsoleLine("                    `/'", ConsoleLineType.SYSTEM),
                    ConsoleLine("\n      =[ metasploit v6.3.26-dev                          ]", ConsoleLineType.SUCCESS),
                    ConsoleLine("+ -- --=[ 2301 exploits - 1205 auxiliary - 411 post       ]", ConsoleLineType.SUCCESS),
                    ConsoleLine("+ -- --=[ 968 payloads - 45 encoders - 11 nops            ]", ConsoleLineType.SUCCESS),
                    ConsoleLine("+ -- --=[ 9 templates - 4 evasions                        ]", ConsoleLineType.SUCCESS),
                    ConsoleLine("\nMetasploit Pro console active. Secure network topology connected.", ConsoleLineType.INFO),
                    ConsoleLine("Type 'help' to review basic security commands.", ConsoleLineType.INFO),
                    ConsoleLine("\nmsf6 > ", ConsoleLineType.INPUT)
                )
            )
        )
        _selectedConsoleId.value = "console_1"

        // Seed a default active interactive Meterpreter session on the vulnerable host
        val defaultSession = ActiveSession(
            id = "1000",
            type = "meterpreter",
            targetHostIp = "10.150.21.12",
            localHostInfo = "10.150.32.14:4444",
            tunnelString = "10.150.32.14:4444 <-> 10.150.21.12:445",
            logs = listOf(
                ConsoleLine("[*] Started reverse TCP handler on 10.150.32.14:4444", ConsoleLineType.SYSTEM),
                ConsoleLine("[*] Target system identified: 10.150.21.12 (SMB - port 445)", ConsoleLineType.INFO),
                ConsoleLine("[*] Sending Stage (200451 bytes) to 10.150.21.12", ConsoleLineType.INFO),
                ConsoleLine("[+] Meterpreter session 1000 opened (10.150.32.14:4444 <-> 10.150.21.12:445) at 16:52", ConsoleLineType.SUCCESS),
                ConsoleLine("meterpreter > sysinfo", ConsoleLineType.INPUT),
                ConsoleLine("Computer        : SEC-SRV-CORP-AD", ConsoleLineType.SUCCESS),
                ConsoleLine("OS              : Windows Server 2012 R2 (6.2 Build 9200, x64)", ConsoleLineType.INFO),
                ConsoleLine("Architecture    : x64", ConsoleLineType.INFO),
                ConsoleLine("System Language : en_US (English United States)", ConsoleLineType.INFO),
                ConsoleLine("Meterpreter     : x64/windows", ConsoleLineType.INFO),
                ConsoleLine("meterpreter > ", ConsoleLineType.INPUT)
            )
        )
        _activeSessions.value = listOf(defaultSession)
        _selectedSessionId.value = "1000"

        _listeners.value = listOf(
            Listener(
                id = "list_default_1",
                name = "exploit/multi/handler",
                payload = "windows/meterpreter/reverse_tcp",
                port = 4444,
                activePayloadsCount = 1,
                associatedSessionIds = listOf("1000")
            ),
            Listener(
                id = "list_default_2",
                name = "exploit/multi/handler",
                payload = "linux/meterpreter/reverse_tcp",
                port = 8080,
                activePayloadsCount = 0,
                associatedSessionIds = emptyList()
            )
        )

        val ws1 = Workspace(
            id = "ws_lab3_adelaide",
            name = "Project Enterprise Assessment",
            description = "Target scope for high-assurance security audit, SMB validation, and post-exploitation credential verification.",
            createTime = "2026-05-29",
            hosts = listOf(
                Host(
                    id = "host_1",
                    ip = "10.150.21.5",
                    name = "SEC-SRV-WEB-LINUX",
                    os = "Ubuntu Linux 20.04 (Web Container)",
                    osIcon = "linux",
                    threatLevel = ThreatLevel.LOW,
                    xPos = 220f,
                    yPos = 380f,
                    services = listOf(
                        Service("s1", 80, "tcp", "http", "Apache HTTPD 2.4.41 (Tomcat Container)"),
                        Service("s2", 22, "tcp", "ssh", "OpenSSH 8.2p1 (Ubuntu Security Gateway)")
                    ),
                    vulnerabilities = listOf(
                        Vulnerability(
                            id = "v1",
                            cve = "CVE-2020-1938",
                            title = "Apache Tomcat AJP File Read/Inclusion",
                            cvss = 9.8,
                            description = "Ghostcat vulnerability in Tomcat connectors allows unauthenticated read and arbitrary injection of workspace files.",
                            exploitModule = "exploit/multi/http/tomcat_mgr_upload",
                            remediation = "Upgrade to Tomcat v8.5.51 or apply credential binds on internal AJP connectors."
                        )
                    )
                ),
                Host(
                    id = "host_2",
                    ip = "10.150.21.12",
                    name = "SEC-SRV-AD-SQL",
                    os = "Windows Server 2012 R2 Standard",
                    osIcon = "windows",
                    threatLevel = ThreatLevel.CRITICAL, // Elevated because session is active
                    activeSessionId = "1000",          // Links pre-seeded active session
                    xPos = 490f,
                    yPos = 210f,
                    services = listOf(
                        Service("s3", 445, "tcp", "microsoft-ds", "Active Directory SMB Workgroup shares"),
                        Service("s4", 3389, "tcp", "ms-wbt-server", "Remote Desktop Gateway Protocol Liaison"),
                        Service("s5", 1433, "tcp", "ms-sql-s", "Microsoft SQL Server Express 2017 database bindings")
                    ),
                    vulnerabilities = listOf(
                        Vulnerability(
                            id = "v2",
                            cve = "CVE-2017-0143",
                            title = "MS17-010 EternalBlue SMB System Remote Code Execution",
                            cvss = 9.3,
                            description = "EternalBlue allows absolute Remote Code Execution because the SMBv1 packet handling fails to check transaction offsets, corrupting system kernels.",
                            exploitModule = "exploit/windows/smb/ms17_010_eternalblue",
                            remediation = "Disable SMBv1 completely on Active Directory endpoints and apply MS17-010 patching packages."
                        )
                    )
                ),
                Host(
                    id = "host_3",
                    ip = "10.150.21.3",
                    name = "CORE-GATEWAY",
                    os = "Cisco IOS Core Security Router",
                    osIcon = "router",
                    threatLevel = ThreatLevel.SAFE,
                    xPos = 760f,
                    yPos = 320f,
                    services = listOf(
                        Service("s6", 23, "tcp", "telnet", "Cisco Telnet Management Interface Ports"),
                        Service("s7", 443, "tcp", "https", "Cisco Adaptive Security Web Dashboard")
                    ),
                    vulnerabilities = emptyList()
                )
            ),
            credentials = listOf(
                Credential("c1", "sys_operator_guest", "SSH Key", "SHA256:88ae9d7cf...", "10.150.21.5", "2026-05-29 12:44:02"),
                Credential("c2", "Administrator", "NTLM Hash", "31d6cfe0d16ae931b73c59d7e0c089c0", "10.150.21.12", "2026-05-29 16:50:22")
            ),
            checkpoints = emptyList(),
            evidenceList = listOf(
                Evidence(
                    id = "ev_screenshot_default",
                    title = "Target GUI active desktop snapshot preview",
                    type = "Screenshot",
                    data = "https://images.unsplash.com/photo-1548092372-0d1bd40894a3?w=500",
                    timestamp = "16:48:15",
                    examinerNotes = "Visual confirmation of Windows standard workstation remote login state."
                ),
                Evidence(
                    id = "ev_hash_default",
                    title = "Metasploit SAM Hashdump output - NTLM key",
                    type = "Shell Hash",
                    data = "Administrator:500:aad3b435b51404eeaa3b435b51404ee:31d6cfe0d16ae931b73c59d7e0c089c0:::",
                    timestamp = "16:50:22",
                    examinerNotes = "Privilege escalation results on secondary SMB target."
                )
            ),
            reports = listOf(
                ReportSummary(
                    id = "rep_default",
                    title = "Security Audit: Enterprise Network Assessment",
                    compiledTime = "2026-05-29 16:51:00",
                    compiledBy = "assessment@phd-research.net",
                    scoreAwarded = "Status: AUDITED",
                    scopeText = "Scope subnet: 10.150.21.0/24 Class B segment network.",
                    executiveSummary = "Conducted authorized security sweeping and validation. Discovered critical SMB liabilities on Directory Services targets, executed EternalBlue validation module, and obtained privileged credential hashes.",
                    remediationCheckpointsText = "Decommission SMBv1 protocol completely; apply corresponding security patches; enforce strict ingress firewall policies."
                )
            )
        )

        val ws2 = Workspace(
            id = "ws_academic_ctf",
            name = "Cloud Prod Environment Scope",
            description = "Staging cloud networks containing core routers, database systems, and active directory structures.",
            createTime = "2026-04-12",
            hosts = listOf(
                Host(
                    id = "host_4",
                    name = "SEC-PROD-FLAGSHIP",
                    ip = "10.150.88.54",
                    os = "Ubuntu Linux Server",
                    osIcon = "linux",
                    threatLevel = ThreatLevel.HIGH,
                    xPos = 350f,
                    yPos = 300f
                )
            )
        )

        _workspaces.value = listOf(ws1, ws2)
        _selectedWorkspaceId.value = "ws_lab3_adelaide"

        // Seed modules list
        _modules.value = listOf(
            MetasploitModule(
                path = "exploit/windows/smb/ms17_010_eternalblue",
                name = "MS17-010 EternalBlue SMBv1 Kernel RCE",
                type = ModuleType.EXPLOIT,
                description = "Vulnerability in Microsoft SMBv1 protocol in Windows systems allows remote kernel pool overflow and unauthenticated remote system privilege escalation.",
                author = "NSA / Shadow Brokers, Rapid7",
                rank = "Excellent",
                targets = listOf("Windows Server 2008 / 2012 / 7 / 10 (x64)"),
                references = listOf("CVE-2017-0143", "MS17-010", "EDB-41891"),
                options = mapOf(
                    "RHOSTS" to ModuleOption("String", true, "", "10.150.21.12", "Target range / host addresses"),
                    "RPORT" to ModuleOption("Port", true, "445", "445", "SMB communication Port bindings"),
                    "PAYLOAD" to ModuleOption("String", true, "windows/meterpreter/reverse_tcp", "windows/meterpreter/reverse_tcp", "Shell delivery payload mechanism"),
                    "LHOST" to ModuleOption("String", true, "10.150.32.14", "10.150.32.14", "Local incoming listener IP address"),
                    "LPORT" to ModuleOption("Port", true, "4444", "4444", "Local callback TCP connection Port")
                )
            ),
            MetasploitModule(
                path = "exploit/multi/http/tomcat_mgr_upload",
                name = "Apache Tomcat Manager Application Upload Exploit",
                type = ModuleType.EXPLOIT,
                description = "Authenticated or vulnerable Apache Tomcat Manager uploads WAR payload modules directly into application pathways, compiling an execute backdoor.",
                author = "MC, Rapid7",
                rank = "Excellent",
                targets = listOf("Java WAR Supported Servers"),
                references = listOf("CVE-2007-1860", "CVE-2010-3882"),
                options = mapOf(
                    "RHOSTS" to ModuleOption("String", true, "", "10.150.21.5", "Host Apache addresses"),
                    "RPORT" to ModuleOption("Port", true, "8080", "80", "Target Web application Port"),
                    "HttpUsername" to ModuleOption("String", false, "tomcat", "tomcat", "Credentials username constraint"),
                    "HttpPassword" to ModuleOption("String", false, "tomcat", "tomcat", "Credentials password constraint")
                )
            ),
            MetasploitModule(
                path = "auxiliary/scanner/portscan/tcp",
                name = "TCP Aggressive Port Range Registry Sweeper",
                type = ModuleType.AUXILIARY,
                description = "Sweeps ranges of hosts looking for active TCP sockets and matches daemon names securely.",
                author = "Carlos Perez",
                rank = "Normal",
                options = mapOf(
                    "RHOSTS" to ModuleOption("String", true, "", "10.150.21.0/24", "Network sweep scope target range"),
                    "PORTS" to ModuleOption("String", true, "21,22,80,443,445,3389,8080", "Specified range ports swept")
                )
            ),
            MetasploitModule(
                path = "post/windows/gather/hashdump",
                name = "Post-Exploit SAM Credentials Hash Extraction",
                type = ModuleType.POST,
                description = "Discovers administrative Windows credentials hashes from decrypted security account manager (SAM) caches.",
                author = "HD Moore",
                rank = "Excellent",
                options = mapOf(
                    "SESSION" to ModuleOption("Integer", true, "1", "1000", "Associated active compromised channel Session ID")
                )
            )
        )

        _tasks.value = listOf(
            TaskLog("t_init", "Initialize Data Stores", "COMPLETED", "12:40:02", "Compiled local security framework profile successfully."),
            TaskLog("t_scan", "Subnet Integrity Sweep", "COMPLETED", "12:44:11", "Detected active network nodes over target subnets.")
        )
    }
}
