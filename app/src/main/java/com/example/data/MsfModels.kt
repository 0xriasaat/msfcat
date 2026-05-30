package com.example.data

import java.io.Serializable

data class ServerConfig(
    val host: String = "10.150.21.32",
    val port: Int = 55553,
    val useSsl: Boolean = true,
    val token: String = "msf_token_uoadelaide_dev_ctf",
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val lastError: String? = null
)

enum class ConnectionStatus {
    CONNECTED,
    DISCONNECTED,
    CONNECTING,
    ERROR
}

data class Workspace(
    val id: String,
    val name: String,
    val description: String,
    val createTime: String,
    val hosts: List<Host> = emptyList(),
    val credentials: List<Credential> = emptyList(),
    val evidenceList: List<Evidence> = emptyList(),
    val checkpoints: List<LabCheckpoint> = emptyList(),
    val reports: List<ReportSummary> = emptyList()
)

data class Host(
    val id: String,
    val ip: String,
    val mac: String = "00:50:56:C0:00:08",
    val name: String = "Unknown Host",
    val os: String = "Linux (Ubuntu)",
    val osIcon: String = "linux", // linux, windows, apple, router
    val services: List<Service> = emptyList(),
    val vulnerabilities: List<Vulnerability> = emptyList(),
    val activeSessionId: String? = null,
    val isPivoted: Boolean = false,
    val xPos: Float = 100f, // Armitage network topology coordinate
    val yPos: Float = 100f,
    val threatLevel: ThreatLevel = ThreatLevel.MEDIUM
)

enum class ThreatLevel {
    SAFE,
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL
}

data class Service(
    val id: String,
    val port: Int,
    val protocol: String = "tcp",
    val name: String,
    val info: String = "",
    val state: String = "open"
)

data class Vulnerability(
    val id: String,
    val cve: String,
    val title: String,
    val cvss: Double,
    val description: String,
    val exploitModule: String? = null,
    val isMitigated: Boolean = false,
    val remediation: String = "Ensure appropriate system patching and restrict access to port."
)

data class Credential(
    val id: String,
    val username: String,
    val category: String = "SSH Hash / NTLM / Password",
    val value: String,
    val sourceHostIp: String,
    val captureTime: String
)

data class Evidence(
    val id: String,
    val title: String,
    val type: String, // "Screenshot", "Shell Hash", "Keystroke Dump", "PCAP Snippet"
    val data: String,
    val timestamp: String,
    val examinerNotes: String = ""
)

data class LabCheckpoint(
    val id: String,
    val taskName: String,
    val section: String = "Phase 1: Recon & Scan",
    val points: Int = 10,
    val isCompleted: Boolean = false,
    val studentSubmission: String = "",
    val tutorNotes: String = ""
)

data class ReportSummary(
    val id: String,
    val title: String,
    val compiledTime: String,
    val compiledBy: String,
    val scoreAwarded: String = "Pending Review",
    val scopeText: String = "",
    val executiveSummary: String = "",
    val remediationCheckpointsText: String = ""
)

data class MetasploitModule(
    val path: String, // exploit/windows/smb/ms17_010_eternalblue
    val name: String,
    val type: ModuleType, // EXPLOIT, PAYLOAD, POST, AUXILIARY
    val description: String,
    val author: String = "Rapid7",
    val rank: String = "Excellent", // Excellent, Great, Good, Normal
    val targets: List<String> = listOf("Automatic"),
    val references: List<String> = emptyList(),
    val options: Map<String, ModuleOption> = emptyMap()
)

enum class ModuleType {
    EXPLOIT, PAYLOAD, POST, AUXILIARY
}

data class ModuleOption(
    val type: String, // String, Integer, Boolean, Port
    val isRequired: Boolean = true,
    val defaultValue: String = "",
    val currentValue: String = "",
    val description: String = ""
)

data class ActiveSession(
    val id: String,
    val type: String, // "shell" or "meterpreter"
    val targetHostIp: String,
    val localHostInfo: String = "10.150.32.14:4444",
    val tunnelString: String = "10.150.32.14:4444 <-> 10.150.21.32",
    val logs: List<ConsoleLine> = emptyList()
)

data class ConsoleLine(
    val text: String,
    val type: ConsoleLineType = ConsoleLineType.INFO
)

enum class ConsoleLineType {
    INFO,
    SUCCESS,
    ERROR,
    INPUT,
    SYSTEM
}

data class TaskLog(
    val id: String,
    val name: String,
    val status: String, // RUNNING, COMPLETED, FAILED
    val timestamp: String,
    val message: String
)

data class Listener(
    val id: String,
    val name: String, // e.g., exploit/multi/handler
    val payload: String, // e.g., windows/meterpreter/reverse_tcp
    val port: Int,
    val protocol: String = "tcp",
    val activePayloadsCount: Int = 1,
    val associatedSessionIds: List<String> = emptyList(),
    val isRunning: Boolean = true
)

data class MsfConsoleInstance(
    val id: String,
    val name: String,
    val logs: List<ConsoleLine> = emptyList(),
    val activeModulePath: String? = null,
    val tempOptions: Map<String, String> = emptyMap(),
    val currentPrompt: String = "msf6 > "
)


