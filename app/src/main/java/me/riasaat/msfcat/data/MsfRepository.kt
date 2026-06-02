package me.riasaat.msfcat.data

import android.content.Context
import android.content.SharedPreferences
import me.riasaat.msfcat.data.MsfRpcClient.Companion.intOf
import me.riasaat.msfcat.data.MsfRpcClient.Companion.stringOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID

/**
 * Single source of truth for app state, backed by a **real** Metasploit Framework RPC
 * service (`msfrpcd`). Network-derived data (workspaces, hosts, sessions, consoles,
 * modules, jobs/listeners) is pulled over RPC; app-only concepts (evidence, lab
 * checkpoints, reports, topology positions) are kept as local overlays and merged onto
 * the RPC data so they survive refreshes.
 *
 * The public surface (StateFlows + method signatures) mirrors what the Compose UI expects,
 * so screens collect flows and call mutation functions without knowing about RPC details.
 */
object MsfRepository {

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    @Volatile
    private var rpc: MsfRpcClient? = null

    // Background poller that keeps sessions/listeners live while connected.
    @Volatile
    private var pollJob: Job? = null

    // Persisted connection details so the RPC Tunnel fields prefill on every launch.
    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var appContext: Context? = null

    // Track known session ids so we can notify when a new one opens.
    @Volatile
    private var knownSessionIds: Set<String> = emptySet()
    @Volatile
    private var sessionBaselineReady = false

    // ---- State flows (public surface) -----------------------------------------------------
    private val _serverConfig = MutableStateFlow(ServerConfig())
    val serverConfig: StateFlow<ServerConfig> = _serverConfig.asStateFlow()

    private val _workspaces = MutableStateFlow<List<Workspace>>(emptyList())
    val workspaces: StateFlow<List<Workspace>> = _workspaces.asStateFlow()

    private val _selectedWorkspaceId = MutableStateFlow("")
    val selectedWorkspaceId: StateFlow<String> = _selectedWorkspaceId.asStateFlow()

    private val _activeSessions = MutableStateFlow<List<ActiveSession>>(emptyList())
    val activeSessions: StateFlow<List<ActiveSession>> = _activeSessions.asStateFlow()

    private val _modules = MutableStateFlow<List<MetasploitModule>>(emptyList())
    val modules: StateFlow<List<MetasploitModule>> = _modules.asStateFlow()

    private val _selectedModule = MutableStateFlow<MetasploitModule?>(null)
    val selectedModule: StateFlow<MetasploitModule?> = _selectedModule.asStateFlow()

    private val _tasks = MutableStateFlow<List<TaskLog>>(emptyList())
    val tasks: StateFlow<List<TaskLog>> = _tasks.asStateFlow()

    private val _selectedSessionId = MutableStateFlow("")
    val selectedSessionId: StateFlow<String> = _selectedSessionId.asStateFlow()

    private val _listeners = MutableStateFlow<List<Listener>>(emptyList())
    val listeners: StateFlow<List<Listener>> = _listeners.asStateFlow()

    private val _msfConsoles = MutableStateFlow<List<MsfConsoleInstance>>(emptyList())
    val msfConsoles: StateFlow<List<MsfConsoleInstance>> = _msfConsoles.asStateFlow()

    private val _selectedConsoleId = MutableStateFlow("")
    val selectedConsoleId: StateFlow<String> = _selectedConsoleId.asStateFlow()

    private val _availablePayloads = MutableStateFlow<List<String>>(emptyList())
    val availablePayloads: StateFlow<List<String>> = _availablePayloads.asStateFlow()

    private val _availableEncoders = MutableStateFlow<List<String>>(emptyList())
    val availableEncoders: StateFlow<List<String>> = _availableEncoders.asStateFlow()

    private val _generatedPayloads = MutableStateFlow<List<GeneratedPayload>>(emptyList())
    val generatedPayloads: StateFlow<List<GeneratedPayload>> = _generatedPayloads.asStateFlow()

    private val _payloadGenInProgress = MutableStateFlow(false)
    val payloadGenInProgress: StateFlow<Boolean> = _payloadGenInProgress.asStateFlow()

    private val _payloadHost = MutableStateFlow(PayloadHostState())
    val payloadHost: StateFlow<PayloadHostState> = _payloadHost.asStateFlow()

    private val _scripts = MutableStateFlow<List<RcScript>>(emptyList())
    val scripts: StateFlow<List<RcScript>> = _scripts.asStateFlow()

    private val _workflows = MutableStateFlow<List<Workflow>>(emptyList())
    val workflows: StateFlow<List<Workflow>> = _workflows.asStateFlow()

    private val _workflowRun = MutableStateFlow<WorkflowRunState?>(null)
    val workflowRun: StateFlow<WorkflowRunState?> = _workflowRun.asStateFlow()

    // Separate (unencrypted) prefs for automation data: saved scripts + workflows.
    @Volatile
    private var autoPrefs: SharedPreferences? = null

    // ---- Local overlays (not represented in MSF RPC) --------------------------------------
    private val hostPositions = mutableMapOf<String, Pair<Float, Float>>()
    private val wsEvidence = mutableMapOf<String, MutableList<Evidence>>()
    private val wsCheckpoints = mutableMapOf<String, MutableList<LabCheckpoint>>()
    private val wsReports = mutableMapOf<String, MutableList<ReportSummary>>()
    private val wsDescriptions = mutableMapOf<String, String>()
    // Listener config overlay keyed by MSF job id (job.list doesn't return payload/port/lhost).
    private val listenerConfigs = mutableMapOf<String, Listener>()
    // Raw workspaces as last fetched from RPC, before overlays are applied.
    @Volatile
    private var baseWorkspaces: List<Workspace> = emptyList()

    private fun now(fmt: String) = SimpleDateFormat(fmt, Locale.getDefault()).format(java.util.Date())

    // ===== Connection ======================================================================

    /**
     * Load the last-used connection details from local storage so the RPC Tunnel fields
     * prefill on launch (call once from MainActivity.onCreate). Stored in private prefs;
     * the token holds `user:pass`, so treat it like any saved credential on the device.
     */
    fun initPersistence(context: Context) {
        appContext = context.applicationContext
        val p = buildPrefs(context.applicationContext)
        prefs = p
        autoPrefs = context.applicationContext.getSharedPreferences("msf_automation", Context.MODE_PRIVATE)
        loadAutomation()
        AppNotifications.ensureChannel(context.applicationContext)
        val savedHost = p.getString("host", null) ?: return
        _serverConfig.value = _serverConfig.value.copy(
            host = savedHost,
            port = p.getInt("port", _serverConfig.value.port),
            useSsl = p.getBoolean("ssl", _serverConfig.value.useSsl),
            token = p.getString("token", "") ?: ""
        )
    }

    /** Encrypted prefs for the token at rest; falls back to plain prefs if Keystore init fails. */
    private fun buildPrefs(ctx: Context): SharedPreferences = try {
        val masterKey = androidx.security.crypto.MasterKey.Builder(ctx)
            .setKeyScheme(androidx.security.crypto.MasterKey.KeyScheme.AES256_GCM)
            .build()
        androidx.security.crypto.EncryptedSharedPreferences.create(
            ctx,
            "msf_connection_secure",
            masterKey,
            androidx.security.crypto.EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            androidx.security.crypto.EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        ctx.getSharedPreferences("msf_connection", Context.MODE_PRIVATE)
    }

    private fun persistConfig(host: String, port: Int, useSsl: Boolean, token: String) {
        prefs?.edit()?.apply {
            putString("host", host)
            putInt("port", port)
            putBoolean("ssl", useSsl)
            putString("token", token)
            apply()
        }
    }

    fun updateServerConfig(host: String, port: Int, useSsl: Boolean, token: String) {
        persistConfig(host, port, useSsl, token)
        _serverConfig.value = ServerConfig(
            host = host,
            port = port,
            useSsl = useSsl,
            token = token,
            connectionStatus = ConnectionStatus.DISCONNECTED
        )
    }

    /**
     * Connect + authenticate to msfrpcd. Credentials come from the config's [ServerConfig.token]
     * field as `user:pass` (defaults the username to `msf` when no colon is present).
     */
    suspend fun connectToServer(): Boolean {
        val cfg = _serverConfig.value
        if (cfg.host.isBlank() || cfg.port <= 0) {
            _serverConfig.value = cfg.copy(connectionStatus = ConnectionStatus.ERROR, lastError = "Invalid host or port.")
            return false
        }
        _serverConfig.value = cfg.copy(connectionStatus = ConnectionStatus.CONNECTING, lastError = null)

        val (user, pass) = parseCreds(cfg.token)
        return withContext(Dispatchers.IO) {
            try {
                val client = MsfRpcClient(cfg.host, cfg.port, cfg.useSsl)
                if (!client.login(user, pass)) {
                    _serverConfig.value = _serverConfig.value.copy(
                        connectionStatus = ConnectionStatus.ERROR,
                        lastError = "Authentication failed (check user:pass)."
                    )
                    return@withContext false
                }
                rpc = client
                _serverConfig.value = _serverConfig.value.copy(connectionStatus = ConnectionStatus.CONNECTED, lastError = null)
                addTask("Initialize Connection", "CONNECTED", "Authenticated to msfrpcd at ${cfg.host}:${cfg.port}.")
                refreshAll()
                // Baseline current sessions so we only alert on genuinely new ones.
                knownSessionIds = _activeSessions.value.map { it.id }.toSet()
                sessionBaselineReady = true
                startPolling()
                publishStatus()
                true
            } catch (e: Exception) {
                _serverConfig.value = _serverConfig.value.copy(
                    connectionStatus = ConnectionStatus.ERROR,
                    lastError = e.message ?: "Connection error"
                )
                addTask("Connection Failed", "FAILED", e.message ?: "Unknown RPC error")
                false
            }
        }
    }

    fun disconnectServer() {
        pollJob?.cancel()
        pollJob = null
        scope.launch(Dispatchers.IO) { try { rpc?.logout() } catch (_: Exception) {} }
        rpc = null
        sessionBaselineReady = false
        knownSessionIds = emptySet()
        _serverConfig.value = _serverConfig.value.copy(connectionStatus = ConnectionStatus.DISCONNECTED)
        addTask("Terminal Disconnect", "COMPLETED", "Disconnected from Metasploit RPC server.")
        publishStatus()
    }

    /**
     * Poll msfrpcd while connected so sessions/jobs opened elsewhere (e.g. directly in
     * msfconsole or via another exploit) show up in the app without a manual reconnect.
     */
    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch(Dispatchers.IO) {
            while (isActive && client() != null) {
                delay(4000)
                if (client() == null) break
                refreshSessions()
                refreshListeners()
            }
        }
    }

    /** Manual one-shot refresh of all RPC-derived state (for a pull-to-refresh / button). */
    suspend fun refreshNow() {
        if (client() != null) refreshAll()
    }

    private fun parseCreds(raw: String): Pair<String, String> {
        val i = raw.indexOf(':')
        return if (i > 0) raw.substring(0, i) to raw.substring(i + 1) else "msf" to raw
    }

    // ===== Refresh from RPC ================================================================

    private suspend fun refreshAll() {
        refreshWorkspaces()
        refreshSessions()
        refreshConsoles()
        refreshListeners()
        refreshModules()
        refreshPayloads()
    }

    private fun client(): MsfRpcClient? = rpc?.takeIf { it.isAuthenticated }

    private suspend fun refreshWorkspaces() {
        val c = client() ?: return
        withContext(Dispatchers.IO) {
            try {
                val wsList = asList((c.call("db.workspaces") as? Map<*, *>)?.get("workspaces"))
                val built = wsList.mapNotNull { raw ->
                    val m = asMap(raw)
                    val name = stringOf(m["name"]) ?: return@mapNotNull null
                    val id = "ws_$name"
                    val hosts = fetchHosts(c, name)
                    Workspace(
                        id = id,
                        name = name,
                        description = wsDescriptions[id] ?: "",
                        createTime = stringOf(m["created_at"]) ?: "",
                        hosts = hosts,
                        credentials = fetchCreds(c, name),
                        evidenceList = emptyList(),
                        checkpoints = emptyList(),
                        reports = emptyList()
                    )
                }
                baseWorkspaces = built
                rebuildWorkspaces()
                if (_selectedWorkspaceId.value.isBlank()) {
                    _selectedWorkspaceId.value = built.firstOrNull()?.id ?: ""
                }
            } catch (e: Exception) {
                addTask("Workspace Sync", "FAILED", "db.workspaces failed: ${e.message} (is the MSF database connected?)")
            }
        }
    }

    private fun fetchHosts(c: MsfRpcClient, workspace: String): List<Host> {
        return try {
            val opts = mapOf("workspace" to workspace)
            val hostList = asList((c.call("db.hosts", opts) as? Map<*, *>)?.get("hosts"))
            val services = asList((c.call("db.services", opts) as? Map<*, *>)?.get("services"))
            val vulns = asList((c.call("db.vulns", opts) as? Map<*, *>)?.get("vulns"))
            hostList.mapNotNull { raw ->
                val m = asMap(raw)
                val ip = stringOf(m["address"]) ?: return@mapNotNull null
                val osName = listOfNotNull(stringOf(m["os_name"]), stringOf(m["os_flavor"])).joinToString(" ").trim()
                val hostId = "host_$ip"
                val svc = services.map { asMap(it) }.filter { stringOf(it["host"]) == ip }.mapIndexed { idx, s ->
                    Service(
                        id = "${hostId}_s$idx",
                        port = intOf(s["port"]) ?: 0,
                        protocol = stringOf(s["proto"]) ?: "tcp",
                        name = stringOf(s["name"]) ?: "unknown",
                        info = stringOf(s["info"]) ?: "",
                        state = stringOf(s["state"]) ?: "open"
                    )
                }
                val vul = vulns.map { asMap(it) }.filter { stringOf(it["host"]) == ip }.mapIndexed { idx, v ->
                    val refs = asList(v["refs"]).mapNotNull { stringOf(it) }
                    Vulnerability(
                        id = "${hostId}_v$idx",
                        cve = refs.firstOrNull { it.startsWith("CVE", true) } ?: refs.firstOrNull() ?: "",
                        title = stringOf(v["name"]) ?: "Vulnerability",
                        cvss = 0.0,
                        description = stringOf(v["info"]) ?: "",
                        exploitModule = null,
                        remediation = ""
                    )
                }
                val pos = hostPositions[hostId]
                Host(
                    id = hostId,
                    ip = ip,
                    mac = stringOf(m["mac"]) ?: "",
                    name = stringOf(m["name"])?.ifBlank { ip } ?: ip,
                    os = osName.ifBlank { "Unknown" },
                    osIcon = osIconFor(osName),
                    services = svc,
                    vulnerabilities = vul,
                    activeSessionId = null, // linked in refreshSessions()
                    xPos = pos?.first ?: ((100..600).random()).toFloat(),
                    yPos = pos?.second ?: ((150..400).random()).toFloat(),
                    threatLevel = if (vul.isNotEmpty()) ThreatLevel.HIGH else ThreatLevel.LOW
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun fetchCreds(c: MsfRpcClient, workspace: String): List<Credential> {
        return try {
            val raw = c.call("db.creds", mapOf("workspace" to workspace))
            val credList = asList((raw as? Map<*, *>)?.get("creds"))
            credList.mapIndexedNotNull { idx, item ->
                val m = asMap(item)
                Credential(
                    id = "cred_$idx",
                    username = stringOf(m["username"]) ?: stringOf(m["public"]) ?: "(unknown)",
                    value = stringOf(m["private"]) ?: stringOf(m["pass"]) ?: "",
                    sourceHostIp = stringOf(m["host"]) ?: "",
                    captureTime = stringOf(m["created_at"]) ?: ""
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun osIconFor(os: String): String = when {
        os.contains("windows", true) -> "windows"
        os.contains("linux", true) || os.contains("unix", true) -> "linux"
        os.contains("apple", true) || os.contains("mac", true) || os.contains("ios", true) -> "apple"
        os.contains("cisco", true) || os.contains("router", true) || os.contains("embedded", true) -> "router"
        else -> "linux"
    }

    private suspend fun refreshSessions() {
        val c = client() ?: return
        withContext(Dispatchers.IO) {
            try {
                val map = asMap(c.call("session.list"))
                val sessions = map.entries.map { (id, raw) ->
                    val s = asMap(raw)
                    val peer = stringOf(s["tunnel_peer"]) ?: ""
                    val local = stringOf(s["tunnel_local"]) ?: ""
                    val targetIp = stringOf(s["session_host"]) ?: stringOf(s["target_host"]) ?: peer.substringBefore(":")
                    val existing = _activeSessions.value.find { it.id == id }
                    ActiveSession(
                        id = id,
                        type = stringOf(s["type"]) ?: "shell",
                        targetHostIp = targetIp,
                        localHostInfo = local,
                        tunnelString = "$local <-> $peer",
                        logs = existing?.logs ?: listOf(
                            ConsoleLine("[*] Session $id (${stringOf(s["type"])}) on $targetIp â€” ${stringOf(s["info"]) ?: ""}", ConsoleLineType.SUCCESS),
                            promptFor(stringOf(s["type"]))
                        )
                    )
                }
                _activeSessions.value = sessions
                // Link active session ids onto hosts and re-emit
                rebuildWorkspaces(sessions)
                if (_selectedSessionId.value.isBlank()) _selectedSessionId.value = sessions.firstOrNull()?.id ?: ""

                // Notify on genuinely-new sessions (after the connect baseline is set).
                val ids = sessions.map { it.id }.toSet()
                if (sessionBaselineReady) {
                    val ctx = appContext
                    if (ctx != null) {
                        (ids - knownSessionIds).forEach { newId ->
                            val s = sessions.find { it.id == newId }
                            AppNotifications.showNewSession(ctx, newId, s?.type ?: "shell", s?.targetHostIp ?: "")
                        }
                    }
                }
                knownSessionIds = ids
                publishStatus()
            } catch (e: Exception) {
                addTask("Session Sync", "FAILED", "session.list failed: ${e.message}")
            }
        }
    }

    /** Update the home-screen widget + foreground status notification from current state. */
    private fun publishStatus() {
        val ctx = appContext ?: return
        val cfg = _serverConfig.value
        val connected = cfg.connectionStatus == ConnectionStatus.CONNECTED
        val sessions = _activeSessions.value.size
        val listeners = _listeners.value.size
        me.riasaat.msfcat.widget.MsfWidgetProvider.pushUpdate(ctx, connected, cfg.host, cfg.port, sessions, listeners)
        // The foreground service owns the ongoing status notification; start to refresh, stop to clear.
        if (connected) me.riasaat.msfcat.service.ConnectionService.start(ctx)
        else me.riasaat.msfcat.service.ConnectionService.stop(ctx)
    }

    private fun promptFor(type: String?): ConsoleLine =
        if (type?.contains("meterpreter") == true) ConsoleLine("meterpreter > ", ConsoleLineType.INPUT)
        else ConsoleLine("$ ", ConsoleLineType.INPUT)

    private suspend fun refreshConsoles() {
        val c = client() ?: return
        withContext(Dispatchers.IO) {
            try {
                val list = asList((c.call("console.list") as? Map<*, *>)?.get("consoles"))
                val consoles = list.map { raw ->
                    val m = asMap(raw)
                    val id = stringOf(m["id"]) ?: "0"
                    val existing = _msfConsoles.value.find { it.id == id }
                    MsfConsoleInstance(
                        id = id,
                        name = existing?.name ?: "msfconsole #$id",
                        logs = existing?.logs ?: listOf(ConsoleLine(stringOf(m["prompt"]) ?: "msf6 > ", ConsoleLineType.INPUT)),
                        currentPrompt = stringOf(m["prompt"]) ?: "msf6 > "
                    )
                }
                _msfConsoles.value = consoles
                if (_selectedConsoleId.value.isBlank()) _selectedConsoleId.value = consoles.firstOrNull()?.id ?: ""
            } catch (e: Exception) {
                addTask("Console Sync", "FAILED", "console.list failed: ${e.message}")
            }
        }
    }

    private suspend fun refreshListeners() {
        val c = client() ?: return
        withContext(Dispatchers.IO) {
            try {
                val jobs = asMap(c.call("job.list"))
                val listeners = jobs.entries.map { (id, name) ->
                    val cfg = listenerConfigs[id]
                    Listener(
                        id = id,
                        name = cfg?.name ?: stringOf(name) ?: "job $id",
                        payload = cfg?.payload ?: "",
                        port = cfg?.port ?: 0,
                        protocol = cfg?.protocol ?: "tcp",
                        lhost = cfg?.lhost ?: "",
                        activePayloadsCount = cfg?.activePayloadsCount ?: 0,
                        associatedSessionIds = emptyList(),
                        isRunning = true,
                        autoCommands = cfg?.autoCommands ?: emptyList()
                    )
                }
                // Drop stale overlay entries for jobs that no longer exist.
                listenerConfigs.keys.retainAll(jobs.keys)
                _listeners.value = listeners
                publishStatus()
            } catch (e: Exception) {
                addTask("Listener Sync", "FAILED", "job.list failed: ${e.message}")
            }
        }
    }

    private suspend fun refreshModules() {
        val c = client() ?: return
        withContext(Dispatchers.IO) {
            // Fetch exploit / auxiliary / post catalogues; tag each with its type + path prefix.
            val sources = listOf(
                "module.exploits" to ModuleType.EXPLOIT,
                "module.auxiliary" to ModuleType.AUXILIARY,
                "module.post" to ModuleType.POST
            )
            val all = mutableListOf<MetasploitModule>()
            for ((method, type) in sources) {
                try {
                    val prefix = type.name.lowercase()
                    val names = asList((c.call(method) as? Map<*, *>)?.get("modules")).mapNotNull { stringOf(it) }
                    names.forEach { name ->
                        all += MetasploitModule(
                            path = "$prefix/$name",
                            name = name,
                            type = type,
                            description = "",
                            options = emptyMap()
                        )
                    }
                } catch (e: Exception) {
                    addTask("Module Sync", "FAILED", "$method failed: ${e.message}")
                }
            }
            if (all.isNotEmpty()) _modules.value = all
        }
    }

    private suspend fun refreshPayloads() {
        val c = client() ?: return
        withContext(Dispatchers.IO) {
            try {
                val payloads = asList((c.call("module.payloads") as? Map<*, *>)?.get("modules")).mapNotNull { stringOf(it) }
                _availablePayloads.value = payloads.sorted()
            } catch (e: Exception) {
                addTask("Payload Sync", "FAILED", "module.payloads failed: ${e.message}")
            }
            try {
                val encoders = asList((c.call("module.encoders") as? Map<*, *>)?.get("modules")).mapNotNull { stringOf(it) }
                _availableEncoders.value = encoders.sorted()
            } catch (_: Exception) { /* encoders are optional */ }
        }
    }

    // ===== Payload generation (msfvenom-style, via module.execute) =========================

    /**
     * Generate a payload with advanced options through the real MSF RPC, equivalent to
     * `msfvenom -p <payload> LHOST=.. LPORT=.. -f <format> -e <encoder> -i <n> -b <badchars>`.
     * Calls `module.execute("payload", <name>, datastore)`; the response carries the raw
     * generated bytes under the `payload` key.
     */
    suspend fun generatePayload(opts: PayloadGenOptions): GeneratedPayload? {
        val c = client() ?: run {
            addTask("Generate Payload", "FAILED", "Not connected to msfrpcd.")
            return null
        }
        _payloadGenInProgress.value = true
        addTask("Generate Payload", "RUNNING", "msfvenom ${opts.payload} -f ${opts.format}...")
        return withContext(Dispatchers.IO) {
            try {
                val datastore = HashMap<String, String>()
                if (opts.lhost.isNotBlank()) datastore["LHOST"] = opts.lhost.trim()
                if (opts.lport.isNotBlank()) datastore["LPORT"] = opts.lport.trim()
                if (opts.format.isNotBlank()) datastore["Format"] = opts.format.trim()
                if (opts.encoder.isNotBlank()) datastore["Encoder"] = opts.encoder.trim()
                if (opts.iterations.isNotBlank()) datastore["Iterations"] = opts.iterations.trim()
                if (opts.badChars.isNotBlank()) datastore["BadChars"] = opts.badChars.trim()
                if (opts.nopSledSize.isNotBlank()) datastore["NopSledSize"] = opts.nopSledSize.trim()
                if (opts.template.isNotBlank()) datastore["Template"] = opts.template.trim()
                if (opts.keepTemplate) datastore["KeepTemplateWorking"] = "true"
                // Free-form KEY=VALUE extras (space or newline separated).
                opts.extraOptions.split(Regex("[\\s,]+")).forEach { kv ->
                    val i = kv.indexOf('=')
                    if (i > 0) datastore[kv.substring(0, i).trim()] = kv.substring(i + 1).trim()
                }

                val short = opts.payload.removePrefix("payload/")
                val res = asMap(c.call("module.execute", "payload", short, datastore))
                // The generated bytes come back as a byte[] (msgpack bin) under "payload".
                val raw: ByteArray = when (val p = res["payload"]) {
                    is ByteArray -> p
                    is String -> p.toByteArray(Charsets.ISO_8859_1)
                    else -> {
                        val err = stringOf(res["error_message"]) ?: stringOf(res["error_string"])
                        addTask("Generate Payload", "FAILED", err ?: "RPC returned no payload bytes.")
                        _payloadGenInProgress.value = false
                        return@withContext null
                    }
                }
                val isText = opts.format.lowercase() in setOf(
                    "c", "csharp", "ruby", "rb", "python", "py", "perl", "pl", "bash", "sh",
                    "powershell", "psh", "psh-cmd", "psh-net", "psh-reflection", "java", "js_be",
                    "js_le", "hex", "vbscript", "vbapplication", "num", "dword"
                )
                val preview = if (isText) String(raw, Charsets.UTF_8)
                    else raw.take(256).joinToString(" ") { String.format("%02x", it) }
                val b64 = android.util.Base64.encodeToString(raw, android.util.Base64.NO_WRAP)
                val gp = GeneratedPayload(
                    id = UUID.randomUUID().toString(),
                    payload = opts.payload,
                    format = opts.format,
                    encoder = opts.encoder.ifBlank { "none" },
                    sizeBytes = raw.size,
                    timestamp = now("yyyy-MM-dd HH:mm:ss"),
                    base64 = b64,
                    preview = preview
                )
                _generatedPayloads.value = listOf(gp) + _generatedPayloads.value
                addTask("Generate Payload", "COMPLETED", "Generated ${raw.size} bytes (${opts.format}).")
                gp
            } catch (e: Exception) {
                addTask("Generate Payload", "FAILED", e.message ?: "module.execute error")
                null
            } finally {
                _payloadGenInProgress.value = false
            }
        }
    }

    /** Suggested filename (with extension) for a generated payload, based on its format. */
    fun payloadFileName(gp: GeneratedPayload): String {
        val ext = when (gp.format.lowercase()) {
            "exe", "exe-only", "exe-service" -> "exe"
            "elf", "elf-so" -> "elf"
            "dll" -> "dll"
            "macho" -> "macho"
            "apk" -> "apk"
            "jar" -> "jar"
            "war" -> "war"
            "psh", "psh-cmd", "psh-net", "psh-reflection" -> "ps1"
            "python", "py" -> "py"
            "c" -> "c"
            "csharp" -> "cs"
            "ruby", "rb" -> "rb"
            "perl", "pl" -> "pl"
            "bash", "sh" -> "sh"
            "vbscript", "vbapplication" -> "vbs"
            "hex" -> "hex"
            "raw" -> "bin"
            else -> "bin"
        }
        val base = gp.payload.substringAfterLast('/').ifBlank { "payload" }
        return "${base}_${gp.id.take(6)}.$ext"
    }

    /** Decode the stored Base64 back to the raw payload bytes (for saving/hosting). */
    fun payloadBytes(gp: GeneratedPayload): ByteArray =
        try { android.util.Base64.decode(gp.base64, android.util.Base64.NO_WRAP) } catch (e: Exception) { ByteArray(0) }

    /** Start the embedded HTTP server to host [gp] for target download. */
    fun hostPayload(gp: GeneratedPayload, port: Int = 8080) {
        scope.launch(Dispatchers.IO) {
            val data = payloadBytes(gp)
            val fname = payloadFileName(gp)
            val ok = PayloadHostServer.start(data, fname, port)
            if (ok) {
                val ip = PayloadHostServer.localIpAddress() ?: "0.0.0.0"
                val url = "http://$ip:$port/$fname"
                _payloadHost.value = PayloadHostState(
                    active = true, url = url, filename = fname, port = port, payloadId = gp.id
                )
                addTask("Host Payload", "RUNNING", "Serving $fname (${data.size} bytes) at $url")
            } else {
                _payloadHost.value = PayloadHostState(active = false, error = "Could not bind port $port")
                addTask("Host Payload", "FAILED", "Could not start HTTP server on port $port (already in use?).")
            }
        }
    }

    fun stopHostingPayload() {
        PayloadHostServer.stop()
        val prev = _payloadHost.value
        _payloadHost.value = PayloadHostState(active = false)
        if (prev.active) addTask("Host Payload", "COMPLETED", "Stopped hosting ${prev.filename}.")
    }

    // ===== Workspace overlay merge =========================================================

    private fun rebuildWorkspaces(sessions: List<ActiveSession> = _activeSessions.value) {
        val merged = baseWorkspaces.map { ws ->
            val hosts = ws.hosts.map { h ->
                val pos = hostPositions[h.id]
                val sess = sessions.find { it.targetHostIp == h.ip }
                h.copy(
                    activeSessionId = sess?.id,
                    threatLevel = if (sess != null) ThreatLevel.CRITICAL else h.threatLevel,
                    xPos = pos?.first ?: h.xPos,
                    yPos = pos?.second ?: h.yPos
                )
            }
            ws.copy(
                hosts = hosts,
                evidenceList = wsEvidence[ws.id]?.toList() ?: emptyList(),
                checkpoints = wsCheckpoints[ws.id]?.toList() ?: emptyList(),
                reports = wsReports[ws.id]?.toList() ?: emptyList()
            )
        }
        _workspaces.value = merged
    }

    // ===== Workspace ops ===================================================================

    fun selectWorkspace(workspaceId: String) {
        _selectedWorkspaceId.value = workspaceId
        val name = workspaceId.removePrefix("ws_")
        scope.launch(Dispatchers.IO) {
            try { client()?.call("db.set_workspace", name) } catch (_: Exception) {}
            refreshWorkspaces()
        }
    }

    fun createWorkspace(name: String, description: String) {
        val id = "ws_$name"
        wsDescriptions[id] = description
        scope.launch(Dispatchers.IO) {
            try {
                client()?.call("db.add_workspace", name)
                addTask("Workspace Created", "COMPLETED", "Created workspace '$name'.")
                refreshWorkspaces()
                _selectedWorkspaceId.value = id
            } catch (e: Exception) {
                addTask("Workspace Create", "FAILED", e.message ?: "db.add_workspace failed")
            }
        }
    }

    fun importNmapScan(xmlContent: String) {
        scope.launch(Dispatchers.IO) {
            try {
                client()?.call("db.import_data", mapOf("data" to xmlContent))
                addTask("Nmap Import", "COMPLETED", "Imported scan data into the current workspace.")
                refreshWorkspaces()
            } catch (e: Exception) {
                addTask("Nmap Import", "FAILED", "db.import_data failed: ${e.message}")
            }
        }
    }

    fun updateHostPosition(hostId: String, newX: Float, newY: Float) {
        hostPositions[hostId] = newX to newY
        rebuildWorkspaces()
    }

    // ===== Modules =========================================================================

    fun selectModule(modulePath: String, presetRhosts: String? = null) {
        _selectedModule.value = _modules.value.find { it.path == modulePath }
            ?: MetasploitModule(path = modulePath, name = modulePath, type = moduleTypeOf(modulePath), description = "")
        scope.launch(Dispatchers.IO) {
            val c = client() ?: return@launch
            try {
                val type = moduleTypeOf(modulePath).name.lowercase()
                val short = shortName(modulePath)
                val info = asMap(c.call("module.info", type, short))
                val opts = asMap(c.call("module.options", type, short))
                val options = opts.entries.associate { (k, v) ->
                    val o = asMap(v)
                    val def = stringOf(o["default"]) ?: ""
                    // Pre-fill RHOSTS/RHOST when launched from Find Attacks against a known host.
                    val cur = if (!presetRhosts.isNullOrBlank() && (k == "RHOSTS" || k == "RHOST")) presetRhosts else def
                    k to ModuleOption(
                        type = stringOf(o["type"]) ?: "string",
                        isRequired = (o["required"] as? Boolean) ?: false,
                        defaultValue = def,
                        currentValue = cur,
                        description = stringOf(o["desc"]) ?: ""
                    )
                }
                _selectedModule.value = MetasploitModule(
                    path = modulePath,
                    name = stringOf(info["name"]) ?: short,
                    type = moduleTypeOf(modulePath),
                    description = stringOf(info["description"]) ?: "",
                    author = asList(info["authors"]).mapNotNull { stringOf(it) }.joinToString(", "),
                    rank = stringOf(info["rank"]) ?: "Normal",
                    references = asList(info["references"]).map { asList(it).mapNotNull { r -> stringOf(r) }.joinToString("-") },
                    options = options
                )
            } catch (e: Exception) {
                addTask("Module Info", "FAILED", "module.info failed: ${e.message}")
            }
        }
    }

    fun updateSelectedModuleOption(optionKey: String, newValue: String) {
        val cur = _selectedModule.value ?: return
        val opts = cur.options.toMutableMap()
        val opt = opts[optionKey] ?: return
        opts[optionKey] = opt.copy(currentValue = newValue)
        _selectedModule.value = cur.copy(options = opts)
    }

    /** Run an exploit module against [targetIp] via the real RPC, then wait for a session. */
    suspend fun executeExploit(module: MetasploitModule, targetIp: String): ActiveSession? {
        val c = client() ?: run {
            addTask("Deploying Exploit", "FAILED", "Not connected to msfrpcd.")
            return null
        }
        addTask("Deploying Exploit", "RUNNING", "Executing ${module.path} against $targetIp...")
        return withContext(Dispatchers.IO) {
            try {
                val opts = HashMap<String, String>()
                module.options.forEach { (k, v) -> if (v.currentValue.isNotBlank()) opts[k] = v.currentValue }
                opts["RHOSTS"] = targetIp
                val before = asMap(c.call("session.list")).keys.mapNotNull { stringOf(it) }.toSet()
                val res = asMap(c.call("module.execute", moduleTypeOf(module.path).name.lowercase(), shortName(module.path), opts))
                val jobId = intOf(res["job_id"])
                addTask("Exploit Launched", "RUNNING", "module.execute job_id=$jobId; awaiting session...")

                // Poll for a newly-opened session (handler/stager may take a few seconds).
                repeat(10) {
                    delay(1500)
                    refreshSessions()
                    val newId = asMap(c.call("session.list")).keys.mapNotNull { stringOf(it) }.firstOrNull { it !in before }
                    if (newId != null) {
                        addTask("Session Created", "COMPLETED", "Session $newId opened on $targetIp.")
                        return@withContext _activeSessions.value.find { it.id == newId }
                    }
                }
                addTask("Exploit Finished", "COMPLETED", "module.execute completed; no new session observed.")
                null
            } catch (e: Exception) {
                addTask("Exploit Failed", "FAILED", e.message ?: "module.execute error")
                null
            }
        }
    }

    private fun moduleTypeOf(path: String): ModuleType = when {
        path.startsWith("exploit/") -> ModuleType.EXPLOIT
        path.startsWith("auxiliary/") -> ModuleType.AUXILIARY
        path.startsWith("post/") -> ModuleType.POST
        path.startsWith("payload/") -> ModuleType.PAYLOAD
        else -> ModuleType.EXPLOIT
    }

    private fun shortName(path: String): String =
        path.substringAfter("exploit/").substringAfter("auxiliary/").substringAfter("post/").substringAfter("payload/")

    // ===== Scanning (db_nmap via console) ==================================================

    /**
     * Run a real `db_nmap` scan against [target] through a transient msfconsole; discovered
     * hosts/services land in the connected MSF database. [profile] picks the nmap flags.
     */
    suspend fun scanTarget(target: String, profile: String): Boolean {
        val c = client() ?: run { addTask("Nmap Scan", "FAILED", "Not connected to msfrpcd."); return false }
        if (target.isBlank()) { addTask("Nmap Scan", "FAILED", "No target specified."); return false }
        val args = when (profile) {
            "Quick (top ports)" -> "-T4 -F"
            "Ping sweep" -> "-sn"
            "Full TCP" -> "-p- -T4"
            "Intense" -> "-T4 -A -v"
            else -> "-sV"   // Service / Version detection (default)
        }
        addTask("Nmap Scan", "RUNNING", "db_nmap $args $target â€¦")
        return withContext(Dispatchers.IO) {
            var consoleId: String? = null
            try {
                consoleId = stringOf(asMap(c.call("console.create"))["id"])
                    ?: throw IllegalStateException("could not open console")
                c.call("console.write", consoleId, "db_nmap $args $target\n")
                val out = StringBuilder()
                var elapsed = 0
                while (elapsed < 300) {           // allow up to ~5 min for the scan
                    delay(1000); elapsed++
                    val r = asMap(c.call("console.read", consoleId))
                    val data = stringOf(r["data"]) ?: ""
                    if (data.isNotEmpty()) out.append(data)
                    if (r["busy"] == false && out.isNotEmpty()) break
                }
                refreshWorkspaces()
                val summary = out.lines().lastOrNull { it.contains("Nmap done", true) }
                    ?: "Scan complete."
                addTask("Nmap Scan", "COMPLETED", summary.trim())
                true
            } catch (e: Exception) {
                addTask("Nmap Scan", "FAILED", e.message ?: "db_nmap error")
                false
            } finally {
                consoleId?.let { id -> try { c.call("console.destroy", id) } catch (_: Exception) {} }
            }
        }
    }

    // ===== Find Attacks / exploit check ====================================================

    /**
     * Suggest exploit modules for [host] by searching MSF for each open service name / port
     * (the core Armitage "Find Attacks" workflow). Returns de-duplicated exploit modules.
     */
    suspend fun findAttacks(host: Host): List<MetasploitModule> {
        val c = client() ?: return emptyList()
        return withContext(Dispatchers.IO) {
            val queries = LinkedHashSet<String>()
            host.services.forEach { s ->
                s.name.takeIf { it.isNotBlank() && !it.equals("unknown", true) }?.let { queries.add(it) }
                if (s.port > 0) queries.add("port:${s.port}")
            }
            if (queries.isEmpty()) host.os.takeIf { it.isNotBlank() && it != "Unknown" }?.let { queries.add(it.substringBefore(" ")) }

            val found = LinkedHashMap<String, MetasploitModule>()
            for (q in queries.take(10)) {
                try {
                    val raw = c.call("module.search", q)
                    val list = if (raw is Map<*, *>) asList(asMap(raw)["modules"]) else asList(raw)
                    list.forEach { item ->
                        val m = asMap(item)
                        val type = stringOf(m["type"]) ?: return@forEach
                        if (!type.equals("exploit", true)) return@forEach
                        val full = stringOf(m["fullname"])
                            ?: ("exploit/" + (stringOf(m["ref_name"]) ?: stringOf(m["refname"]) ?: return@forEach))
                        if (!found.containsKey(full)) {
                            found[full] = MetasploitModule(
                                path = full,
                                name = stringOf(m["name"]) ?: full.substringAfterLast('/'),
                                type = ModuleType.EXPLOIT,
                                description = stringOf(m["description"]) ?: "",
                                rank = stringOf(m["rank"]) ?: "normal"
                            )
                        }
                    }
                } catch (_: Exception) { /* skip a failing query */ }
            }
            addTask("Find Attacks", "COMPLETED", "Found ${found.size} candidate exploit(s) for ${host.ip}.")
            found.values.toList()
        }
    }

    /**
     * Run a module's `check` against [targetIp] in a transient console and return the output
     * (whether the target appears vulnerable without firing the exploit).
     */
    suspend fun checkExploit(modulePath: String, targetIp: String): String {
        val c = client() ?: return "Not connected to msfrpcd."
        return withContext(Dispatchers.IO) {
            var consoleId: String? = null
            try {
                consoleId = stringOf(asMap(c.call("console.create"))["id"])
                    ?: return@withContext "Could not open console."
                c.call("console.write", consoleId, "use $modulePath\n")
                delay(400); c.call("console.read", consoleId)
                if (targetIp.isNotBlank()) {
                    c.call("console.write", consoleId, "set RHOSTS $targetIp\n")
                    delay(300); c.call("console.read", consoleId)
                }
                c.call("console.write", consoleId, "check\n")
                val out = StringBuilder()
                var elapsed = 0
                while (elapsed < 90) {
                    delay(1000); elapsed++
                    val r = asMap(c.call("console.read", consoleId))
                    val data = stringOf(r["data"]) ?: ""
                    if (data.isNotEmpty()) out.append(data)
                    if (r["busy"] == false && out.isNotEmpty()) break
                }
                out.toString().lines().filter { it.isNotBlank() && !it.trim().startsWith("[*] Using") }
                    .joinToString("\n").ifBlank { "No output â€” this module may not support 'check'." }
            } catch (e: Exception) {
                "[-] ${e.message}"
            } finally {
                consoleId?.let { id -> try { c.call("console.destroy", id) } catch (_: Exception) {} }
            }
        }
    }

    /**
     * Run an auxiliary or post module through a transient console (`use â€¦ / set â€¦ / run`) and
     * return its console output. Post modules run against an existing `SESSION` and gather data
     * (creds/loot saved to the DB) rather than opening a new session, so we surface the output
     * directly. Refreshes workspaces/sessions afterwards so any new loot/creds appear.
     */
    suspend fun runModule(module: MetasploitModule): String {
        val c = client() ?: return "Not connected to msfrpcd."
        return withContext(Dispatchers.IO) {
            var consoleId: String? = null
            try {
                consoleId = stringOf(asMap(c.call("console.create"))["id"])
                    ?: return@withContext "Could not open console."
                addTask("Run Module", "RUNNING", "Running ${module.path} â€¦")
                c.call("console.write", consoleId, "use ${module.path}\n")
                delay(400); c.call("console.read", consoleId)
                module.options.forEach { (k, v) ->
                    if (v.currentValue.isNotBlank()) {
                        c.call("console.write", consoleId, "set $k ${v.currentValue}\n")
                        delay(120); c.call("console.read", consoleId)
                    }
                }
                c.call("console.write", consoleId, "run\n")
                val out = StringBuilder()
                var elapsed = 0
                while (elapsed < 180) {
                    delay(1000); elapsed++
                    val r = asMap(c.call("console.read", consoleId))
                    val data = stringOf(r["data"]) ?: ""
                    if (data.isNotEmpty()) out.append(data)
                    if (r["busy"] == false && out.isNotEmpty()) break
                }
                addTask("Run Module", "COMPLETED", "Finished ${module.path}.")
                refreshSessions(); refreshWorkspaces()
                out.toString().lines().filter { it.isNotBlank() && !it.trim().startsWith("[*] Using ") }
                    .joinToString("\n").ifBlank { "Module finished with no console output." }
            } catch (e: Exception) {
                addTask("Run Module", "FAILED", e.message ?: "console run error")
                "[-] ${e.message}"
            } finally {
                consoleId?.let { id -> try { c.call("console.destroy", id) } catch (_: Exception) {} }
            }
        }
    }

    // ===== Automation: resource (rc) scripts ===============================================

    private fun loadAutomation() {
        val ap = autoPrefs ?: return
        try {
            val arr = JSONArray(ap.getString("scripts", "[]"))
            _scripts.value = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                RcScript(o.getString("id"), o.getString("name"), o.getString("body"))
            }
        } catch (_: Exception) { _scripts.value = emptyList() }
        try {
            val arr = JSONArray(ap.getString("workflows", "[]"))
            _workflows.value = (0 until arr.length()).map { i -> workflowFromJson(arr.getJSONObject(i)) }
        } catch (_: Exception) { _workflows.value = emptyList() }
    }

    private fun workflowFromJson(o: JSONObject): Workflow {
        val stepsArr = o.optJSONArray("steps") ?: JSONArray()
        val steps = (0 until stepsArr.length()).map { j ->
            val s = stepsArr.getJSONObject(j)
            val optObj = s.optJSONObject("options") ?: JSONObject()
            val opts = optObj.keys().asSequence().associateWith { k -> optObj.getString(k) }
            val cmdsArr = s.optJSONArray("commands") ?: JSONArray()
            WorkflowStep(
                type = runCatching { WorkflowStepType.valueOf(s.getString("type")) }.getOrDefault(WorkflowStepType.COMMANDS),
                modulePath = s.optString("modulePath"),
                options = opts,
                targetIp = s.optString("targetIp"),
                commands = (0 until cmdsArr.length()).map { cmdsArr.getString(it) },
                scriptId = s.optString("scriptId")
            )
        }
        return Workflow(o.getString("id"), o.getString("name"), steps)
    }

    private fun saveWorkflows() {
        val ap = autoPrefs ?: return
        val arr = JSONArray()
        _workflows.value.forEach { w ->
            val steps = JSONArray()
            w.steps.forEach { st ->
                val optObj = JSONObject(); st.options.forEach { (k, v) -> optObj.put(k, v) }
                val cmds = JSONArray(); st.commands.forEach { cmds.put(it) }
                steps.put(
                    JSONObject().put("type", st.type.name).put("modulePath", st.modulePath)
                        .put("options", optObj).put("targetIp", st.targetIp)
                        .put("commands", cmds).put("scriptId", st.scriptId)
                )
            }
            arr.put(JSONObject().put("id", w.id).put("name", w.name).put("steps", steps))
        }
        ap.edit().putString("workflows", arr.toString()).apply()
    }

    fun saveWorkflow(workflow: Workflow) {
        val existing = _workflows.value.any { it.id == workflow.id }
        _workflows.value = if (existing) _workflows.value.map { if (it.id == workflow.id) workflow else it }
        else _workflows.value + workflow
        saveWorkflows()
    }

    fun deleteWorkflow(id: String) {
        _workflows.value = _workflows.value.filterNot { it.id == id }
        saveWorkflows()
    }

    /** Run a workflow's steps in order, surfacing live progress via [workflowRun]. */
    suspend fun runWorkflow(workflow: Workflow) {
        val total = workflow.steps.size
        val log = mutableListOf("Starting '${workflow.name}' â€” $total step(s)")
        var lastSession: String? = _selectedSessionId.value.ifBlank { _activeSessions.value.firstOrNull()?.id }
        _workflowRun.value = WorkflowRunState(workflow.id, workflow.name, 0, total, "RUNNING", log.toList())

        workflow.steps.forEachIndexed { i, step ->
            log.add("[${i + 1}/$total] ${step.type}: ${step.modulePath.ifBlank { step.scriptId.ifBlank { "commands" } }}")
            _workflowRun.value = WorkflowRunState(workflow.id, workflow.name, i + 1, total, "RUNNING", log.toList())
            try {
                when (step.type) {
                    WorkflowStepType.EXPLOIT -> {
                        val session = executeExploit(buildStepModule(step, lastSession), step.targetIp)
                        if (session != null) { lastSession = session.id; log.add("   â†’ session ${session.id} opened") }
                        else log.add("   â†’ no session opened")
                    }
                    WorkflowStepType.AUXILIARY, WorkflowStepType.POST -> {
                        val out = runModule(buildStepModule(step, lastSession))
                        log.add("   â†’ " + out.lines().lastOrNull { it.isNotBlank() }.orEmpty())
                    }
                    WorkflowStepType.COMMANDS -> {
                        val sid = lastSession
                        if (sid == null) log.add("   â†’ skipped (no session)")
                        else { runResourceOnSession(sid, step.commands.joinToString("\n")); log.add("   â†’ ran ${step.commands.size} command(s) on $sid") }
                    }
                    WorkflowStepType.SCRIPT -> {
                        val sid = lastSession
                        val body = _scripts.value.find { it.id == step.scriptId }?.body
                        if (sid == null || body == null) log.add("   â†’ skipped (need session + script)")
                        else { runResourceOnSession(sid, body); log.add("   â†’ ran script on $sid") }
                    }
                }
            } catch (e: Exception) {
                log.add("   âœ— ${e.message}")
            }
            _workflowRun.value = WorkflowRunState(workflow.id, workflow.name, i + 1, total, "RUNNING", log.toList())
        }
        log.add("Workflow complete.")
        _workflowRun.value = WorkflowRunState(workflow.id, workflow.name, total, total, "COMPLETED", log.toList())
    }

    fun clearWorkflowRun() { _workflowRun.value = null }

    /** Build a MetasploitModule from a workflow step's path + options (+ SESSION for post steps). */
    private fun buildStepModule(step: WorkflowStep, lastSession: String?): MetasploitModule {
        val opts = step.options.toMutableMap()
        if (step.type == WorkflowStepType.POST && lastSession != null && !opts.containsKey("SESSION")) {
            opts["SESSION"] = lastSession
        }
        return MetasploitModule(
            path = step.modulePath,
            name = step.modulePath.substringAfterLast('/'),
            type = moduleTypeOf(step.modulePath),
            description = "",
            options = opts.mapValues { ModuleOption(type = "string", currentValue = it.value, defaultValue = it.value) }
        )
    }

    private fun saveScripts() {
        val ap = autoPrefs ?: return
        val arr = JSONArray()
        _scripts.value.forEach { s ->
            arr.put(JSONObject().put("id", s.id).put("name", s.name).put("body", s.body))
        }
        ap.edit().putString("scripts", arr.toString()).apply()
    }

    fun addScript(name: String, body: String) {
        _scripts.value = _scripts.value + RcScript(UUID.randomUUID().toString(), name.ifBlank { "script" }, body)
        saveScripts()
    }

    fun updateScript(id: String, name: String, body: String) {
        _scripts.value = _scripts.value.map { if (it.id == id) it.copy(name = name, body = body) else it }
        saveScripts()
    }

    fun deleteScript(id: String) {
        _scripts.value = _scripts.value.filterNot { it.id == id }
        saveScripts()
    }

    /** Split rc text into non-empty, non-comment command lines. */
    private fun rcLines(body: String): List<String> =
        body.split("\n").map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

    /** Run each line of an rc script on a session (meterpreter/shell) and return combined output. */
    suspend fun runResourceOnSession(sessionId: String, body: String): String {
        val c = client() ?: return "Not connected to msfrpcd."
        val session = _activeSessions.value.find { it.id == sessionId }
        val meterpreter = session?.type?.contains("meterpreter") == true
        return withContext(Dispatchers.IO) {
            val out = StringBuilder()
            for (line in rcLines(body)) {
                out.append("> $line\n")
                try { out.append(sessionWriteRead(c, sessionId, line, meterpreter)) }
                catch (e: Exception) { out.append("[-] ${e.message}") }
                if (!out.endsWith("\n")) out.append("\n")
            }
            addTask("Run RC (session)", "COMPLETED", "Ran ${rcLines(body).size} command(s) on session $sessionId.")
            out.toString().ifBlank { "No output." }
        }
    }

    /** Feed each line of an rc script into a transient console (full msfconsole rc) and return output. */
    suspend fun runResourceInConsole(body: String): String {
        val c = client() ?: return "Not connected to msfrpcd."
        return withContext(Dispatchers.IO) {
            var consoleId: String? = null
            try {
                consoleId = stringOf(asMap(c.call("console.create"))["id"])
                    ?: return@withContext "Could not open console."
                for (line in rcLines(body)) {
                    c.call("console.write", consoleId, line + "\n")
                    delay(200); c.call("console.read", consoleId)
                }
                val out = StringBuilder()
                var elapsed = 0
                while (elapsed < 180) {
                    delay(800); elapsed++
                    val r = asMap(c.call("console.read", consoleId))
                    val data = stringOf(r["data"]) ?: ""
                    if (data.isNotEmpty()) out.append(data)
                    if (r["busy"] == false && out.isNotEmpty()) break
                }
                addTask("Run RC (console)", "COMPLETED", "Ran ${rcLines(body).size} line(s) in a console.")
                refreshSessions(); refreshWorkspaces()
                out.toString().ifBlank { "Script finished with no output." }
            } catch (e: Exception) {
                addTask("Run RC (console)", "FAILED", e.message ?: "console run error")
                "[-] ${e.message}"
            } finally {
                consoleId?.let { id -> try { c.call("console.destroy", id) } catch (_: Exception) {} }
            }
        }
    }

    // ===== Automation: import custom artifacts onto the MSF host ===========================

    /**
     * Write a custom module/plugin/script/payload to the MSF host under `~/.msf4/...` by running a
     * resource script with an embedded `<ruby>` block (Base64-decodes [content] to avoid quoting
     * issues), then `reload_all` (modules/payloads) or `load <name>` (plugins). Returns console output.
     */
    suspend fun importArtifact(kind: ArtifactKind, relativePath: String, content: String): String {
        if (client() == null) return "Not connected to msfrpcd."
        val rel = relativePath.trim().removePrefix("/").removeSuffix(".rb")
        if (rel.isBlank()) return "Provide a name/path for the artifact."
        val dest = when (kind) {
            ArtifactKind.EXPLOIT_MODULE -> "~/.msf4/modules/exploits/$rel.rb"
            ArtifactKind.AUX_MODULE -> "~/.msf4/modules/auxiliary/$rel.rb"
            ArtifactKind.POST_MODULE -> "~/.msf4/modules/post/$rel.rb"
            ArtifactKind.PAYLOAD_MODULE -> "~/.msf4/modules/payloads/$rel.rb"
            ArtifactKind.PLUGIN -> "~/.msf4/plugins/$rel.rb"
            ArtifactKind.METERPRETER_SCRIPT -> "~/.msf4/scripts/meterpreter/$rel.rb"
        }
        val b64 = android.util.Base64.encodeToString(content.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
        val tail = when (kind) {
            ArtifactKind.PLUGIN -> listOf("load ${rel.substringAfterLast('/')}")
            ArtifactKind.METERPRETER_SCRIPT -> emptyList()
            else -> listOf("reload_all")
        }
        val rc = (listOf(
            "<ruby>",
            "require 'base64'; require 'fileutils'",
            "p = File.expand_path(\"$dest\")",
            "FileUtils.mkdir_p(File.dirname(p))",
            "File.open(p, 'w') { |f| f.write(Base64.decode64(\"$b64\")) }",
            "print_status(\"wrote #{p}\")",
            "</ruby>"
        ) + tail).joinToString("\n")

        addTask("Import Artifact", "RUNNING", "Writing $dest on the MSF hostâ€¦")
        val out = runResourceInConsole(rc)
        if (kind != ArtifactKind.PLUGIN && kind != ArtifactKind.METERPRETER_SCRIPT) refreshModules()
        addTask("Import Artifact", "COMPLETED", "Imported $rel ($kind).")
        return out
    }

    // ===== Sessions ========================================================================

    fun selectSession(sessionId: String) { _selectedSessionId.value = sessionId }

    fun executeSessionCommand(sessionId: String, commandInput: String) {
        val cmd = commandInput.trim()
        if (cmd.isEmpty()) return
        val c = client() ?: return
        // Echo the input immediately.
        appendSessionLines(sessionId, listOf(ConsoleLine("> $cmd", ConsoleLineType.INPUT)), dropTrailingPrompt = true)
        scope.launch(Dispatchers.IO) {
            try {
                val session = _activeSessions.value.find { it.id == sessionId }
                val out = sessionWriteRead(c, sessionId, cmd, session?.type?.contains("meterpreter") == true)
                val lines = out.split("\n").filter { it.isNotBlank() }
                    .map { ConsoleLine(it, ConsoleLineType.INFO) }
                appendSessionLines(sessionId, lines + promptFor(session?.type), dropTrailingPrompt = false)
            } catch (e: Exception) {
                appendSessionLines(sessionId, listOf(ConsoleLine("[-] ${e.message}", ConsoleLineType.ERROR)), dropTrailingPrompt = false)
            }
        }
    }

    /**
     * Run a command on a session and return its raw output (used by the structured
     * file/process browsers). Does not touch the session log. Blocking â€” call off-main.
     */
    suspend fun runSessionCommand(sessionId: String, cmd: String): String {
        val c = client() ?: return ""
        val session = _activeSessions.value.find { it.id == sessionId }
        val meterpreter = session?.type?.contains("meterpreter") == true
        return withContext(Dispatchers.IO) {
            try { sessionWriteRead(c, sessionId, cmd, meterpreter) }
            catch (e: Exception) { "[-] ${e.message}" }
        }
    }

    /** Write [cmd] to a session then drain its output over a short read window. */
    private suspend fun sessionWriteRead(
        c: MsfRpcClient, sessionId: String, cmd: String, meterpreter: Boolean
    ): String {
        if (meterpreter) c.call("session.meterpreter_write", sessionId, cmd + "\n")
        else c.call("session.shell_write", sessionId, cmd + "\n")
        val readMethod = if (meterpreter) "session.meterpreter_read" else "session.shell_read"
        val out = StringBuilder()
        var idle = 0
        repeat(12) {
            delay(500)
            val data = stringOf(asMap(c.call(readMethod, sessionId))["data"]) ?: ""
            if (data.isNotEmpty()) { out.append(data); idle = 0 }
            else if (out.isNotEmpty() && ++idle >= 2) return@repeat
        }
        return out.toString()
    }

    private fun appendSessionLines(sessionId: String, lines: List<ConsoleLine>, dropTrailingPrompt: Boolean) {
        _activeSessions.value = _activeSessions.value.map { s ->
            if (s.id != sessionId) return@map s
            val logs = s.logs.toMutableList()
            if (dropTrailingPrompt && logs.lastOrNull()?.type == ConsoleLineType.INPUT) logs.removeAt(logs.size - 1)
            logs.addAll(lines)
            s.copy(logs = logs)
        }
    }

    // ===== Consoles ========================================================================

    fun selectConsole(consoleId: String) { _selectedConsoleId.value = consoleId }

    fun createMsfConsole(type: String, count: Int) {
        val c = client() ?: return
        scope.launch(Dispatchers.IO) {
            repeat(count) {
                try {
                    val res = asMap(c.call("console.create"))
                    val id = stringOf(res["id"]) ?: return@repeat
                    val prompt = stringOf(res["prompt"]) ?: "msf6 > "
                    val inst = MsfConsoleInstance(
                        id = id,
                        name = if (type == "Standard") "msfconsole #$id" else "$type Console #$id",
                        logs = listOf(ConsoleLine(prompt, ConsoleLineType.INPUT)),
                        currentPrompt = prompt
                    )
                    _msfConsoles.value = _msfConsoles.value + inst
                    _selectedConsoleId.value = id
                } catch (e: Exception) {
                    addTask("Console Spawn", "FAILED", e.message ?: "console.create error")
                }
            }
            addTask("Console Spawned", "COMPLETED", "Created $count console(s).")
        }
    }

    fun deleteMsfConsole(consoleId: String) {
        val c = client() ?: return
        scope.launch(Dispatchers.IO) {
            try { c.call("console.destroy", consoleId) } catch (_: Exception) {}
            val keep = _msfConsoles.value.filter { it.id != consoleId }
            _msfConsoles.value = keep
            if (_selectedConsoleId.value == consoleId) _selectedConsoleId.value = keep.firstOrNull()?.id ?: ""
            addTask("Console Removed", "COMPLETED", "Destroyed console $consoleId.")
        }
    }

    fun executeConsoleCommand(consoleId: String, commandInput: String) {
        val cmd = commandInput.trim()
        if (cmd.isEmpty()) return
        val c = client() ?: return
        val prompt = _msfConsoles.value.find { it.id == consoleId }?.currentPrompt ?: "msf6 > "
        appendConsoleLines(consoleId, listOf(ConsoleLine("$prompt$cmd", ConsoleLineType.INPUT)), dropTrailingPrompt = true)
        scope.launch(Dispatchers.IO) {
            try {
                c.call("console.write", consoleId, cmd + "\n")
                val out = StringBuilder()
                var newPrompt = prompt
                repeat(15) {
                    delay(500)
                    val r = asMap(c.call("console.read", consoleId))
                    val data = stringOf(r["data"]) ?: ""
                    if (data.isNotEmpty()) out.append(data)
                    newPrompt = stringOf(r["prompt"]) ?: newPrompt
                    if (r["busy"] == false && data.isEmpty()) return@repeat
                }
                val lines = out.toString().split("\n").filter { it.isNotBlank() }.map { line ->
                    val t = when {
                        line.startsWith("[+]") -> ConsoleLineType.SUCCESS
                        line.startsWith("[-]") || line.startsWith("[!]") -> ConsoleLineType.ERROR
                        line.startsWith("[*]") -> ConsoleLineType.INFO
                        else -> ConsoleLineType.INFO
                    }
                    ConsoleLine(line, t)
                }
                _msfConsoles.value = _msfConsoles.value.map {
                    if (it.id == consoleId) it.copy(currentPrompt = newPrompt) else it
                }
                appendConsoleLines(consoleId, lines + ConsoleLine(newPrompt, ConsoleLineType.INPUT), dropTrailingPrompt = false)
            } catch (e: Exception) {
                appendConsoleLines(consoleId, listOf(ConsoleLine("[-] ${e.message}", ConsoleLineType.ERROR)), dropTrailingPrompt = false)
            }
        }
    }

    private fun appendConsoleLines(consoleId: String, lines: List<ConsoleLine>, dropTrailingPrompt: Boolean) {
        _msfConsoles.value = _msfConsoles.value.map { console ->
            if (console.id != consoleId) return@map console
            val logs = console.logs.toMutableList()
            if (dropTrailingPrompt && logs.lastOrNull()?.type == ConsoleLineType.INPUT &&
                logs.lastOrNull()?.text?.trim()?.endsWith(">") == true
            ) logs.removeAt(logs.size - 1)
            logs.addAll(lines)
            console.copy(logs = logs)
        }
    }

    // ===== Listeners (jobs) ================================================================

    fun createListener(
        name: String, payload: String, port: Int, lhost: String = "0.0.0.0",
        protocol: String = "tcp", autoCommands: List<String> = emptyList()
    ) {
        val c = client() ?: return
        val effLhost = lhost.ifBlank { "0.0.0.0" }
        val cmds = autoCommands.map { it.trim() }.filter { it.isNotEmpty() }
        scope.launch(Dispatchers.IO) {
            try {
                val opts = HashMap<String, String>().apply {
                    put("PAYLOAD", payload)
                    put("LHOST", effLhost)
                    put("LPORT", port.toString())
                    put("ExitOnSession", "false")
                    // Auto-run the rc commands on each new meterpreter session.
                    if (cmds.isNotEmpty()) {
                        put("AutoRunScript", "multi_console_command -c \"${cmds.joinToString(",")}\"")
                    }
                }
                val res = asMap(c.call("module.execute", "exploit", "multi/handler", opts))
                val jobId = intOf(res["job_id"])?.toString()
                if (jobId != null) {
                    listenerConfigs[jobId] = Listener(
                        id = jobId, name = name, payload = payload, port = port,
                        lhost = effLhost, protocol = protocol, activePayloadsCount = 0,
                        isRunning = true, autoCommands = cmds
                    )
                }
                addTask("Listener Created", "COMPLETED", "Started multi/handler ($payload) on $effLhost:$port.")
                refreshListeners()
            } catch (e: Exception) {
                addTask("Listener Create", "FAILED", e.message ?: "module.execute error")
            }
        }
    }

    /** Edit a listener: stop the existing job and start a replacement with the new config. */
    fun editListener(
        listenerId: String, name: String, payload: String, port: Int, lhost: String = "0.0.0.0",
        protocol: String = "tcp", autoCommands: List<String> = emptyList()
    ) {
        val c = client() ?: return
        scope.launch(Dispatchers.IO) {
            try { c.call("job.stop", listenerId) } catch (_: Exception) {}
            listenerConfigs.remove(listenerId)
            addTask("Listener Updated", "RUNNING", "Re-deploying handler with new settings...")
        }
        createListener(name, payload, port, lhost, protocol, autoCommands)
    }

    fun toggleListener(listenerId: String) {
        // Jobs can be stopped but not paused/resumed; treat toggle as stop.
        deleteListener(listenerId)
    }

    fun deleteListener(listenerId: String) {
        val c = client() ?: return
        scope.launch(Dispatchers.IO) {
            try { c.call("job.stop", listenerId) } catch (_: Exception) {}
            listenerConfigs.remove(listenerId)
            addTask("Listener Removed", "COMPLETED", "Stopped job $listenerId.")
            refreshListeners()
        }
    }

    // ===== Local-only app features (evidence / checkpoints / reports / tasks) ==============

    fun addTask(name: String, status: String, message: String) {
        _tasks.value = listOf(
            TaskLog(UUID.randomUUID().toString(), name, status, now("HH:mm:ss"), message)
        ) + _tasks.value
    }

    fun toggleCheckpoint(checkpointId: String) {
        val wsId = _selectedWorkspaceId.value
        val list = wsCheckpoints[wsId] ?: return
        wsCheckpoints[wsId] = list.map { if (it.id == checkpointId) it.copy(isCompleted = !it.isCompleted) else it }.toMutableList()
        rebuildWorkspaces()
    }

    fun submitCheckpointWork(checkpointId: String, studentSubmission: String) {
        val wsId = _selectedWorkspaceId.value
        val list = wsCheckpoints[wsId] ?: return
        wsCheckpoints[wsId] = list.map {
            if (it.id == checkpointId) it.copy(studentSubmission = studentSubmission, isCompleted = studentSubmission.isNotBlank()) else it
        }.toMutableList()
        rebuildWorkspaces()
    }

    fun addEvidence(title: String, type: String, data: String, examinerNotes: String) {
        val wsId = _selectedWorkspaceId.value
        val list = wsEvidence.getOrPut(wsId) { mutableListOf() }
        list.add(Evidence(UUID.randomUUID().toString(), title, type, data, now("yyyy-MM-dd HH:mm:ss"), examinerNotes))
        rebuildWorkspaces()
        addTask("Evidence Captured", "COMPLETED", "Captured $type: '$title'.")
    }

    fun generateReport(scope: String, execSummary: String, remediationCheckpoints: String) {
        val wsId = _selectedWorkspaceId.value
        val wsName = _workspaces.value.find { it.id == wsId }?.name ?: "Workspace"
        val list = wsReports.getOrPut(wsId) { mutableListOf() }
        list.add(
            ReportSummary(
                id = UUID.randomUUID().toString(),
                title = "Audit: $wsName",
                compiledTime = now("yyyy-MM-dd HH:mm:ss"),
                compiledBy = "operator",
                scopeText = scope,
                executiveSummary = execSummary,
                remediationCheckpointsText = remediationCheckpoints
            )
        )
        rebuildWorkspaces()
        addTask("Compiling Report", "COMPLETED", "Compiled assessment report.")
    }

    // ===== msgpack helpers =================================================================

    @Suppress("UNCHECKED_CAST")
    private fun asMap(v: Any?): Map<String, Any?> = when (v) {
        is Map<*, *> -> v.entries.associate { (stringOf(it.key) ?: "") to it.value }
        else -> emptyMap()
    }

    private fun asList(v: Any?): List<Any?> = when (v) {
        is List<*> -> v
        is Array<*> -> v.toList()
        else -> emptyList()
    }
}

